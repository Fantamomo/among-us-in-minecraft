package com.fantamomo.mc.amongus.command.subcommands.player

import com.fantamomo.mc.adventure.text.args
import com.fantamomo.mc.adventure.text.translatable
import com.fantamomo.mc.amongus.AmongUsConstants
import com.fantamomo.mc.amongus.command.PaperCommand
import com.fantamomo.mc.amongus.command.Permissions
import com.fantamomo.mc.amongus.command.Permissions.required
import com.fantamomo.mc.amongus.command.arguments.GameArgumentType
import com.fantamomo.mc.amongus.command.sendMessage
import com.fantamomo.mc.amongus.data.AmongUsConfig
import com.fantamomo.mc.amongus.integration.voicechat.AmongUsVoiceChatPlugin
import com.fantamomo.mc.amongus.languages.string
import com.fantamomo.mc.amongus.player.PlayerManager
import com.fantamomo.mc.brigadier.*
import org.bukkit.entity.Player

internal fun PaperCommand.joinCommand() = literal("join") {
    Permissions.PLAYER_JOIN.required()
    argument("game", GameArgumentType.INSTANCE) {
        val gameRef = argRef()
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

            if (AmongUsConstants.VOICE_CHAT_AVAILABLE &&
                AmongUsVoiceChatPlugin.isInitialized() &&
                AmongUsConfig.VoiceChat.requireMod &&
                AmongUsVoiceChatPlugin.getVoiceChatApi().getConnectionOf(executor.uniqueId)?.isConnected != true
            ) {
                sendMessage {
                    translatable("command.error.voice_chat.not_connected")
                }
                return@execute 0
            }

            if (executor.uniqueId in game.bannedPlayers) {
                sendMessage {
                    translatable("command.error.admin.game.join.banned")
                }
                return@execute 0
            }
            val success = game.addPlayer(executor)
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
