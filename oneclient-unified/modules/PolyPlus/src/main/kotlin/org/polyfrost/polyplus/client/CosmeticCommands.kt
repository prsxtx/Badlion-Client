package org.polyfrost.polyplus.client

import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.minecraft.network.chat.Component
import org.badlion.titans.cosmetics.CosmeticCatalog
import org.badlion.titans.cosmetics.Selection
import org.polyfrost.polyplus.client.gui.PolyPlusOneConfigIntegration
import org.polyfrost.polyplus.client.titans.TitansEmotes
import org.polyfrost.polyplus.client.titans.TitansService

object CosmeticCommands {
    private typealias commands = PolyPlusCommands.commands
    private val kinds = listOf("cape", "shield", "wings", "hat", "companion", "sword", "bow", "emote")

    fun build(): LiteralArgumentBuilder<FabricClientCommandSource> {
        val root = commands.literal("cosmetics")
            .executes { PolyPlusOneConfigIntegration.openCosmetics(); Command.SINGLE_SUCCESS }
            .then(commands.literal("stop").executes { TitansEmotes.stop(); Command.SINGLE_SUCCESS })
            .then(commands.literal("clear").executes {
                TitansService.equip(Selection.empty())
                it.source.sendFeedback(Component.literal("Cosmetics cleared."))
                Command.SINGLE_SUCCESS
            })
            .then(commands.literal("active").executes {
                val look = TitansService.selection()
                for (kind in kinds) {
                    val id = if (kind in listOf("cape", "shield", "wings")) look.id(kind) else look.wardrobeId(kind)
                    it.source.sendFeedback(Component.literal("$kind: ${id ?: "none"}"))
                }
                Command.SINGLE_SUCCESS
            })
        val equip = commands.literal("equip")
        val list = commands.literal("list")
        val clear = commands.literal("clear")
        for (kind in kinds) {
            list.then(commands.literal(kind).executes {
                it.source.sendFeedback(Component.literal(CosmeticCatalog.entries(kind).joinToString(", ") { entry -> entry.id() }))
                Command.SINGLE_SUCCESS
            })
            clear.then(commands.literal(kind).executes {
                if (kind == "emote") TitansEmotes.stop() else TitansService.select(kind, null)
                Command.SINGLE_SUCCESS
            })
            equip.then(commands.literal(kind).then(
                commands.argument("id", StringArgumentType.greedyString())
                    .suggests { _, builder ->
                        CosmeticCatalog.entries(kind).forEach { builder.suggest(it.id()) }
                        builder.buildFuture()
                    }
                    .executes {
                        val id = StringArgumentType.getString(it, "id")
                        if (CosmeticCatalog.get(kind, id) == null) {
                            it.source.sendError(Component.literal("Unknown $kind cosmetic."))
                            0
                        } else if (kind == "emote") {
                            if (TitansEmotes.play(id)) Command.SINGLE_SUCCESS else 0
                        } else {
                            TitansService.select(kind, id)
                            Command.SINGLE_SUCCESS
                        }
                    },
            ))
        }
        return root.then(equip).then(list).then(clear)
    }
}
