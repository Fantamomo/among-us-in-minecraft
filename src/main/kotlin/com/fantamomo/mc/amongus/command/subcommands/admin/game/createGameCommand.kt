package com.fantamomo.mc.amongus.command.subcommands.admin.game

import com.fantamomo.mc.adventure.text.*
import com.fantamomo.mc.amongus.AmongUs
import com.fantamomo.mc.amongus.area.GameArea
import com.fantamomo.mc.amongus.command.PaperCommand
import com.fantamomo.mc.amongus.command.Permissions
import com.fantamomo.mc.amongus.command.Permissions.required
import com.fantamomo.mc.amongus.command.arguments.GameAreaArgumentType
import com.fantamomo.mc.amongus.command.sendMessage
import com.fantamomo.mc.amongus.game.Game
import com.fantamomo.mc.amongus.game.GameManager
import com.fantamomo.mc.amongus.languages.component
import com.fantamomo.mc.amongus.languages.numeric
import com.fantamomo.mc.amongus.languages.string
import com.fantamomo.mc.brigadier.*
import com.mojang.brigadier.arguments.IntegerArgumentType
import io.papermc.paper.command.brigadier.CommandSourceStack
import net.kyori.adventure.text.format.NamedTextColor

internal fun PaperCommand.createGameCommand() = literal("create") {
    Permissions.ADMIN_GAME_CREATE.required()
    argument("area", GameAreaArgumentType) {
        argument("maxPlayers", IntegerArgumentType.integer(1, 16)) {
            createGameCommandExecute()
        }
        createGameCommandExecute()
    }
}

private fun KtArgumentCommandBuilder<CommandSourceStack, *>.createGameCommandExecute() = execute {
    val area = arg<GameArea>("area")

    val missedLocations = area.getMissedLocations()
    if (missedLocations.isNotEmpty()) {
        sendMessage {
            translatable("command.error.admin.game.create.missing_locations") {
                args {
                    component("missing") {
                        var first = true
                        for (missedLocation in missedLocations) {
                            if (first) first = false
                            else text(", ", NamedTextColor.GRAY)
                            translatable("area.location.name.$missedLocation") {
                                hoverEvent(KHoverEventType.ShowText) {
                                    translatable("area.location.description.$missedLocation")
                                }
                            }
                        }
                    }
                }
            }
        }
        return@execute 0
    }

    val worldFolder = area.worldFolder
    val worldContainer = AmongUs.server.worldContainer.toPath().toAbsolutePath()
    val path = worldContainer.resolve(worldFolder).toAbsolutePath()
    if (worldFolder.isEmpty() || path == worldContainer) {
        sendMessage {
            translatable("command.error.admin.game.create.missing_world_location")
        }
        return@execute NO_SUCCESS
    }

    val maxPlayers = optionalArg<Int>("maxPlayers") ?: Game.DEFAULT_MAX_PLAYERS

    sendMessage {
        translatable("command.success.admin.game.create.creating") {
            args {
                string("area", area.name)
            }
        }
    }

    GameManager.createGame(area, maxPlayers) { game ->
        if (game != null) {
            sendMessage {
                translatable("command.success.admin.game.create") {
                    args {
                        string("area", area.name)
                        numeric("max_players", maxPlayers)
                        string("world", game.world.name.replace('\\', '/').substringAfterLast('/'))
                        string("code", game.code)
                    }
                }
            }
        } else {
            sendMessage {
                translatable("command.error.admin.game.create.failed")
            }
        }
    }

    return@execute SINGLE_SUCCESS
}