package com.fantamomo.mc.amongus.command.subcommands.player

import com.fantamomo.mc.adventure.text.args
import com.fantamomo.mc.adventure.text.translatable
import com.fantamomo.mc.amongus.command.PaperCommand
import com.fantamomo.mc.amongus.command.Permissions
import com.fantamomo.mc.amongus.command.sendMessage
import com.fantamomo.mc.amongus.data.AmongUsConfig
import com.fantamomo.mc.amongus.game.Game
import com.fantamomo.mc.amongus.game.GamePhase
import com.fantamomo.mc.amongus.languages.string
import com.fantamomo.mc.amongus.player.PlayerManager
import com.fantamomo.mc.amongus.settings.SettingsKey
import com.fantamomo.mc.brigadier.*
import org.bukkit.entity.Player

internal fun PaperCommand.startCommand() = literal("start") {
    requires {
        sender is Player &&
                (sender.hasPermission(Permissions.ADMIN_GAME_START) ||
                        (AmongUsConfig.GameCreation.everyoneCanCreate && sender.hasPermission(Permissions.PLAYER_START)))
    }
    execute {
        val sender = source.sender as Player

        val auPlayer = PlayerManager.getPlayer(sender)
        if (auPlayer == null) {
            sendMessage {
                translatable("command.error.start.not_joined")
            }
            return@execute NO_SUCCESS
        }

        if (!auPlayer.isHost()) {
            sendMessage {
                translatable("command.error.start.not_host")
            }
            return@execute NO_SUCCESS
        }

        val game = auPlayer.game
        if (game.phase != GamePhase.LOBBY) {
            sendMessage {
                translatable("command.error.start.already_started") {
                    args {
                        string("game", game.code)
                    }
                }
            }
            return@execute NO_SUCCESS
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

        auPlayer.game.startStartCooldown()

        SINGLE_SUCCESS
    }
}
