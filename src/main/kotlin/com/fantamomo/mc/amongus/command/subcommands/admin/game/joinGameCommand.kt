package com.fantamomo.mc.amongus.command.subcommands.admin.game

import com.fantamomo.mc.adventure.text.args
import com.fantamomo.mc.adventure.text.translatable
import com.fantamomo.mc.amongus.command.PaperCommand
import com.fantamomo.mc.amongus.command.Permissions
import com.fantamomo.mc.amongus.command.Permissions.required
import com.fantamomo.mc.amongus.command.arguments.GameArgumentType
import com.fantamomo.mc.amongus.command.sendMessage
import com.fantamomo.mc.amongus.languages.numeric
import com.fantamomo.mc.amongus.languages.string
import com.fantamomo.mc.amongus.player.PlayerManager
import com.fantamomo.mc.brigadier.*
import io.papermc.paper.command.brigadier.argument.ArgumentTypes
import org.bukkit.entity.Player

internal fun PaperCommand.joinGameCommand() = literal("join") {
    Permissions.ADMIN_GAME_JOIN.required()
    argument("game", GameArgumentType.INSTANCE) {
        val gameRef = argRef()
        argument("targets", ArgumentTypes.players()) {
            val targetRef = argRef()

            execute {
                val game = gameRef.get()
                val target = targetRef.get().resolve(source)

                if (target.isEmpty()) {
                    sendMessage {
                        translatable("command.error.admin.game.join.many.no_targets")
                    }
                    return@execute NO_SUCCESS
                }

                var success = 0

                for (player in target) {
                    if (game.addPlayer(player)) {
                        success++
                    }
                }

                if (success == 0) {
                    sendMessage {
                        translatable("command.error.admin.game.join.many.failed") {
                            args {
                                string("game", game.code)
                            }
                        }
                    }
                    return@execute NO_SUCCESS
                }
                if (success == target.size) {
                    sendMessage {
                        translatable("command.success.admin.game.join.many.all")
                    }
                    return@execute SINGLE_SUCCESS
                }
                sendMessage {
                    translatable("command.success.admin.game.join.many") {
                        args {
                            numeric("players", success)
                        }
                    }
                }

                SINGLE_SUCCESS
            }
        }
        execute {
            val sender = source.sender
            val executor = source.executor as? Player
            if (executor == null) {
                sendMessage {
                    translatable("command.error.admin.game.join.not_a_player")
                }
                return@execute 0
            }
            val game = gameRef.get()

            if (game.players.size >= game.maxPlayers) {
                sendMessage {
                    translatable("command.error.admin.game.join.full")
                }
                return@execute 0
            }
            if (PlayerManager.exists(executor.uniqueId)) {
                sendMessage {
                    if (sender == executor) {
                        translatable("command.error.admin.game.join.already_joined")
                    } else {
                        translatable("command.error.admin.game.join.already_joined_other") {
                            args {
                                string("player", executor.name)
                            }
                        }
                    }
                }
                return@execute 0
            }
            val success = game.addPlayer(executor, true)
            if (!success) {
                sendMessage {
                    translatable("command.error.admin.game.join.unknown")
                }
                return@execute 0
            }
            sendMessage {
                if (sender == executor) {
                    translatable("command.success.admin.game.join")
                } else {
                    translatable("command.success.admin.game.join_other") {
                        args {
                            string("player", executor.name)
                        }
                    }
                }
            }

            SINGLE_SUCCESS
        }
    }
}
