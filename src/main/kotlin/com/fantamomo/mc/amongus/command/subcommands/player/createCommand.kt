package com.fantamomo.mc.amongus.command.subcommands.player

import com.fantamomo.mc.adventure.text.args
import com.fantamomo.mc.adventure.text.translatable
import com.fantamomo.mc.amongus.AmongUs
import com.fantamomo.mc.amongus.AmongUsConstants
import com.fantamomo.mc.amongus.area.GameArea
import com.fantamomo.mc.amongus.command.PaperCommand
import com.fantamomo.mc.amongus.command.Permissions
import com.fantamomo.mc.amongus.command.arguments.GameAreaArgumentType
import com.fantamomo.mc.amongus.command.sendMessage
import com.fantamomo.mc.amongus.data.AmongUsConfig
import com.fantamomo.mc.amongus.game.Game
import com.fantamomo.mc.amongus.game.GameManager
import com.fantamomo.mc.amongus.integration.voicechat.AmongUsVoiceChatPlugin
import com.fantamomo.mc.amongus.languages.numeric
import com.fantamomo.mc.amongus.languages.string
import com.fantamomo.mc.amongus.player.PlayerManager
import com.fantamomo.mc.brigadier.*
import org.bukkit.entity.Player

internal fun PaperCommand.createCommand() = literal("create") {
    requires {
        sender is Player &&
                (sender.hasPermission(Permissions.ADMIN_GAME_CREATE) ||
                        (sender.hasPermission(Permissions.PLAYER_CREATE) && AmongUsConfig.GameCreation.everyoneCanCreate))
    }

    argument("area", GameAreaArgumentType) {
        execute {
            val player = source.sender as Player
            if (PlayerManager.getPlayer(player) != null) {
                sendMessage {
                    translatable("command.error.game.create.in_game")
                }
                return@execute 0
            }

            if (GameManager.getGames().size >= AmongUsConfig.GameCreation.maxGames &&
                (!AmongUsConfig.GameCreation.ignoreAdmins ||
                        !player.hasPermission(Permissions.ADMIN_GAME_CREATE))
            ) {
                sendMessage {
                    translatable("command.error.game.create.max_reached") {
                        args {
                            numeric("max", AmongUsConfig.GameCreation.maxGames)
                        }
                    }
                }
                return@execute 0
            }

            if (AmongUsConstants.VOICE_CHAT_AVAILABLE &&
                AmongUsVoiceChatPlugin.isInitialized() &&
                AmongUsConfig.VoiceChat.requireMod &&
                AmongUsVoiceChatPlugin.getVoiceChatApi().getConnectionOf(player.uniqueId)?.isConnected != true
            ) {
                sendMessage {
                    translatable("command.error.voice_chat.not_connected")
                }
                return@execute 0
            }

            val area = arg<GameArea>("area")

            val missedLocations = area.getMissedLocations()
            if (missedLocations.isNotEmpty()) {
                sendMessage {
                    translatable("command.error.admin.game.create.failed")
                }
                return@execute 0
            }

            val worldFolder = area.worldFolder
            val worldContainer = AmongUs.server.worldContainer.toPath().toAbsolutePath()
            val path = worldContainer.resolve(worldFolder).toAbsolutePath()
            if (worldFolder.isEmpty() || path == worldContainer) {
                sendMessage {
                    translatable("command.error.game.create.missing_world_location")
                }
                return@execute NO_SUCCESS
            }

            val maxPlayers = Game.DEFAULT_MAX_PLAYERS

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
                    if (game.addPlayer(player)) {
                        val auPlayer = PlayerManager.getPlayer(player)!!
                        game.host = auPlayer
                    }
                } else {
                    sendMessage {
                        translatable("command.error.admin.game.create.failed")
                    }
                }
            }

            return@execute SINGLE_SUCCESS
        }
    }
}
