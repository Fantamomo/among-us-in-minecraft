package com.fantamomo.mc.amongus.command.subcommands.player

import com.fantamomo.mc.adventure.text.translatable
import com.fantamomo.mc.amongus.advancement.AdvancementsInventory
import com.fantamomo.mc.amongus.command.PaperCommand
import com.fantamomo.mc.amongus.command.Permissions
import com.fantamomo.mc.amongus.command.Permissions.required
import com.fantamomo.mc.amongus.command.sendMessage
import com.fantamomo.mc.brigadier.NO_SUCCESS
import com.fantamomo.mc.brigadier.SINGLE_SUCCESS
import com.fantamomo.mc.brigadier.execute
import com.fantamomo.mc.brigadier.literal
import org.bukkit.entity.Player

internal fun PaperCommand.advancementsCommand() {
    literal("advancements") {
        Permissions.PLAYER_ADVANCEMENTS.required()
        execute {
            val player = source.sender as? Player
            if (player == null) {
                sendMessage {
                    translatable("command.error.advancements.not_player")
                }
                return@execute NO_SUCCESS
            }
            val inv = AdvancementsInventory(player)
            player.openInventory(inv.inventory)
            SINGLE_SUCCESS
        }
    }
}