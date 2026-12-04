package com.fantamomo.mc.amongus.command.subcommands.player

import com.fantamomo.mc.adventure.text.translatable
import com.fantamomo.mc.amongus.command.PaperCommand
import com.fantamomo.mc.amongus.command.Permissions
import com.fantamomo.mc.amongus.command.Permissions.required
import com.fantamomo.mc.amongus.command.sendMessage
import com.fantamomo.mc.amongus.game.GamePhase
import com.fantamomo.mc.amongus.player.PlayerManager
import com.fantamomo.mc.brigadier.SINGLE_SUCCESS
import com.fantamomo.mc.brigadier.execute
import com.fantamomo.mc.brigadier.literal
import org.bukkit.entity.Player

internal fun PaperCommand.leaveCommand() = literal("leave") {
    Permissions.PLAYER_LEAVE.required()
    execute {
        val executor = source.executor as? Player
        if (executor == null) {
            sendMessage {
                translatable("command.error.leave.not_player")
            }
            return@execute 0
        }
        val amongUsPlayer = PlayerManager.getPlayer(executor)
        if (amongUsPlayer == null) {
            sendMessage {
                translatable("command.error.leave.not_joined")
            }
            return@execute 0
        }
        val game = amongUsPlayer.game
        if (game.phase != GamePhase.LOBBY) {
            sendMessage {
                translatable("command.error.leave.not_in_lobby")
            }
            return@execute 0
        }

        PlayerManager.leaveGame(amongUsPlayer)

        sendMessage {
            translatable("command.success.leave")
        }

        SINGLE_SUCCESS
    }
}
