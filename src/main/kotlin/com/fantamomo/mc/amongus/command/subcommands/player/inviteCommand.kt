package com.fantamomo.mc.amongus.command.subcommands.player

import com.fantamomo.mc.adventure.text.KClickEventType
import com.fantamomo.mc.adventure.text.args
import com.fantamomo.mc.adventure.text.clickEvent
import com.fantamomo.mc.adventure.text.translatable
import com.fantamomo.mc.amongus.command.PaperCommand
import com.fantamomo.mc.amongus.command.Permissions
import com.fantamomo.mc.amongus.command.sendMessage
import com.fantamomo.mc.amongus.data.AmongUsConfig
import com.fantamomo.mc.amongus.game.GamePhase
import com.fantamomo.mc.amongus.languages.string
import com.fantamomo.mc.amongus.player.PlayerManager
import com.fantamomo.mc.amongus.util.sendComponent
import com.fantamomo.mc.brigadier.*
import io.papermc.paper.command.brigadier.argument.ArgumentTypes
import org.bukkit.entity.Player

internal fun PaperCommand.inviteCommand() = literal("invite") {
    requires {
        sender is Player &&
                (sender.hasPermission(Permissions.ADMIN) ||
                        (AmongUsConfig.GameCreation.everyoneCanCreate && sender.hasPermission(Permissions.PLAYER_INVITE)))
    }

    argument("player", ArgumentTypes.player()) {
        val targetRef = argRef()
        execute {
            val sender = source.sender as Player

            val auPlayer = PlayerManager.getPlayer(sender)
            if (auPlayer == null) {
                sendMessage {
                    translatable("command.error.invite.not_joined")
                }
                return@execute NO_SUCCESS
            }

            if (!auPlayer.isHost()) {
                sendMessage {
                    translatable("command.error.invite.not_host")
                }
                return@execute NO_SUCCESS
            }

            val game = auPlayer.game
            if (game.phase != GamePhase.LOBBY) {
                sendMessage {
                    translatable("command.error.invite.not_in_lobby")
                }
                return@execute NO_SUCCESS
            }

            val target = targetRef.get().resolve(source).first()

            if (target === sender) {
                sendMessage {
                    translatable("command.error.invite.self")
                }
                return@execute NO_SUCCESS
            }

            if (PlayerManager.getPlayer(target) != null) {
                sendMessage {
                    translatable("command.error.invite.already_in_game") {
                        args {
                            string("player", target.name)
                        }
                    }
                }
                return@execute NO_SUCCESS
            }

            sendMessage {
                translatable("command.success.invite") {
                    args {
                        string("player", target.name)
                    }
                }
            }

            target.sendComponent {
                translatable("command.success.invite.message") {
                    args {
                        string("player", sender.name)
                    }
                }
                clickEvent(KClickEventType.RunCommand) {
                    command("/amongus:amongus join ${game.code}")
                }
            }

            SINGLE_SUCCESS
        }
    }
}
