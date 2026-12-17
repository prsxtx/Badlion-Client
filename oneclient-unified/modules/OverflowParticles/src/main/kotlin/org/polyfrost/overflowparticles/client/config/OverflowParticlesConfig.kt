package org.polyfrost.overflowparticles.client.config

import club.sk1er.patcher.config.OldPatcherConfig
import dev.isxander.particlesenhanced.config.ParticlesEnhancedConfig
import org.apache.logging.log4j.LogManager
import org.polyfrost.oneconfig.api.config.v1.Config
import org.polyfrost.oneconfig.api.config.v1.Tree
import org.polyfrost.oneconfig.api.config.v1.Properties
import org.polyfrost.oneconfig.api.config.v1.Visualizer
import java.util.function.Supplier
import java.util.function.Consumer
import org.polyfrost.oneconfig.api.config.v1.annotations.Include
import org.polyfrost.oneconfig.api.config.v1.annotations.Slider
import org.polyfrost.oneconfig.api.config.v1.annotations.Switch
import org.polyfrost.oneconfig.api.config.v1.collect.impl.OneConfigCollector
import org.polyfrost.overflowparticles.client.particles.VanillaParticles

//? if >=1.16.5 {
import net.minecraft.core.particles.ParticleTypes
//?}

object OverflowParticlesConfig : Config("overflowparticles.json", "/assets/overflowparticles/overflowparticles.svg", "Particles", Category.COMBAT) {
    private val LOGGER = LogManager.getLogger("OverflowParticles / Config")

    private const val CONFIG_VERSION = 2

    @Switch(title = "Show Critical Hit Particles", subcategory = "General")
    @JvmStatic var showCritical = true
    @Slider(title = "Particle Multiplier", min = 0f, max = 10f, step = .1f, subcategory = "Particle Multiplier")
    @JvmStatic var hitMultiplier = 1f
    @Switch(title = "Affect Sharpness", subcategory = "Particle Multiplier")
    @JvmStatic var affectSharpness = true
    @Switch(title = "Affect Criticals", subcategory = "Particle Multiplier")
    @JvmStatic var affectCriticals = true
    @Switch(title = "Remove Vanilla Color Filter", subcategory = "General")
    @JvmStatic var removeColorFilter = false
    @Switch(title = "Potion Particle Glow", subcategory = "Glow")
    @JvmStatic var potionGlow = false
    @Switch(title = "Sharpness Particle Glow", subcategory = "Glow")
    @JvmStatic var sharpnessGlow = false
    @Switch(title = "Cloak Particle Glow", subcategory = "Glow")
    var cloakGlow = false
        set(value) { field = value; org.badlion.client.ParticleLighting.cloakGlow = value }
    @Switch(title = "Blood Particles", description = "Display red block fragments on your attacks.", subcategory = "Blood Particles")
    @JvmStatic var bloodParticles = false
    @Slider(title = "Blood Particle Count", min = 1f, max = 20f, step = 1f, subcategory = "Blood Particles")
    @JvmStatic var bloodCount = 6

    @Switch(title = "Global Mod Toggle", description = "Toggle all mod features on or off.")
    @JvmStatic
    var modEnabled = true

    @Include
    @JvmStatic
    var isCleanView = true

    @Switch(
        title = "Static Particle Color",
        description = "Disable particle lighting checks each frame.",
        subcategory = "Features"
    )
    @JvmStatic
    var isStaticParticleColor = false

    @Switch(
        title = "Particles No-Clip",
        description = "Allows particles to no clip through blocks by simply not checking for collisions.",
        subcategory = "Features"
    )
    var particleNoClip = false

    @Switch(
        title = "Particle Shield",
        description = "Remove particles that get too close to your eyes.",
        subcategory = "Particle Shield"
    )
    @JvmStatic
    var particleShield = false

    @Slider(
        title = "Shield Size",
        description = "Minimum distance in blocks between your eyes and any visible particle.",
        subcategory = "Particle Shield",
        min = 0f, max = 5f, step = 0.1f
    )
    @JvmStatic
    var shieldSize = 1.4f

    @Switch(
        title = "Always Critical Particles",
        subcategory = "Hit Particle"
    )
    var alwaysCritical = false

    @Switch(
        title = "Always Sharpness Particles",
        subcategory = "General"
    )
    var alwaysSharp = false

    @Switch(
        title = "Check Invulnerability",
        subcategory = "Hit Particle"
    )
    var checkInvulnerable = false

    @Include
    var configVersion = 0

    override fun initialize(byConfigManager: Boolean) {
        super.initialize(byConfigManager)
        org.badlion.client.ParticleLighting.cloakGlow = cloakGlow
        addCallback("cloakGlow") { value: Boolean -> org.badlion.client.ParticleLighting.cloakGlow = value; false }
        if (tree != null) disableAllUnless("modEnabled")
        try {
            migrate()
        } catch (e: Throwable) {
            LOGGER.error("Failed to migrate config to version {}", CONFIG_VERSION, e)
        }
    }

    private fun migrate() {
        if (tree == null || configVersion >= CONFIG_VERSION) return

        if (configVersion < 1) {
            isStaticParticleColor = false
        }

        if (configVersion < 2) {
            isCleanView = true
        }

        configVersion = CONFIG_VERSION
        save()
    }

    override fun makeTree(): Tree {
        val tree = super.makeTree()
        tree.put(Properties.functional(Supplier { !isCleanView }, Consumer { isCleanView = !it },
            "renderOwnParticles", "Render Own Particles", "Display particles around your own player.",
            Boolean::class.javaPrimitiveType!!).also {
            it.addMetadata("visualizer", Visualizer.SwitchVisualizer())
            it.addMetadata("category", "General")
            it.addMetadata("subcategory", "General")
        })
        PerParticleConfigManager.fillConfigs()

        val collector = OneConfigCollector()
        val priorityTypes = listOf(VanillaParticles.CRITICAL.id, VanillaParticles.CRITICAL_MAGIC.id)
        val orderedConfigs = PerParticleConfigManager.configs.entries.sortedBy {
            val index = priorityTypes.indexOf(it.value.particleType)
            if (index >= 0) index else priorityTypes.size
        }
        var i = -1
        for (particle in orderedConfigs) {
            i++
            try {
                val name = particle.key.toString()
                val t: Tree = Tree.tree(name)
                t.addMetadata(mapOf(
                    "title" to particle.value.name,
                    "description" to "Settings for the ${particle.value.name} particle.",
                    "icon" to "",
                    "category" to "General",
                    "subcategory" to "Customise Particles",
                    "canBeEnabled" to true,
                    "index" to i,
                    "collapsed" to (particle.value.particleType !in priorityTypes)
                ))
                //? if >=1.16.5 {
                 if (particle.value.particleType == ParticleTypes.BLOCK) {
                //?} else {
                /*if (particle.value.particleType == VanillaParticles.BLOCKS.id) {
                *///?}
                    collector.handle(t, PerParticleConfigManager.blockSetting, 0)
                    //todo t.addDependency("hideMode", "hideRunning")
                } else {
                    collector.handle(t, particle.value, 0)
                    particle.value.handle(t)
                }
                tree.put(t)
            } catch (e: Exception) {
                throw RuntimeException(e)
            }
        }
        return tree
    }

}
