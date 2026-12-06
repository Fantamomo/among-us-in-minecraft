package com.fantamomo.mc.amongus.command.subcommands.player

import com.fantamomo.mc.adventure.text.translatable
import com.fantamomo.mc.amongus.command.PaperCommand
import com.fantamomo.mc.amongus.command.Permissions
import com.fantamomo.mc.amongus.command.sendMessage
import com.fantamomo.mc.amongus.data.AmongUsConfig
import com.fantamomo.mc.amongus.player.PlayerManager
import com.fantamomo.mc.amongus.settings.SettingsInventory
import com.fantamomo.mc.brigadier.*
import org.bukkit.entity.Player

internal fun PaperCommand.settingsCommand() = literal("settings") {
    requires {
        sender is Player &&
                (sender.hasPermission(Permissions.ADMIN_GAME_CREATE) ||
                        (AmongUsConfig.GameCreation.everyoneCanCreate && sender.hasPermission(Permissions.PLAYER_SETTINGS)))
    }

    execute {
        val sender = source.sender as Player

        val auPlayer = PlayerManager.getPlayer(sender)

        if (auPlayer == null) {
            sendMessage {
                translatable("command.error.admin.settings.not_joined")
            }
            return@execute NO_SUCCESS
        }

        if (!auPlayer.isHost()) {
            sendMessage {
                translatable("command.error.settings.not_host")
            }
            return@execute NO_SUCCESS
        }

        val settingsInventory = SettingsInventory(auPlayer)
        sender.openInventory(settingsInventory.inventory)

        SINGLE_SUCCESS
    }
}
