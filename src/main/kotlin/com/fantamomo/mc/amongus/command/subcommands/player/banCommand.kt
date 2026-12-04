package com.fantamomo.mc.amongus.command.subcommands.player

import com.fantamomo.mc.adventure.text.*
import com.fantamomo.mc.amongus.command.PaperCommand
import com.fantamomo.mc.amongus.command.Permissions
import com.fantamomo.mc.amongus.command.arguments.AmongUsPlayerArgumentType
import com.fantamomo.mc.amongus.command.sendMessage
import com.fantamomo.mc.amongus.data.AmongUsConfig
import com.fantamomo.mc.amongus.game.GamePhase
import com.fantamomo.mc.amongus.languages.component
import com.fantamomo.mc.amongus.languages.string
import com.fantamomo.mc.amongus.player.PlayerManager
import com.fantamomo.mc.amongus.player.isBot
import com.fantamomo.mc.brigadier.*
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.entity.Player

internal fun PaperCommand.banCommand() = literal("ban") {
    requires {
        sender is Player &&
                (sender.hasPermission(Permissions.ADMIN) ||
                        (AmongUsConfig.GameCreation.everyoneCanCreate && sender.hasPermission(Permissions.PLAYER_BAN)))
    }
    argument("player", AmongUsPlayerArgumentType.SINGLE) {
        val targetRef = argRef()
        execute {
            val sender = source.sender as Player

            val auPlayer = PlayerManager.getPlayer(sender)
            if (auPlayer == null) {
                sendMessage {
                    translatable("command.error.ban.not_joined")
                }
                return@execute NO_SUCCESS
            }

            if (!auPlayer.isHost()) {
                sendMessage {
                    translatable("command.error.ban.not_host")
                }
                return@execute NO_SUCCESS
            }

            val game = auPlayer.game
            if (game.phase != GamePhase.LOBBY) {
                sendMessage {
                    translatable("command.error.ban.not_in_lobby")
                }
                return@execute NO_SUCCESS
            }

            val target = targetRef.get().resolve(source).first()

            if (target === auPlayer) {
                sendMessage {
                    translatable("command.error.ban.self")
                }
                return@execute NO_SUCCESS
            }

            if (game !== target.game) {
                sendMessage {
                    translatable("command.error.ban.not_in_same_game")
                }
                return@execute NO_SUCCESS
            }

            if (target.isBot) {
                sendMessage {
                    translatable("command.error.ban.bot") {
                        args {
                            component("command") {
                                text("/au bot remove ${target.name}", NamedTextColor.GOLD)
                                clickEvent(KClickEventType.RunCommand) {
                                    command("/au bot remove ${target.name}")
                                }
                                hoverEvent(KHoverEventType.ShowText) {
                                    text("Click to execute", NamedTextColor.GRAY)
                                }
                            }
                        }
                    }
                }
                return@execute NO_SUCCESS
            }

            game.bannedPlayers.add(target.uuid)

            PlayerManager.leaveGame(target)

            sendMessage {
                translatable("command.success.ban") {
                    args {
                        string("player", target.name)
                    }
                }
            }

            SINGLE_SUCCESS
        }
    }
}
