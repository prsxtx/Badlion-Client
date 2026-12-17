package org.polyfrost.polyplus.client.features

import net.minecraft.client.Minecraft
import org.badlion.client.AdminFeatures
import org.badlion.titans.geometry.Vec3 as CombatVec
import org.polyfrost.polyplus.client.PolyPlusConfig
import org.polyfrost.polyplus.client.social.FriendsRepository
import org.polyfrost.polyplus.client.titans.TitansSocial
import org.polyfrost.polyplus.client.utils.ClientPlatform
import java.lang.ref.WeakReference
import java.util.Locale
import java.util.UUID
//? if > 1.8.9 {
import net.minecraft.client.server.IntegratedServer
import net.minecraft.server.level.ServerPlayer
import net.minecraft.tags.ItemTags
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.entity.projectile.ProjectileUtil
import net.minecraft.world.item.Items
import net.minecraft.world.level.ClipContext
import net.minecraft.world.phys.EntityHitResult
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3
//? if >= 26.3
import net.minecraft.world.item.component.SwingAnimation
//?} else {
/*import net.minecraft.entity.living.LivingEntity
import net.minecraft.entity.living.player.PlayerEntity as Player
import net.minecraft.item.AxeItem
import net.minecraft.item.Items
import net.minecraft.item.SwordItem
import net.minecraft.server.entity.living.player.ServerPlayerEntity as ServerPlayer
import net.minecraft.server.integrated.IntegratedServer
import net.minecraft.util.math.Vec3d as Vec3
import net.minecraft.world.HitResult
*///?}

object LocalCombat {
    private data class VelocityInput(val player: Player, val attacking: Boolean, val targeting: Boolean)

    @Volatile private var velocityInput: VelocityInput? = null
    private data class Diagnostic(val incoming: CombatVec, val applied: CombatVec, val explosion: Boolean, val time: Long)
    @Volatile private var diagnostic: Diagnostic? = null
    @Volatile private var comboDeadline = 0L
    private var pendingTarget = WeakReference<LivingEntity>(null)
    private var pendingDeadline = 0L
    @Volatile private var reachHeld = false
    @Volatile private var reachToggled = false
    @Volatile private var velocityHeld = false
    @Volatile private var velocityToggled = false
    private var contextPlayer: Any? = null
    private var contextWorld: Any? = null
    private var contextAccount: UUID? = null
    private var authorizedLastTick = false
    @Volatile private var smallImpulseAt = 0L
    var hudLines: List<String> = emptyList()
        private set
    var distanceLabel: String? = null
        private set

    fun resetTransientState() {
        reachHeld = false
        reachToggled = false
        velocityHeld = false
        velocityToggled = false
        comboDeadline = 0
        pendingTarget.clear()
        pendingDeadline = 0
        velocityInput = null
        diagnostic = null
        smallImpulseAt = 0
        hudLines = emptyList()
        distanceLabel = null
    }

    fun reachKey(pressed: Boolean) {
        reachHeld = pressed && AdminFeatures.enabled() && ClientPlatform.currentScreen() == null
        if (reachHeld && PolyPlusConfig.localReachKeyMode == 2) reachToggled = !reachToggled
    }

    fun velocityKey(pressed: Boolean) {
        velocityHeld = pressed && AdminFeatures.enabled() && ClientPlatform.currentScreen() == null
        if (velocityHeld && PolyPlusConfig.localVelocityKeyMode == 2) velocityToggled = !velocityToggled
    }

    private fun keyReason(mode: Int, bound: Boolean, held: Boolean, toggled: Boolean): String? = when {
        mode == 0 -> null
        !bound -> "Bind an activation key"
        mode == 1 && !held -> "Hold the activation key"
        mode == 2 && !toggled -> "Press the activation key"
        mode !in 0..2 -> "Invalid activation mode"
        else -> null
    }

    private fun reachReason(player: Player): String? {
        if (!PolyPlusConfig.localReach) return "Disabled"
        if (!AdminFeatures.enabled("reach")) return "Reach permission missing"
        keyReason(PolyPlusConfig.localReachKeyMode, PolyPlusConfig.localReachKey.isBound, reachHeld, reachToggled)?.let { return it }
        if (PolyPlusConfig.localReachWeapons && !holdsWeapon(player, true)) return "Weapon filter"
        if (PolyPlusConfig.localReachOnlySprinting && !player.isSprinting) return "Sprint required"
        if (PolyPlusConfig.localReachOnlyMoving) {
            //? if > 1.8.9 {
            val movement = player.deltaMovement
            val speed = movement.x * movement.x + movement.z * movement.z
            //?} else {
            /*val speed = player.velocityX * player.velocityX + player.velocityZ * player.velocityZ
            *///?}
            if (speed < 0.0001) return "Movement required"
        }
        if (!PolyPlusConfig.localReachPlayers && !PolyPlusConfig.localReachMobs) return "No target types selected"
        if (PolyPlusConfig.localReachCombo && System.nanoTime() >= comboDeadline) return "Waiting for a confirmed hit"
        return null
    }

    private fun allowedTarget(player: Player, entity: LivingEntity): Boolean {
        if (entity === player) return false
        if (entity !is Player) return PolyPlusConfig.localReachMobs
        if (!PolyPlusConfig.localReachPlayers) return false
        if (PolyPlusConfig.localReachExcludeTeam) {
            //? if > 1.8.9 {
            if (player.isAlliedTo(entity)) return false
            //?} else {
            /*if (player.isInSameTeam(entity)) return false
            *///?}
        }
        if (PolyPlusConfig.localReachExcludeFriends) {
            if (FriendsRepository.isFriend(entity.uuid)) return false
            if (TitansSocial.fresh() && TitansSocial.state()?.friends()?.any { it.uuid() == entity.uuid } == true) return false
        }
        return true
    }

    @JvmStatic
    fun attackAttempt(entity: Any?) {
        val player = Minecraft.getInstance().player ?: return
        if (!PolyPlusConfig.localReach || !PolyPlusConfig.localReachCombo || !AdminFeatures.enabled()) return
        if (entity !is LivingEntity || !allowedTarget(player, entity)) return
        pendingTarget = WeakReference(entity)
        pendingDeadline = System.nanoTime() + 1_000_000_000L
    }

    @JvmStatic
    fun confirmedDamage(targetId: Int, attackerId: Int) {
        val player = Minecraft.getInstance().player ?: return
        val target = pendingTarget.get() ?: return
        val now = System.nanoTime()
        if (!PolyPlusConfig.localReachCombo || !PolyPlusConfig.localReach || !AdminFeatures.enabled() ||
            now > pendingDeadline || networkId(target) != targetId ||
            attackerId >= 0 && attackerId != networkId(player)) return
        comboDeadline = now + PolyPlusConfig.localReachComboMillis.coerceIn(100, 3000) * 1_000_000L
        pendingTarget.clear()
        pendingDeadline = 0
    }

    private fun activeServer(): IntegratedServer? {
        val client = Minecraft.getInstance()
        //? if > 1.8.9 {
        val server = client.singleplayerServer ?: return null
        val hostConnection = client.connection?.connection?.isMemoryConnection == true
        //?} else {
        /*val server = client.server ?: return null
        val hostConnection = client.networkHandler?.connection?.isLocal == true
        *///?}
        return server.takeIf { hostConnection && AdminFeatures.enabled() }
    }

    @JvmStatic
    fun removeMissDelay(): Boolean =
        PolyPlusConfig.localNoHitDelay && Minecraft.getInstance().player != null && AdminFeatures.enabled("nohitdelay")

    @JvmStatic
    fun extendedAttack(): Boolean {
        val server = activeServer()
        val client = Minecraft.getInstance()
        val player = client.player ?: return false
        if (reachReason(player) != null) return false
        if (player.isSpectator || !player.isAlive || player.isUsingItem) return false
        //? if > 1.8.9 {
        if (client.cameraEntity !== player || client.hitResult?.type == HitResult.Type.ENTITY) return false
        val direction = player.getViewVector(1f)
        //?} else {
        /*if (client.camera !== player || client.crosshairTarget?.type == HitResult.Type.ENTITY) return false
        val direction = player.getRotationVector(1f)
        *///?}
        val distance = PolyPlusConfig.localReachDistance.toDouble().takeIf(Double::isFinite)?.coerceIn(3.0, 6.0) ?: return false
        val throughBlocks = PolyPlusConfig.localReachThroughBlocks
        val selected = target(player, direction, distance, throughBlocks) ?: return false
        val targetId = networkId(selected)
        val owner = player.uuid
        if (server != null) {
            attackAttempt(selected)
            val attack = Runnable {
                if (activeServer() !== server || reachReason(player) != null) return@Runnable
                val attacker = hostPlayer(server) ?: return@Runnable
                if (attacker.uuid != owner || attacker.isSpectator || !attacker.isAlive || attacker.isUsingItem) return@Runnable
                val entity = target(attacker, direction, distance, throughBlocks && PolyPlusConfig.localReachThroughBlocks)
                if (entity != null && networkId(entity) == targetId) attacker.attack(entity)
            }
            //? if > 1.8.9 {
            server.execute(attack)
            //?} else {
            /*server.executeTask(attack)
            *///?}
        } else {
            // Use the normal attack packet and local attack processing for external servers.
            //? if > 1.8.9 {
            val interaction = client.gameMode ?: return false
            interaction.attack(player, selected)
            //?} else {
            /*val interaction = client.interactionManager ?: return false
            interaction.attackEntity(player, selected)
            *///?}
        }
        //? if > 1.8.9 {
        //? if >= 26.3
        player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false)
        //? if < 26.3
        //player.swing(InteractionHand.MAIN_HAND)
        //?} else {
        /*player.swingArm()
        *///?}
        return true
    }

    // The legacy mob spawn packet synchronizes the entity ID while the client generates its own UUID.
    private fun networkId(entity: LivingEntity): Int {
        //? if > 1.8.9
        return entity.id
        //? if = 1.8.9
        //return entity.networkId
    }

    private fun target(player: Player, direction: Vec3, distance: Double, throughBlocks: Boolean): LivingEntity? {
        val eye = player.getEyePosition(1f)
        //? if > 1.8.9 {
        val delta = direction.scale(distance)
        val end = eye.add(delta)
        var limit = distance * distance
        if (!throughBlocks) {
            val block = player.level().clip(ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player))
            if (block.type == HitResult.Type.BLOCK) limit = eye.distanceToSqr(block.location)
        }
        return ProjectileUtil.getEntityHitResult(player, eye, end, player.boundingBox.expandTowards(delta).inflate(1.0),
            { it is LivingEntity && it.isAlive && !it.isSpectator && it.isPickable && it.isAttackable && allowedTarget(player, it) }, limit)
            ?.entity as? LivingEntity
        //?} else {
        /*val dx = direction.x * distance
        val dy = direction.y * distance
        val dz = direction.z * distance
        val end = eye.add(dx, dy, dz)
        var limit = distance * distance
        if (!throughBlocks) {
            val block = player.world.rayTrace(eye, end)
            if (block?.type == HitResult.Type.BLOCK) limit = eye.squaredDistanceTo(block.facePos)
        }
        var closest: LivingEntity? = null
        for (entity in player.world.getEntities(player, player.shape.expanded(dx, dy, dz).grown(1.0, 1.0, 1.0))) {
            if (entity !is LivingEntity || !entity.isAlive || !entity.canBePunched() || entity is Player && entity.isSpectator) continue
            if (!allowedTarget(player, entity)) continue
            val margin = entity.pickRadius.toDouble()
            val shape = entity.shape.grown(margin, margin, margin)
            val hitDistance = if (shape.contains(eye)) 0.0 else eye.squaredDistanceTo(shape.clip(eye, end)?.facePos ?: continue)
            if (hitDistance < limit) {
                closest = entity
                limit = hitDistance
            }
        }
        return closest
        *///?}
    }

    // The integrated server consumes one snapshot of the client input and crosshair.
    fun captureVelocityInput() {
        if (!PolyPlusConfig.localVelocity ||
            !(PolyPlusConfig.localVelocityOnlyClicking || PolyPlusConfig.localVelocityOnlyTarget)) {
            velocityInput = null
            return
        }
        val client = Minecraft.getInstance()
        val player = client.player
        if (player == null || ClientPlatform.currentScreen() != null) {
            velocityInput = null
            return
        }
        //? if > 1.8.9 {
        val attacking = client.options.keyAttack.isDown
        val aimed = (client.hitResult as? EntityHitResult)?.entity
        //?} else {
        /*val attacking = client.options.attackKey.isPressed
        val aimed = client.crosshairTarget?.takeIf { it.type == HitResult.Type.ENTITY }?.entity
        *///?}
        velocityInput = VelocityInput(player, attacking, aimed is LivingEntity && aimed !== player && aimed.isAlive)
    }

    private fun holdsWeapon(player: Player, reach: Boolean = false): Boolean {
        val sword = if (reach) PolyPlusConfig.localReachSword else PolyPlusConfig.localVelocitySword
        val axe = if (reach) PolyPlusConfig.localReachAxe else PolyPlusConfig.localVelocityAxe
        val stick = if (reach) PolyPlusConfig.localReachStick else PolyPlusConfig.localVelocityStick
        //? if > 1.8.9 {
        val stack = player.mainHandItem
        return stick && stack.`is`(Items.STICK) || sword && stack.`is`(ItemTags.SWORDS) || axe && stack.`is`(ItemTags.AXES)
        //?} else {
        /*val item = player.itemInHand?.item ?: return false
        return stick && item === Items.STICK || sword && item is SwordItem || axe && item is AxeItem
        *///?}
    }

    private fun hostPlayer(server: IntegratedServer): ServerPlayer? {
        val host = Minecraft.getInstance().player?.uuid ?: return null
        //? if > 1.8.9
        return server.playerList.getPlayer(host)
        //? if = 1.8.9
        //return server.playerManager.get(host)
    }

    @JvmStatic
    fun scaleKnockback(entity: LivingEntity): Boolean {
        if (!PolyPlusConfig.localVelocity || entity !is ServerPlayer) return false
        val server = activeServer() ?: return false
        if (hostPlayer(server) !== entity) return false
        return velocityFilters(entity)
    }

    @JvmStatic
    fun scaleReceivedVelocity(entity: Any?): Boolean {
        val player = Minecraft.getInstance().player ?: return false
        if (entity !== player || !PolyPlusConfig.localVelocity || activeServer() != null) return false
        return velocityFilters(player)
    }

    @JvmStatic
    fun scaleReceivedExplosion(entity: Any?): Boolean {
        val player = Minecraft.getInstance().player ?: return false
        return entity === player && PolyPlusConfig.localVelocity && velocityFilters(player)
    }

    private fun velocityFilters(entity: Player): Boolean {
        return velocityReason(entity) == null
    }

    private fun velocityReason(entity: Player): String? {
        if (!PolyPlusConfig.localVelocity) return "Disabled"
        if (!AdminFeatures.enabled("velocity")) return "Velocity permission missing"
        keyReason(PolyPlusConfig.localVelocityKeyMode, PolyPlusConfig.localVelocityKey.isBound, velocityHeld, velocityToggled)?.let { return it }
        val player = Minecraft.getInstance().player ?: return "Join a world"
        if (PolyPlusConfig.localVelocityWeapons && !holdsWeapon(entity)) return "Weapon filter"
        //? if > 1.8.9 {
        val grounded = entity.onGround()
        //?} else {
        /*val grounded = entity.onGround
        *///?}
        if (PolyPlusConfig.localVelocityGroundMode == 1 && !grounded) return "Ground required"
        if (PolyPlusConfig.localVelocityGroundMode == 2 && grounded) return "Air required"
        val input = velocityInput?.takeIf { it.player === player }
        if (PolyPlusConfig.localVelocityOnlyClicking && input?.attacking != true) return "Attack key required"
        if (PolyPlusConfig.localVelocityOnlyTarget && input?.targeting != true) return "Living target required"
        return null
    }

    @JvmStatic
    fun transformVelocity(before: CombatVec, incoming: CombatVec, explosion: Boolean): CombatVec {
        val change = incoming.subtract(before)
        val minimum = PolyPlusConfig.localVelocityMinimumImpulse.takeIf(Float::isFinite)?.coerceIn(0f, 2f) ?: 0f
        if (change.length() < minimum) {
            smallImpulseAt = System.nanoTime()
            return incoming
        }
        smallImpulseAt = 0
        val separate = explosion && PolyPlusConfig.localVelocitySeparateExplosions
        val horizontal = if (separate) PolyPlusConfig.localVelocityExplosionHorizontal.coerceIn(0, 100) / 100.0 else horizontalKnockback()
        val vertical = if (separate) PolyPlusConfig.localVelocityExplosionVertical.coerceIn(0, 100) / 100.0 else verticalKnockback()
        val applied = CombatVec(change.x * horizontal, change.y * vertical, change.z * horizontal)
        if (PolyPlusConfig.combatVelocityDiagnostic) diagnostic = Diagnostic(change, applied, explosion, System.nanoTime())
        return before.add(applied)
    }

    fun tick() {
        val client = Minecraft.getInstance()
        val player = client.player
        //? if > 1.8.9 {
        val world = client.level
        //?} else {
        /*val world = client.world
        *///?}
        val account = ClientPlatform.localPlayerUuid()
        val authorized = AdminFeatures.enabled()
        if (player !== contextPlayer || world !== contextWorld || account != contextAccount ||
            authorizedLastTick && !authorized) resetTransientState()
        contextPlayer = player
        contextWorld = world
        contextAccount = account
        authorizedLastTick = authorized
        if (player == null || !authorized || !player.isAlive) {
            resetTransientState()
            hudLines = emptyList()
            distanceLabel = null
            return
        }
        if (ClientPlatform.currentScreen() != null) {
            reachHeld = false
            velocityHeld = false
        }
        if (!PolyPlusConfig.combatStatusHud && !PolyPlusConfig.combatDistanceHud && !PolyPlusConfig.combatVelocityDiagnostic) {
            hudLines = emptyList()
            distanceLabel = null
            return
        }
        val lines = ArrayList<String>(3)
        if (PolyPlusConfig.combatStatusHud) {
            val reach = reachReason(player) ?: if (PolyPlusConfig.localReachCombo)
                "Active · " + format((comboDeadline - System.nanoTime()).coerceAtLeast(0) / 1_000_000_000.0) + " s" else "Active"
            val velocity = velocityReason(player) ?: if (smallImpulseAt != 0L && System.nanoTime() - smallImpulseAt < 2_000_000_000L)
                "Below minimum impulse" else "Active"
            lines.add("Reach: $reach")
            lines.add("Velocity: $velocity")
        }
        diagnostic?.takeIf { PolyPlusConfig.combatVelocityDiagnostic && System.nanoTime() - it.time < 3_000_000_000L }?.let {
            lines.add((if (it.explosion) "Explosion " else "Velocity ") + vectorLabel(it.incoming) + " → " + vectorLabel(it.applied))
        }
        hudLines = lines
        distanceLabel = if (PolyPlusConfig.combatDistanceHud && PolyPlusConfig.localReach) {
            //? if > 1.8.9 {
            val direction = player.getViewVector(1f)
            //?} else {
            /*val direction = player.getRotationVector(1f)
            *///?}
            val entity = target(player, direction, 6.0, PolyPlusConfig.localReachThroughBlocks)
            if (entity == null) "Reach: no target" else "Target: " + format(player.distanceTo(entity).toDouble()) +
                " b / " + format(PolyPlusConfig.localReachDistance.toDouble()) + " b"
        } else null
    }

    private fun format(value: Double): String = String.format(Locale.ROOT, "%.2f", value)
    private fun vectorLabel(value: CombatVec): String = "(" + format(value.x) + ", " + format(value.y) + ", " + format(value.z) + ")"

    @JvmStatic
    fun horizontalKnockback(): Double = PolyPlusConfig.localVelocityHorizontal.coerceIn(0, 100) / 100.0

    @JvmStatic
    fun verticalKnockback(): Double = PolyPlusConfig.localVelocityVertical.coerceIn(0, 100) / 100.0
}
