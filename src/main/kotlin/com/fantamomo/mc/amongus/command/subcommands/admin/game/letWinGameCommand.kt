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
import com.fantamomo.mc.amongus.role.Team
import com.fantamomo.mc.brigadier.*
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.entity.Player

internal fun PaperCommand.letWinGameCommand() = literal("letwin") {
    Permissions.ADMIN_GAME_LET_WIN.required()
    Team.teams.forEach(::letWinGameCommandArgument)
}

private fun PaperCommand.letWinGameCommandArgument(team: Team, step: Boolean = false) {
    if (team is Team.NEUTRAL && !step) {
        literal("neutral") {
            letWinGameCommandArgument(team, true)
        }
        return
    }
    literal(team.name) {
        argument("game", GameArgumentType(false)) {
            letWinGameCommandExecute(team)
        }
        letWinGameCommandExecute(team)
    }
}

private fun KtCommandBuilder<CommandSourceStack, *>.letWinGameCommandExecute(team: Team) = execute {
    var game = optionalArg<Game>("game")

    if (game == null) {
        val execute = source.executor as? Player
        if (execute == null) {
            sendMessage {
                translatable("command.error.admin.game.letwin.not_a_player")
            }
            return@execute 0
        }
        val amongUsPlayer = PlayerManager.getPlayer(execute.uniqueId)
        if (amongUsPlayer == null) {
            sendMessage {
                translatable("command.error.admin.game.letwin.not_joined")
            }
            return@execute 0
        }
        game = amongUsPlayer.game
    }

    when (game.phase) {
        GamePhase.LOBBY, GamePhase.STARTING -> {
            sendMessage {
                translatable("command.error.admin.game.letwin.not_started") {
                    args {
                        string("game", game.code)
                    }
                }
            }
            return@execute 0
        }

        GamePhase.FINISHED -> {
            sendMessage {
                translatable("command.error.admin.game.letwin.already_finished") {
                    args {
                        string("game", game.code)
                    }
                }
            }
            return@execute 0
        }

        else -> {}
    }

    game.letWin(team)

    sendMessage {
        translatable("command.success.admin.game.letwin") {
            args {
                string("team", team.name)
            }
        }
    }

    SINGLE_SUCCESS
}
