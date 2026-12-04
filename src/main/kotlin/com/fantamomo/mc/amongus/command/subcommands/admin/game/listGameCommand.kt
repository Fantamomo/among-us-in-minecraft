package com.fantamomo.mc.amongus.command.subcommands.admin.game

import com.fantamomo.mc.adventure.text.args
import com.fantamomo.mc.adventure.text.translatable
import com.fantamomo.mc.amongus.command.PaperCommand
import com.fantamomo.mc.amongus.command.Permissions
import com.fantamomo.mc.amongus.command.Permissions.required
import com.fantamomo.mc.amongus.command.sendMessage
import com.fantamomo.mc.amongus.game.GameManager
import com.fantamomo.mc.amongus.languages.numeric
import com.fantamomo.mc.amongus.languages.string
import com.fantamomo.mc.brigadier.SINGLE_SUCCESS
import com.fantamomo.mc.brigadier.execute
import com.fantamomo.mc.brigadier.literal

internal fun PaperCommand.listGameCommand() = literal("list") {
    Permissions.ADMIN_GAME_LIST.required()
    execute {
        val games = GameManager.getGames()
        if (games.isEmpty()) {
            sendMessage {
                translatable("command.error.admin.game.list.no_games")
            }
            return@execute 0
        }
        sendMessage {
            translatable("command.success.admin.game.list") {
                args {
                    numeric("count", games.size)
                }
            }
        }
        for (game in games) {
            sendMessage {
                translatable("command.success.admin.game.list.game") {
                    args {
                        string("code", game.code)
                        string("area", game.area.name)
                        string("phase", game.phase.name.lowercase().replaceFirstChar(Char::uppercase))
                        numeric("players", game.players.size)
                        numeric("max_players", game.maxPlayers)
                    }
                }
            }
        }
        SINGLE_SUCCESS
    }
}
