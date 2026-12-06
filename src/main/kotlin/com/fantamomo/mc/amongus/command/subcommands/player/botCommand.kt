package com.fantamomo.mc.amongus.command.subcommands.player

import com.fantamomo.mc.adventure.text.args
import com.fantamomo.mc.adventure.text.translatable
import com.fantamomo.mc.amongus.command.PaperCommand
import com.fantamomo.mc.amongus.command.Permissions
import com.fantamomo.mc.amongus.command.arguments.BotNameArgumentType
import com.fantamomo.mc.amongus.command.sendMessage
import com.fantamomo.mc.amongus.data.AmongUsConfig
import com.fantamomo.mc.amongus.game.GamePhase
import com.fantamomo.mc.amongus.languages.string
import com.fantamomo.mc.amongus.player.PlayerManager
import com.fantamomo.mc.amongus.player.isBot
import com.fantamomo.mc.brigadier.*
import org.bukkit.entity.Player

internal fun PaperCommand.botCommand() = literal("bot") {
    requires { sender is Player && (!AmongUsConfig.Bots.onlyAdmins || sender.hasPermission(Permissions.ADMIN_GAME_BOT)) }
    literal("add") {
        argument("name", BotNameArgumentType.NON_PLAYING_BOT) {
            val botNameRef = argRef()
            execute {
                val auPlayer = PlayerManager.getPlayer(source.sender as Player)

                if (auPlayer == null) {
                    sendMessage {
                        translatable("command.error.admin.game.bot.not_joined")
                    }
                    return@execute NO_SUCCESS
                }

                if (!auPlayer.isHost()) {
                    sendMessage {
                        translatable("command.error.admin.game.bot.not_host")
                    }
                    return@execute NO_SUCCESS
                }

                val game = auPlayer.game

                if (game.phase != GamePhase.LOBBY && game.phase != GamePhase.STARTING) {
                    sendMessage {
                        translatable("command.error.admin.game.bot.started")
                    }
                    return@execute NO_SUCCESS
                }

                if (AmongUsConfig.Bots.maxBotsPerGame in 1..game.players.count { it.isBot }) {
                    sendMessage {
                        translatable("command.error.admin.game.bot.limit_reached")
                    }
                    return@execute NO_SUCCESS
                }

                val botName = botNameRef.get()

                game.addBot(botName)

                sendMessage {
                    translatable("command.success.admin.game.bot.add") {
                        args {
                            string("bot", botName.name)
                        }
                    }
                }

                SINGLE_SUCCESS
            }
        }
    }
    literal("remove") {
        argument("name", BotNameArgumentType.PLAYING_BOT) {
            val botNameRef = argRef()
            execute {
                val auPlayer = PlayerManager.getPlayer(source.sender as Player)

                if (auPlayer == null) {
                    sendMessage {
                        translatable("command.error.admin.game.bot.not_joined")
                    }
                    return@execute NO_SUCCESS
                }

                if (!auPlayer.isHost()) {
                    sendMessage {
                        translatable("command.error.admin.game.bot.not_host")
                    }
                    return@execute NO_SUCCESS
                }

                val game = auPlayer.game

                if (game.phase != GamePhase.LOBBY && game.phase != GamePhase.STARTING) {
                    sendMessage {
                        translatable("command.error.admin.game.bot.started")
                    }
                    return@execute NO_SUCCESS
                }

                val botName = botNameRef.get()

                game.removeBot(botName)

                sendMessage {
                    translatable("command.success.admin.game.bot.remove") {
                        args {
                            string("bot", botName.name)
                        }
                    }
                }

                SINGLE_SUCCESS
            }
        }
    }
}
