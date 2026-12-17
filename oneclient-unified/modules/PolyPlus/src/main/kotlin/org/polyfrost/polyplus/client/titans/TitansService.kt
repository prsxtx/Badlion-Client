package org.polyfrost.polyplus.client.titans

import com.google.gson.JsonObject
import com.google.gson.JsonNull
import com.google.gson.JsonParser
import net.minecraft.client.Minecraft
import org.apache.logging.log4j.LogManager
import org.badlion.titans.Rank
import org.badlion.titans.RetrySchedule
import org.badlion.titans.ServerAccount
import org.badlion.titans.ServerPremium
import org.badlion.titans.TitansApi
import org.badlion.titans.cosmetics.CosmeticProfileCache
import org.badlion.titans.cosmetics.PlayerProfilePoll
import org.badlion.titans.cosmetics.RemoteProfiles
import org.badlion.titans.cosmetics.Selection
import org.polyfrost.oneconfig.api.event.v1.eventHandler
import org.polyfrost.oneconfig.api.event.v1.events.TickEvent
import org.polyfrost.polyplus.client.PolyPlusClient
import org.polyfrost.polyplus.client.PolyPlusConfig
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options
import org.polyfrost.polyplus.client.cosmetics.MojangAuth
import org.polyfrost.polyplus.client.features.LocalCombat
import org.polyfrost.polyplus.client.network.http.PolyAuthorization
import org.polyfrost.polyplus.client.utils.ClientPlatform
import org.polyfrost.polyplus.privacy.PrivacyConsent
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import java.security.MessageDigest
import java.util.HexFormat
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/** Existing PolyPlus lifecycle and login gate own all game-specific work. No tokens enter profiles/configs. */
object TitansService {
    private val logger = LogManager.getLogger(TitansService::class.java)
    private val generation = AtomicLong()
    private val retry = RetrySchedule()
    private val profileRetry = RetrySchedule()
    val remote = RemoteProfiles()
    @Volatile var status = "Not connected"
        private set
    @Volatile var confirmed: ServerAccount? = null
        private set
    @Volatile var premiumAccount: ServerPremium? = null
        private set
    @Volatile var unlocked: Set<String> = emptySet()
        private set
    private var owner: UUID? = null
    private var address = ""
    private var api: TitansApi? = null
    private var job: Job? = null
    private var profileJob: Job? = null
    private var activityJobs = emptyList<Job>()
    private var activityGeneration = 0L
    private var profileConnection: Any? = null
    private var profilePoll = PlayerProfilePoll()
    private var nextRosterScan = 0L
    private var profileCache: CosmeticProfileCache? = null
    private var cacheLoaded = false
    private var warmLooks = emptyMap<UUID, CosmeticProfileCache.Entry>()
    private data class Operation(val request: (TitansApi) -> JsonObject, val complete: (Result<JsonObject>) -> Unit)
    private val operations = java.util.ArrayDeque<Operation>()
    private data class ProofReport(val epoch: Long, val joined: () -> Unit)
    private val proofReport = AtomicReference<ProofReport?>()
    private var published: String? = null
    private var nextPoll = 0L
    private var nextAccount = 0L
    private var nextCatalog = 0L
    private var heartbeat = 0L
    private var selectionSource = ""
    private var selectionCache = Selection.empty()
    private var selectionUnlocked: Set<String> = emptySet()
    var preview: Selection? = null
    var previewItemKind: String? = null
    var previewLeftHand = false

    fun initialize() {
        eventHandler<TickEvent.End> { tick(); Unit }
        eventHandler<org.polyfrost.oneconfig.api.event.v1.events.FramebufferRenderEvent.Start> { TitansQuality.frame(); Unit }
    }

    /** Main-thread submission, serialized with account refresh/proofs and invalidated on account changes. */
    fun submit(request: (TitansApi) -> JsonObject, complete: (Result<JsonObject>) -> Unit) {
        val failure = when {
            !Options.titansEnabled -> "Connect to Titans in the wardrobe first"
            !PrivacyConsent.allowsOnlineServices() -> "Online services disabled in privacy settings"
            MojangAuth.accessToken() == null -> "Microsoft sign-in required"
            operations.size >= 8 -> "Please wait for the current requests"
            else -> null
        }
        if (failure != null) { complete(Result.failure(IllegalStateException(failure))); return }
        operations.addLast(Operation(request, complete)); nextPoll = 0L
    }

    @JvmStatic fun rank(id: UUID): Rank? {
        if (!Options.titansEnabled) return null
        val identity = owner
        if (identity != null && (id == identity || id == Minecraft.getInstance().player?.uuid)) {
            confirmed?.takeIf { it.uuid() == identity && it.fresh() }?.let { return it.rank() }
            return remote.get(identity)?.effectiveRank()
        }
        return remote.get(id)?.effectiveRank()
    }

    fun selection(): Selection {
        ensureCosmeticAccount()
        if (selectionSource != Options.titansLook || selectionUnlocked != unlocked) {
            selectionCache = runCatching { Selection.parse(Options.titansLook).withoutLocked(unlocked) }.getOrElse { Selection.empty() }
            selectionSource = Options.titansLook
            selectionUnlocked = unlocked
        }
        return TitansStaffCosmetics.visible(ClientPlatform.localPlayerUuid(), selectionCache) ?: Selection.empty()
    }

    fun select(kind: String, id: String?) {
        equip(selection().withId(kind, id))
    }

    fun equip(look: Selection) {
        ensureCosmeticAccount()
        Options.titansLook = look.withId("emote", null).withHologram(look.id("hologram")).withoutLocked(unlocked).toString()
        TitansCosmeticAccounts.flush()
        equipStatus = when {
            !Options.titansEnabled -> "Equipped locally · cosmetics service is off"
            !Options.titansShareLook -> "Equipped locally · look sharing is off"
            !PrivacyConsent.allowsOnlineServices() -> "Equipped locally · online services are disabled"
            MojangAuth.accessToken() == null -> "Equipped locally · Microsoft sign-in required to share"
            Minecraft.getInstance().player == null -> "Equipped locally · join a world to share"
            else -> "Equipped locally · waiting for server confirmation"
        }
        pendingEquip = Options.titansLook
        heartbeat = 0L
        nextPoll = 0L
    }

    @Volatile var equipStatus = ""
        private set
    private var pendingEquip: String? = null

    fun unequip(account: UUID, kind: String, expectedId: String): Boolean {
        if (account != ClientPlatform.localPlayerUuid()) return false
        ensureCosmeticAccount()
        // Edit the saved look so a pending preview or an unavailable catalog entry cannot replace another slot.
        val saved = runCatching { JsonParser().parse(Options.titansLook).asJsonObject }.getOrNull() ?: return false
        val slot = when (kind) {
            "cape", "shield", "wings", "hologram" -> saved
            "hat", "companion", "sword", "bow" -> saved.get("wardrobe")?.takeIf { it.isJsonObject }?.asJsonObject
            "secondPet" -> saved.get("premium")?.takeIf { it.isJsonObject }?.asJsonObject
            else -> null
        } ?: return false
        if (slot.get(kind)?.takeIf { it.isJsonPrimitive }?.asString != expectedId) return false

        slot.add(kind, JsonNull.INSTANCE)
        Options.titansLook = saved.toString()
        TitansCosmeticAccounts.flush()
        lookChanged()
        return true
    }

    fun lookChanged() { nextPoll = 0L }

    fun refresh() {
        nextPoll = 0L
        nextAccount = 0L
        nextCatalog = 0L
    }

    fun profile(id: UUID): Selection? {
        return TitansStaffCosmetics.visible(id, when {
        ClientPlatform.isLocalPlayerUuid(id) -> {
            ensureCosmeticAccount()
            if (org.polyfrost.polyplus.client.gui.preview.PlayerPreviewRenderer.isRenderingPreview()) {
                org.polyfrost.polyplus.client.gui.preview.TitansStudioPose.avatar()?.look ?: preview?.withoutLocked(unlocked) ?: selection()
            } else selection()
        }
        Options.titansEnabled && Options.titansShowOthers && TitansQuality.visible(id) -> remoteLook(id, System.currentTimeMillis())
        else -> null
        })
    }

    private fun remoteLook(id: UUID, now: Long): Selection? = remote.get(id)?.selection() ?: warmLooks[id]?.takeIf {
        profilePoll.contains(id) && it.fresh(now)
    }?.look()?.withoutLocked(unlocked)

    internal fun hasRemoteAppearance(id: UUID, now: Long): Boolean {
        val look = remoteLook(id, now)
        return look?.hasEquippedAppearance() == true || look?.hasPremium() == true || look?.wardrobeId("emote") != null ||
            TitansStaffCosmetics.hasAppearance(id)
    }

    private fun ensureCosmeticAccount() {
        if (TitansCosmeticAccounts.bind(ClientPlatform.localPlayerUuid())) {
            reset()
            preview = null; previewItemKind = null; previewLeftHand = false
            selectionSource = ""; selectionCache = Selection.empty()
            selectionUnlocked = emptySet()
        }
    }

    fun reset() {
        TitansStaffCosmetics.clear()
        TitansRenderResources.clear()
        TitansSprays.reset()
        TitansEmotes.stop()
        generation.incrementAndGet()
        job?.cancel(); job = null
        profileJob?.cancel(); profileJob = null
        profileCache = null
        cacheLoaded = false
        warmLooks = emptyMap()
        setProfileConnection(null)
        while (operations.isNotEmpty()) operations.removeFirst().complete(Result.failure(IllegalStateException("Minecraft account changed")))
        TitansSocial.reset()
        val previous = api
        api = null
        if (previous != null) PolyPlusClient.SCOPE.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                try { runInterruptible { previous.offline() } } catch (_: Exception) { }
                try { runInterruptible { previous.withdraw() } } catch (_: Exception) { }
            } finally { previous.close() }
        }
        owner = null; address = ""; published = null; confirmed = null; premiumAccount = null; unlocked = emptySet()
        pendingEquip = null; equipStatus = ""
        retry.succeeded(); nextPoll = 0L; nextCatalog = 0L; nextAccount = 0L
    }

    private fun setProfileConnection(connection: Any?) {
        profileJob?.cancel(); profileJob = null
        activityJobs.forEach { it.cancel() }
        activityJobs = emptyList()
        activityGeneration++
        profileConnection = connection
        profilePoll = PlayerProfilePoll()
        profileRetry.succeeded()
        nextRosterScan = 0L
        remote.clear()
    }

    private fun pollProfiles(id: UUID, mc: Minecraft, service: TitansApi, now: Long) {
        //? if > 1.8.9 {
        val connection = mc.connection
        //?} else {
        /*val connection = mc.networkHandler
        *///?}
        if (profileConnection !== connection) {
            setProfileConnection(connection)
            TitansStaffCosmetics.clear()
        }
        if (connection == null || mc.player == null) return
        if (nextRosterScan != 0L && now - nextRosterScan < 0) return
        nextRosterScan = now + 500_000_000L
        // The entity list and TAB list differ on proxy servers. Poll actual nearby avatars first.
        //? if > 1.8.9 {
        val online = connection.onlinePlayerIds
        //?} else {
        /*val online = connection.onlinePlayers.map { it.profile.id }
        *///?}
        val roster = LinkedHashSet<UUID>(online.size + 1)
        val nearby = TitansQuality.nearbyPlayers()
        roster.add(id)
        roster.addAll(nearby)
        roster.addAll(online)
        if (profilePoll.updateRoster(roster)) {
            remote.retain(roster)
            followActivity(service, profilePoll.players())
        }
        if (profileJob?.isActive == true || !profileRetry.ready()) return
        val schedule = profilePoll
        val players = schedule.takeDue(now, nearby)
        if (players.isEmpty()) return
        val epoch = generation.get()
        val store = profileCache ?: profileStore(mc, id).also { profileCache = it }
        val loadCache = !cacheLoaded
        profileJob = PolyPlusClient.SCOPE.launch(kotlinx.coroutines.Dispatchers.IO) {
            if (loadCache) {
                val saved = store.load(System.currentTimeMillis())
                ClientPlatform.runOnMain {
                    if (generation.get() == epoch && !cacheLoaded) {
                        warmLooks = saved
                        cacheLoaded = true
                    }
                }
            }
            try {
                val requestStarted = System.nanoTime()
                val envelope = runInterruptible { service.snapshot(players) }
                val snapshot = RemoteProfiles.parse(envelope, players)
                val seasonal = envelope.getAsJsonObject("seasonal")?.getAsJsonArray("unlocked")?.map { it.asString }?.toSet()
                val checkedAt = System.currentTimeMillis()
                val cacheable = CosmeticProfileCache.appearances(snapshot, checkedAt)
                ensureActive()
                ClientPlatform.runOnMain {
                    if (generation.get() == epoch && profilePoll === schedule) {
                        if (seasonal != null) unlocked = seasonal
                        remote.apply(snapshot, schedule.activeFrom(players), requestStarted)
                        warmLooks = CosmeticProfileCache.refreshed(warmLooks, cacheable, players, checkedAt)
                        profileRetry.succeeded()
                    }
                }
                runCatching { store.update(cacheable, players, checkedAt) }.onFailure {
                    logger.debug("Could not save the Badlion cosmetics cache ({})", it.javaClass.simpleName)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                ClientPlatform.runOnMain {
                    if (generation.get() == epoch && profilePoll === schedule) {
                        schedule.retry(players)
                        profileRetry.failed((failure as? TitansApi.Failure)?.retryAfterMillis() ?: 0)
                    }
                }
                logger.debug("Badlion player profile request will retry ({})", failure.javaClass.simpleName)
            }
        }
    }

    private fun profileStore(mc: Minecraft, id: UUID): CosmeticProfileCache {
        val scope = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
            .digest("$address\n$id".toByteArray(Charsets.UTF_8)))
        //? if > 1.8.9 {
        val root = mc.gameDirectory
        //?} else {
        /*val root = mc.gameDir
        *///?}
        return CosmeticProfileCache(root.toPath().resolve("badlion/cache/cosmetics-$scope.json"))
    }

    private fun followActivity(service: TitansApi, roster: List<UUID>) {
        activityJobs.forEach { it.cancel() }
        val subscription = ++activityGeneration
        val epoch = generation.get()
        activityJobs = roster.chunked(1024).map { players ->
            PolyPlusClient.SCOPE.launch(kotlinx.coroutines.Dispatchers.IO) {
                var cursor: String? = null
                var failures = 0
                while (isActive) {
                    try {
                        val batch = runInterruptible {
                            RemoteProfiles.parseActivity(service.cosmeticActivity(players, cursor), players)
                        }
                        ensureActive()
                        cursor = batch.cursor()
                        failures = 0
                        ClientPlatform.runOnMain {
                            if (generation.get() == epoch && activityGeneration == subscription) {
                                remote.acceptActivity(batch, profilePoll.activeFrom(players))
                            }
                        }
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        failures = minOf(failures + 1, 5)
                        val httpFailure = failure as? TitansApi.Failure
                        val retryMillis = when (httpFailure?.status()) {
                            404 -> 60_000L
                            429 -> maxOf(30_000L, httpFailure.retryAfterMillis())
                            else -> (1L shl failures) * 1000L
                        }
                        logger.debug("Badlion cosmetic activity will retry ({})", failure.javaClass.simpleName)
                        delay(retryMillis)
                    }
                }
            }
        }
    }

    private fun tick() {
        PolyPlusConfig.refreshLocalCombatOptions()
        LocalCombat.captureVelocityInput()
        LocalCombat.tick()
        ensureCosmeticAccount()
        TitansStaffCosmetics.invalidate()
        TitansCosmeticAccounts.flush()
        TitansEmotes.tick()
        TitansQuality.tick()
        TitansSocial.tick()
        TitansSprays.tick()
        TitansWorldRenderer.tick()
        if (!Options.titansEnabled || !PrivacyConsent.allowsOnlineServices()) {
            if (api != null) reset()
            status = if (Options.titansEnabled) "Online services disabled in privacy settings" else "Not connected"
            return
        }
        val id = ClientPlatform.localPlayerUuid()
        val endpoint = runCatching { TitansApi.endpoint(Options.titansEndpoint).toString() }.getOrElse {
            if (api != null) reset()
            status = "Use an HTTPS cosmetics address"; return
        }
        val token = MojangAuth.accessToken()
        if (owner != id || address != endpoint || api == null) {
            reset(); owner = id; address = endpoint
            val clientEpoch = generation.get()
            api = TitansApi(endpoint, id, ClientPlatform.localPlayerName()) { hash ->
                if (generation.get() != clientEpoch || owner != id || ClientPlatform.localPlayerUuid() != id) throw IllegalStateException("Minecraft account changed")
                val currentToken = MojangAuth.accessToken() ?: throw IllegalStateException("Microsoft sign-in required")
                if (!PolyAuthorization.authorizeSessionService(hash, id, currentToken)) throw IllegalStateException("Microsoft sign-in required")
                proofReport.get()?.takeIf { it.epoch == clientEpoch }?.joined?.invoke()
            }
        }
        val service = api ?: return
        val now = System.nanoTime()
        val mc = Minecraft.getInstance()
        pollProfiles(id, mc, service, now)
        if (TitansStaffCosmetics.allowed()) {
            val staffRoster = linkedSetOf(id)
            staffRoster.addAll(TitansQuality.nearbyPlayers())
            TitansStaffCosmetics.tick(service, staffRoster)
        }
        if (job?.isActive == true || !retry.ready() || now < nextPoll) return
        nextPoll = now + 3_000_000_000L
        val canPublish = token != null && mc.player != null
        val look = if (!canPublish) null else if (Options.titansShareLook) {
            TitansPremium.shared(id, TitansEmotes.shared(selection()))
        } else Selection.empty().withHologram(null)
        val write = look?.takeIf { published != it.toString() || now >= heartbeat }
        val withdraw = !canPublish && published != null
        val readAccount = token != null && now >= nextAccount
        val readCatalog = now >= nextCatalog
        if (write == null && !withdraw && !readAccount && !readCatalog && operations.isEmpty()) return
        val epoch = generation.get()
        val operation = operations.pollFirst()
        val savedAtRequest = Options.titansLook
        job = PolyPlusClient.SCOPE.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                var operationResult: JsonObject? = null
                if (readAccount || write != null || withdraw || operation != null) {
                    PolyAuthorization.withSessionJoinRetry { reportJoin ->
                        val report = ProofReport(epoch, reportJoin)
                        proofReport.set(report)
                        try {
                            if (readAccount) {
                                val verified = runInterruptible { service.account() }
                                ClientPlatform.runOnMain {
                                    if (generation.get() == epoch && owner == id) {
                                        confirmed = verified
                                        nextAccount = System.nanoTime() + 20_000_000_000L
                                    }
                                }
                                val premium = optionalRequest("premium dashboard") { service.premiumAccount(verified) }
                                ClientPlatform.runOnMain {
                                    if (generation.get() == epoch && owner == id) premiumAccount = premium
                                }
                            }
                            runInterruptible {
                                if (write != null) service.publish(write.json())
                                if (withdraw) service.withdraw()
                                operationResult = operation?.request?.invoke(service)
                            }
                        } catch (failure: TitansApi.Failure) {
                            if (failure.status() == 401) throw PolyAuthorization.SessionVerificationException(failure)
                            throw failure
                        } finally { proofReport.compareAndSet(report, null) }
                    }
                }
                val catalog = if (readCatalog) optionalRequest("cosmetics catalog") { service.catalog() } else null
                ClientPlatform.runOnMain {
                    if (generation.get() != epoch || owner != id) return@runOnMain
                    catalog?.getAsJsonObject("seasonal")?.getAsJsonArray("unlocked")?.let { ids -> unlocked = ids.map { it.asString }.toSet() }
                    if (readCatalog) nextCatalog = System.nanoTime() + if (catalog != null) 60_000_000_000L else 15_000_000_000L
                    if (write != null) {
                        if (published == null && remote.get(id) == null) profilePoll.retry(listOf(id))
                        published = write.toString()
                        if (pendingEquip == savedAtRequest && Options.titansLook == savedAtRequest && Options.titansShareLook) {
                            equipStatus = "Equipped · confirmed by the cosmetics service"
                            pendingEquip = null
                        }
                        heartbeat = System.nanoTime() + 30_000_000_000L
                    }
                    if (withdraw) published = null
                    operationResult?.let { operation?.complete?.invoke(Result.success(it)) }
                    retry.succeeded()
                    status = if (token == null) "Public cosmetics · Microsoft sign-in required to share" else "Connected"
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                ClientPlatform.runOnMain { if (generation.get() == epoch) operation?.complete?.invoke(Result.failure(cancelled)) }
                throw cancelled
            }
            catch (failure: Exception) {
                ClientPlatform.runOnMain {
                    if (generation.get() != epoch) return@runOnMain
                    operation?.complete?.invoke(Result.failure(failure))
                    if (pendingEquip != null && canPublish && Options.titansShareLook) {
                        equipStatus = "Equipped locally · synchronization will retry"
                    }
                    retry.failed((failure as? TitansApi.Failure)?.retryAfterMillis() ?: 0)
                    logger.debug("Badlion account or profile update will retry ({})", failure.javaClass.simpleName)
                    status = if ((failure as? TitansApi.Failure)?.status() == 404 && readAccount)
                        "Cosmetics service needs the account-state update"
                    else "Could not connect. Check your internet connection and try again."
                }
            }
        }
    }

    private suspend fun <T> optionalRequest(label: String, request: () -> T): T? = try {
        runInterruptible { request() }
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        logger.debug("Badlion {} request will retry ({})", label, failure.javaClass.simpleName)
        null
    }
}
