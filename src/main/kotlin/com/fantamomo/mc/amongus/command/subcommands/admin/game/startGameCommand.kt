package com.fantamomo.mc.amongus.command.subcommands.admin.game

import com.fantamomo.mc.adventure.text.args
import com.fantamomo.mc.adventure.text.translatable
import com.fantamomo.mc.amongus.command.PaperCommand
import com.fantamomo.mc.amongus.command.Permissions
import com.fantamomo.mc.amongus.command.Permissions.required
import com.fantamomo.mc.amongus.command.arguments.GameArgumentType
import com.fantamomo.mc.amongus.command.sendMessage
import com.fantamomo.mc.amongus.game.Game
import com.fantamomo.mc.amongus.game.GamePhase
import com.fantamomo.mc.amongus.languages.string
import com.fantamomo.mc.amongus.player.PlayerManager
import com.fantamomo.mc.amongus.settings.SettingsKey
import com.fantamomo.mc.brigadier.*
import com.mojang.brigadier.arguments.BoolArgumentType
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.entity.Player

internal fun PaperCommand.startGameCommand() = literal("start") {
    Permissions.ADMIN_GAME_START.required()
    argument("game", GameArgumentType.INSTANCE) {
        requires { executor is Player }
        argument("direct", BoolArgumentType.bool()) {
            startGameCommandExecute()
        }
        startGameCommandExecute()
    }
    startGameCommandExecute()
}

private fun KtCommandBuilder<CommandSourceStack, *>.startGameCommandExecute() = execute {
    var game = optionalArg<Game>("game")
    val sender = source.sender

    val direct = optionalArg<Boolean>("direct") ?: false

    if (game == null) {
        val execute = source.executor as? Player
        if (execute == null) {
            sendMessage {
                translatable("command.error.admin.game.start.not_a_player")
            }
            return@execute 0
        }
        val amongUsPlayer = PlayerManager.getPlayer(execute.uniqueId)
        if (amongUsPlayer == null) {
            sendMessage {
                if (sender == execute) {
                    translatable("command.error.admin.game.start.not_joined")
                } else {
                    translatable("command.error.admin.game.start.not_joined_other") {
                        args {
                            string("player", execute.name)
                        }
                    }
                }
            }
            return@execute 0
        }
        game = amongUsPlayer.game
    }
    if (game.phase != GamePhase.LOBBY) {
        sendMessage {
            translatable("command.error.admin.game.start.already_started") {
                args {
                    string("game", game.code)
                }
            }
        }
        return@execute 0
    }

    if (game.players.size < Game.NEEDED_PLAYERS_FOR_START && game.settings[SettingsKey.DEV.DO_WIN_CHECK]) {
        sendMessage {
            translatable("command.error.admin.game.start.not_enough_players") {
                args {
                    string("game", game.code)
                }
            }
        }
        return@execute 0
    }

    if (direct) {
        game.start()
        sendMessage {
            translatable("command.success.admin.game.start.direct")
        }
    } else {
        game.startStartCooldown()
        sendMessage {
            translatable("command.success.admin.game.start")
        }
    }
    SINGLE_SUCCESS
}
