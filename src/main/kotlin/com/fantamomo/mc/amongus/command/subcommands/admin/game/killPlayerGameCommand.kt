package com.fantamomo.mc.amongus.command.subcommands.admin.game

import com.fantamomo.mc.adventure.text.args
import com.fantamomo.mc.adventure.text.translatable
import com.fantamomo.mc.amongus.command.PaperCommand
import com.fantamomo.mc.amongus.command.Permissions
import com.fantamomo.mc.amongus.command.Permissions.required
import com.fantamomo.mc.amongus.command.arguments.AmongUsPlayerArgumentType
import com.fantamomo.mc.amongus.command.arguments.AmongUsPlayerSelectorArgumentResolver
import com.fantamomo.mc.amongus.command.sendMessage
import com.fantamomo.mc.amongus.game.GamePhase
import com.fantamomo.mc.amongus.languages.numeric
import com.fantamomo.mc.amongus.languages.string
import com.fantamomo.mc.amongus.player.info.DeadReason
import com.fantamomo.mc.amongus.player.isAlive
import com.fantamomo.mc.brigadier.*
import com.mojang.brigadier.arguments.BoolArgumentType
import io.papermc.paper.command.brigadier.CommandSourceStack

internal fun PaperCommand.killPlayerGameCommand() = literal("kill") {
    Permissions.ADMIN_GAME_KILL.required()
    argument("target", AmongUsPlayerArgumentType.SINGLE) {
        argument("corpse", BoolArgumentType.bool()) {
            killPlayerGamCommandExecute()
        }
        killPlayerGamCommandExecute()
    }
}

private fun KtCommandBuilder<CommandSourceStack, *>.killPlayerGamCommandExecute() = execute {
    val targetResolver = arg<AmongUsPlayerSelectorArgumentResolver>("target")
    val amongUsPlayer = targetResolver.resolve(source).first()

    val corpse = optionalArg<Boolean>("corpse") == true

    val game = amongUsPlayer.game

    when (game.phase) {
        GamePhase.LOBBY, GamePhase.STARTING -> {
            sendMessage {
                translatable("command.error.admin.game.kill.not_started") {
                    args {
                        string("game", game.code)
                    }
                }
            }
            return@execute 0
        }

        GamePhase.FINISHED -> {
            sendMessage {
                translatable("command.error.admin.game.kill.already_finished") {
                    args {
                        string("game", game.code)
                    }
                }
            }
            return@execute 0
        }

        else -> {}
    }

    if (!amongUsPlayer.isAlive()) {
        sendMessage {
            translatable("command.error.admin.game.kill.not_alive") {
                args {
                    string("player", amongUsPlayer.name)
                }
            }
        }
        return@execute 0
    }

    val loc = amongUsPlayer.location
    sendMessage {
        if (corpse) {
            translatable("command.success.admin.game.kill.corpse") {
                args {
                    string("player", amongUsPlayer.name)
                    numeric("x", loc.blockX)
                    numeric("y", loc.blockY)
                    numeric("z", loc.blockZ)
                }
            }
        } else {
            translatable("command.success.admin.game.kill") {
                args {
                    string("player", amongUsPlayer.name)
                }
            }
        }
    }

    game.killManager.kill(amongUsPlayer, DeadReason.Command, corpse)

    SINGLE_SUCCESS
}
