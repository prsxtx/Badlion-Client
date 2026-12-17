package org.polyfrost.polyplus.client.serverapi

import io.netty.buffer.Unpooled
//? if > 1.8.9 {
import net.fabricmc.fabric.api.client.networking.v1.ClientLoginNetworking
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.minecraft.client.multiplayer.resolver.ServerAddress
import net.minecraft.network.Connection
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.chat.Component
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.Identifier
import org.polyfrost.polyplus.mixin.client.access.ClientHandshakePacketListenerAccessor
//?} else {
/*import com.google.common.net.HostAndPort
import java.net.InetSocketAddress
import net.minecraft.client.Minecraft
import net.minecraft.client.network.handler.ClientPlayNetworkHandler
import net.minecraft.network.PacketByteBuf
import net.minecraft.network.packet.c2s.play.CustomPayloadC2SPacket
import org.polyfrost.polyplus.client.utils.ClientPlatform
*///?}
import org.apache.logging.log4j.LogManager
import org.badlion.anticheat.ClientStartProfiles
import org.badlion.anticheat.InstallationFingerprint
import org.badlion.anticheat.IntegrityProtocol
import org.badlion.anticheat.NativeModuleWatch
import org.badlion.anticheat.WindowsKernelMonitor
import org.oneclient.unified.runtime.UnifiedPlatform
import java.nio.file.Files
import java.util.Locale
import java.util.Properties
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

object BadlionIntegrity {
    fun initialize() {
        //? if > 1.8.9 {
        register()
        //?}
        if (java.lang.Boolean.getBoolean("badlion.integrity.exportProfile")) {
            worker.execute {
                runCatching {
                    InstallationFingerprint.exportProfile(UnifiedPlatform.loader().gameDir, InstallationFingerprint.scan())
                }.onFailure { logger.warn("Could not export the integrity profile", it) }
            }
        }
        if (java.lang.Boolean.getBoolean("badlion.integrity.exportStartProfile")) {
            CompletableFuture.delayedExecutor(15, TimeUnit.SECONDS, worker).execute {
                runCatching {
                    val files = InstallationFingerprint.withLaunchFiles(InstallationFingerprint.scan(),
                        java.lang.Boolean.getBoolean("badlion.integrity.exportRuntimeFingerprint"))
                    InstallationFingerprint.exportStartProfile(UnifiedPlatform.loader().gameDir, files, nativeModules.approvedDllDraft())
                }.onFailure { logger.warn("Could not export the BAC start profile draft", it) }
            }
        }
    }

    private val logger = LogManager.getLogger("Badlion Client/Integrity")
    private val scanning = AtomicBoolean()
    private val nativeModules = NativeModuleWatch()
    private val kernelModules = WindowsKernelMonitor()
    private val worker = Executors.newSingleThreadExecutor { task ->
        Thread(task, "Badlion installation integrity").apply { isDaemon = true }
    }

    //? if > 1.8.9 {
    @Volatile
    private var checkedConnection: Connection? = null

    private fun register() {
        //? if >= 26.1 {
        PayloadTypeRegistry.serverboundPlay().register(Payload.TYPE, Payload.CODEC)
        PayloadTypeRegistry.clientboundPlay().register(Payload.TYPE, Payload.CODEC)
        //?} else {
        /*PayloadTypeRegistry.playC2S().register(Payload.TYPE, Payload.CODEC)
        PayloadTypeRegistry.playS2C().register(Payload.TYPE, Payload.CODEC)
        *///?}

        val login = Identifier.fromNamespaceAndPath(IntegrityProtocol.NAMESPACE, IntegrityProtocol.LOGIN)
        ClientLoginNetworking.registerGlobalReceiver(login) { client, handler, buffer, _ ->
            val access = handler as ClientHandshakePacketListenerAccessor
            val server = access.`polyplus$getServerData`() ?: return@registerGlobalReceiver CompletableFuture.completedFuture(null)
            if (buffer.readableBytes() != IntegrityProtocol.NONCE_BYTES || !approved(server.ip)) {
                return@registerGlobalReceiver CompletableFuture.completedFuture(null)
            }
            val challenge = ByteArray(IntegrityProtocol.NONCE_BYTES).also { buffer.readBytes(it) }
            val connection = access.`polyplus$getConnection`()
            client.execute {
                if (connection.isConnected) {
                    access.`polyplus$getUpdateStatus`().accept(Component.literal("Enabling Badlion Anti-Cheat…"))
                }
            }
            scan(challenge, connection, showStatus = true).thenApply { response ->
                if (response == null || !connection.isConnected) {
                    kernelModules.disconnected(connection)
                    return@thenApply null
                }
                checkedConnection = connection
                FriendlyByteBuf(Unpooled.wrappedBuffer(response))
            }
        }

        ClientPlayNetworking.registerGlobalReceiver(Payload.TYPE) { payload, context ->
            val handler = context.client().connection ?: return@registerGlobalReceiver
            if (handler.connection !== checkedConnection) return@registerGlobalReceiver
            scan(payload.bytes, handler.connection).thenAccept { response ->
                if (response == null) return@thenAccept
                context.client().execute {
                    if (context.client().connection === handler && handler.connection === checkedConnection) {
                        ClientPlayNetworking.send(Payload(response))
                    } else {
                        kernelModules.disconnected(handler.connection)
                    }
                }
            }
        }
        ClientPlayConnectionEvents.DISCONNECT.register { handler, _ ->
            if (handler.connection === checkedConnection) checkedConnection = null
            kernelModules.disconnected(handler.connection)
        }
    }
    //?} else {
    /*@JvmStatic
    fun onLegacyPayload(channel: String, buffer: PacketByteBuf, handler: ClientPlayNetworkHandler) {
        if (channel != IntegrityProtocol.LEGACY_PLAY || buffer.readableBytes() != IntegrityProtocol.NONCE_BYTES) return
        val client = Minecraft.getInstance()
        val address = client.currentServerEntry?.ip ?: (handler.connection.address as? InetSocketAddress)?.let {
            HostAndPort.fromParts(it.address?.hostAddress ?: it.hostString, it.port).toString()
        } ?: return
        if (client.networkHandler !== handler || !approved(address)) return
        val challenge = ByteArray(IntegrityProtocol.NONCE_BYTES)
        buffer.getBytes(buffer.readerIndex(), challenge)
        scan(challenge, handler.connection).thenAccept { response ->
            if (response == null) return@thenAccept
            ClientPlatform.runOnMain {
                if (client.networkHandler === handler && handler.connection.isConnected) {
                    handler.sendPacket(CustomPayloadC2SPacket(
                        IntegrityProtocol.LEGACY_PLAY, PacketByteBuf(Unpooled.wrappedBuffer(response))
                    ))
                } else {
                    kernelModules.disconnected(handler.connection)
                }
            }
        }
    }

    @JvmStatic
    fun onLegacyDisconnect(handler: ClientPlayNetworkHandler) {
        kernelModules.disconnected(handler.connection)
    }
    *///?}

    private fun approved(address: String): Boolean {
        val servers = runCatching {
            settings().getProperty("servers", "").split(',').map { endpoint(it.trim()) }
        }.getOrDefault(emptyList())
        return endpoint(address)?.let { it in servers } ?: false
    }

    private fun settings(): Properties {
        val file = UnifiedPlatform.loader().gameDir.resolve("config/badlion-anticheat.properties")
        val settings = Properties()
        Files.newInputStream(file).use { settings.load(it) }
        return settings
    }

    private fun endpoint(address: String): Pair<String, Int>? {
        if (address.isBlank()) return null
        //? if > 1.8.9 {
        if (!ServerAddress.isValidAddress(address)) return null
        val parsed = ServerAddress.parseString(address)
        return parsed.host.trimEnd('.').lowercase(Locale.ROOT) to parsed.port
        //?} else {
        /*val parsed = runCatching { HostAndPort.fromString(address).withDefaultPort(25565) }.getOrNull() ?: return null
        return parsed.hostText.trimEnd('.').lowercase(Locale.ROOT) to parsed.port
        *///?}
    }

    private fun scan(challenge: ByteArray, connection: Any, showStatus: Boolean = false): CompletableFuture<ByteArray?> {
        if (challenge.size != IntegrityProtocol.NONCE_BYTES || !scanning.compareAndSet(false, true)) {
            return CompletableFuture.completedFuture(null)
        }
        val executor = if (showStatus) CompletableFuture.delayedExecutor(650, TimeUnit.MILLISECONDS, worker) else worker
        return CompletableFuture.supplyAsync({
            try {
                val options = settings()
                val checked = ClientStartProfiles.verify(UnifiedPlatform.loader().gameDir,
                    options.getProperty("require-signed-profile", "false").toBoolean(),
                    options.getProperty("require-runtime-profile", "false").toBoolean(), InstallationFingerprint.scan())
                val report = checked.policy()?.let {
                    val kernelSignal = options.getProperty("windows-kernel-monitor", "false").toBoolean() &&
                        kernelModules.observedNewDlls(connection)
                    nativeModules.inspect(it, checked.report(), kernelSignal)
                } ?: nativeModules.inspect(connection, checked.report())
                IntegrityProtocol.encode(challenge, report)
            } catch (failure: Exception) {
                kernelModules.disconnected(connection)
                logger.warn("Could not read the installation fingerprints", failure)
                null
            } finally {
                scanning.set(false)
            }
        }, executor)
    }

    //? if > 1.8.9 {
    private class Payload(val bytes: ByteArray) : CustomPacketPayload {
        override fun type(): CustomPacketPayload.Type<Payload> = TYPE

        companion object {
            val TYPE = CustomPacketPayload.Type<Payload>(
                Identifier.fromNamespaceAndPath(IntegrityProtocol.NAMESPACE, IntegrityProtocol.PLAY)
            )
            val CODEC: StreamCodec<FriendlyByteBuf, Payload> = StreamCodec.of(
                { buffer, payload -> buffer.writeBytes(payload.bytes) },
                { buffer ->
                    val size = buffer.readableBytes()
                    if (size != IntegrityProtocol.NONCE_BYTES) {
                        buffer.skipBytes(size)
                        Payload(byteArrayOf())
                    } else {
                        Payload(ByteArray(size).also { buffer.readBytes(it) })
                    }
                }
            )
        }
    }
    //?}
}
