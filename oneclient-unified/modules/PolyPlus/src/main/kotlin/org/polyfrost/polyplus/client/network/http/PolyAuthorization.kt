package org.polyfrost.polyplus.client.network.http

import org.oneclient.unified.runtime.UnifiedPlatform

import org.polyfrost.polyplus.libs.ktor.client.plugins.ClientRequestException
import org.polyfrost.polyplus.libs.ktor.client.plugins.expectSuccess
import org.polyfrost.polyplus.libs.ktor.client.request.bearerAuth
import org.polyfrost.polyplus.libs.ktor.client.request.parameter
import org.polyfrost.polyplus.libs.ktor.client.request.post
import org.polyfrost.polyplus.libs.ktor.client.request.put
import org.polyfrost.polyplus.libs.ktor.client.request.setBody
import org.polyfrost.polyplus.libs.ktor.http.ContentType
import org.polyfrost.polyplus.libs.ktor.http.HttpStatusCode
import org.polyfrost.polyplus.libs.ktor.http.contentType
import kotlinx.serialization.Serializable
import net.fabricmc.loader.api.metadata.ModOrigin
import net.minecraft.client.Minecraft
import org.apache.logging.log4j.LogManager
import org.polyfrost.polyplus.BackendUrl
import org.polyfrost.polyplus.PolyPlusConstants
import org.polyfrost.polyplus.client.PolyPlusClient
import org.polyfrost.polyplus.client.PolyPlusConfig
import org.polyfrost.polyplus.client.cosmetics.outfits.SkinLibrary
import org.polyfrost.polyplus.client.cosmetics.MojangAuth
import org.polyfrost.polyplus.client.host.HostWorldManager
import org.polyfrost.polyplus.client.network.http.responses.AuthResponse
import org.polyfrost.polyplus.client.privacy.OnlineServicesDisabledException
import org.polyfrost.polyplus.client.utils.runSuspendCatching
import org.polyfrost.polyplus.privacy.PrivacyConsent
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@OptIn(ExperimentalAtomicApi::class)
object PolyAuthorization {
    private val LOGGER = LogManager.getLogger()
    private val LOCK = Mutex()
    private val proofBackoff = SessionProofBackoff()

    private const val TOKEN_TTL_MS = 2 * 60 * 60 * 1000L
    private const val REFRESH_MARGIN_MS = 5 * 60 * 1000L
    private const val LOGIN_GATE_TIMEOUT_MS = 30 * 1000L
    private const val JOIN_ATTEMPTS = 3

    private var cachedResponse: AuthResponse? = null
    private var cachedExpiresAtMs = 0L
    private var cachedProfileId: UUID? = null
    private var cachedBackend: BackendUrl? = null
    private var currentJob: Deferred<Authorized>? = null
    private var currentJobProfileId: UUID? = null
    private var currentJobBackend: BackendUrl? = null
    private val modsReported = AtomicBoolean(false)

    suspend fun current(): String {
        requireOnlineServices()

        val profileId = localProfileId()
        val token = LOCK.withLock {
            cachedResponse?.token?.takeIf {
                System.currentTimeMillis() < cachedExpiresAtMs && cachedProfileId == profileId && cachedBackend == PolyPlusConfig.apiUrl
            }
        }
        return token ?: refresh()
    }

    suspend fun refresh(): String {
        requireOnlineServices()

        val profileId = localProfileId()
        val backend = PolyPlusConfig.apiUrl
        val job = LOCK.withLock {
            currentJob?.takeIf { currentJobProfileId == profileId && currentJobBackend == backend }
                ?: startAuthorization(profileId, backend)
        }
        val result = job.await()
        requireOnlineServices()
        if (result.profileId != localProfileId() || backend != PolyPlusConfig.apiUrl) throw SessionUnavailableException()
        return result.response.token
    }

    suspend fun reset() {
        LOCK.withLock {
            cachedResponse = null
            cachedExpiresAtMs = 0L
            cachedProfileId = null
            cachedBackend = null
            currentJob = null
            currentJobProfileId = null
            currentJobBackend = null
        }
    }

    private fun requireOnlineServices() {
        if (!PrivacyConsent.allowsOnlineServices()) {
            throw OnlineServicesDisabledException("${PolyPlusConfig.apiUrl}/account/login")
        }
    }

    private fun localProfileId(): UUID? =
        runCatching { Minecraft.getInstance().user.profileId }.getOrNull()

    // Must be called with LOCK held
    private fun startAuthorization(profileId: UUID?, backend: BackendUrl): Deferred<Authorized> {
        lateinit var job: Deferred<Authorized>
        job = PolyPlusClient.SCOPE.async(start = CoroutineStart.LAZY) {
            try {
                authorize(backend).also {
                    LOCK.withLock {
                        if (currentJob !== job || it.profileId != profileId || localProfileId() != profileId ||
                            backend != PolyPlusConfig.apiUrl || !PrivacyConsent.allowsOnlineServices()
                        ) {
                            throw CancellationException("Minecraft session changed during authorization")
                        }
                        cachedResponse = it.response
                        cachedProfileId = it.profileId
                        cachedBackend = backend
                        cachedExpiresAtMs = System.currentTimeMillis() + TOKEN_TTL_MS - REFRESH_MARGIN_MS
                    }
                    if (modsReported.compareAndSet(false, true)) {
                        PolyPlusClient.SCOPE.launch(Dispatchers.IO) { reportMods(it.response.token, backend) }
                    }
                    SkinLibrary.onSignedIn(it.profileId)
                }
            } finally {
                withContext(NonCancellable) {
                    LOCK.withLock {
                        if (currentJob === job) {
                            currentJob = null
                            currentJobProfileId = null
                            currentJobBackend = null
                        }
                    }
                }
            }
        }
        currentJob = job
        currentJobProfileId = profileId
        currentJobBackend = backend
        job.start()
        return job
    }

    private suspend fun authorize(backend: BackendUrl): Authorized = withSessionJoinRetry { joined ->
        val user = Minecraft.getInstance().user
        val profileId = user.profileId
        val playerName = user.name
        val token = if (backend == BackendUrl.LOCAL) null else MojangAuth.accessToken() ?: throw SessionUnavailableException()
        if (token != null && proofBackoff.paused(profileId, token)) throw SessionUnavailableException()
        val proofGuard = kotlinx.coroutines.runInterruptible {
            org.badlion.titans.SessionJoinCoordinator.acquire(profileId, java.time.Duration.ofSeconds(20))
        }
        try {
            requireOnlineServices()
            val serverId = generateServerId()
            if (token != null) {
                if (localProfileId() != profileId || MojangAuth.accessToken() != token ||
                    !authorizeSessionService(serverId, profileId, token)
                ) throw SessionUnavailableException()
                joined()
            }
            try {
                login(backend, serverId, profileId, playerName)
            } catch (rejected: ClientRequestException) {
                if (rejected.response.status != HttpStatusCode.Unauthorized) throw rejected
                throw SessionVerificationException(rejected)
            }
        } finally { proofGuard.close() }
    }

    internal class SessionVerificationException(override val cause: Throwable) : Exception(cause)

    internal class SessionUnavailableException : java.io.IOException("Minecraft session verification unavailable")

    internal suspend fun <T> withSessionJoinRetry(block: suspend (joined: () -> Unit) -> T): T {
        val deadline = System.currentTimeMillis() + LOGIN_GATE_TIMEOUT_MS
        var attempt = 0
        while (true) {
            attempt++
            var joined = false
            var generation = 0
            try {
                val remaining = (deadline - System.currentTimeMillis()).coerceAtLeast(0L)
                return MinecraftLoginGate.whileNotLoggingIn(remaining) {
                    generation = MinecraftLoginGate.failOpenGeneration
                    block { joined = true }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (refused: SessionVerificationException) {
                if (!joined ||
                    MinecraftLoginGate.failOpenGeneration == generation ||
                    attempt >= JOIN_ATTEMPTS ||
                    System.currentTimeMillis() >= deadline
                ) {
                    throw refused.cause
                }
                LOGGER.warn("A login replaced the pending session-service join; retrying authorization", refused.cause)
            }
        }
    }

    private suspend fun login(backend: BackendUrl, serverId: String, profileId: UUID, playerName: String): Authorized {
        val response = PolyPlusClient.HTTP
            .post("$backend/account/login") {
                expectSuccess = true
                if (backend == BackendUrl.LOCAL) {
                    parameter("player", profileId.toString())
                }
                parameter("server_id", serverId)
                parameter("username", playerName)
                parameter("client_version", PolyPlusConstants.VERSION)
                parameter("minecraft_version", minecraftVersion())
                parameter("loader", LOADER)
                parameter("os", System.getProperty("os.name") ?: "unknown")
                parameter("os_version", System.getProperty("os.version") ?: "unknown")
                parameter("java_version", System.getProperty("java.version") ?: "unknown")
            }
            .bodyOrThrow<AuthResponse>()
        LOGGER.info("Successfully authorized as $playerName")
        return Authorized(profileId, response)
    }

    @Serializable
    private class ModsReport(val mods: Map<String, String>)

    private suspend fun reportMods(token: String, backend: BackendUrl) {
        val mods = UnifiedPlatform.loader().allMods
            .filter { it.containingMod.isEmpty && it.origin.kind == ModOrigin.Kind.PATH }
            .associate { it.metadata.id to it.metadata.version.friendlyString }
        runSuspendCatching {
            PolyPlusClient.HTTP.put("$backend/account/mods") {
                expectSuccess = true
                bearerAuth(token)
                contentType(ContentType.Application.Json)
                setBody(ModsReport(mods))
            }
        }.onFailure { LOGGER.warn("Failed to report installed mods", it) }
    }

    private const val LOADER =
        //? if fabric || ornithe {
        "fabric"
    //?} else {
    /*"neoforge"
    *///?}

    private fun minecraftVersion(): String =
        runCatching { HostWorldManager.clientVersionName }.getOrDefault("unknown")

    private fun generateServerId(): String {
        val chars = ('a'..'z') + ('A'..'Z')
        return (0..<32).joinToString("") { "${chars.random()}" }
    }

    internal fun authorizeSessionService(serverId: String, profileId: UUID, accessToken: String): Boolean {
        if (accessToken.isBlank() || accessToken == "0" || proofBackoff.paused(profileId, accessToken)) return false
        try {
            //? if > 1.8.9 {
            Minecraft.getInstance().
                //?if >= 1.21.10 {
             services().sessionService
            //?} else {
                /*minecraftSessionService
            *///?}
                .joinServer(profileId, accessToken, serverId)
            //?} else {
            /*val mc = Minecraft.getInstance()
            mc.sessionService.joinServer(mc.session.profile, accessToken, serverId)
            *///?}
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            if (Thread.currentThread().isInterrupted) return false
            // Authlib uses InvalidCredentialsException on legacy and a typed HTTP error on newer clients.
            val rejected = e.javaClass.simpleName == "InvalidCredentialsException" || e.message?.contains("401") == true
            proofBackoff.failed(profileId, accessToken, rejected)
            LOGGER.warn("Minecraft session verification failed ({}). Background retry delayed.", e.javaClass.simpleName)
            return false
        }
        proofBackoff.succeeded()
        return true
    }

    private class Authorized(val profileId: UUID, val response: AuthResponse)
}
