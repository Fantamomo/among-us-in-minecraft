package com.fantamomo.mc.amongus.command.subcommands.admin.game

import com.fantamomo.mc.adventure.text.args
import com.fantamomo.mc.adventure.text.translatable
import com.fantamomo.mc.amongus.command.PaperCommand
import com.fantamomo.mc.amongus.command.Permissions
import com.fantamomo.mc.amongus.command.Permissions.required
import com.fantamomo.mc.amongus.command.arguments.AmongUsPlayerArgumentType
import com.fantamomo.mc.amongus.command.arguments.GameArgumentType
import com.fantamomo.mc.amongus.command.sendMessage
import com.fantamomo.mc.amongus.languages.string
import com.fantamomo.mc.amongus.player.isBot
import com.fantamomo.mc.brigadier.*

internal fun PaperCommand.switchHostGameCommand() = literal("switch_host") {
    Permissions.ADMIN_GAME_SWITCH_HOST.required()
    argument("game", GameArgumentType(false)) {
        val gameRef = argRef()
        argument("target", AmongUsPlayerArgumentType.SINGLE_NO_BOTS) {
            val targetResolverRef = argRef()
            execute {
                val game = gameRef.get()
                val target = targetResolverRef.get().resolve(source).first()

                if (target.isBot) throw IllegalStateException("Resolver failed")

                if (target.game !== game) {
                    sendMessage {
                        translatable("command.error.admin.game.switch_host.not_in_same_game")
                    }
                    return@execute NO_SUCCESS
                }

                if (target.isHost()) {
                    sendMessage {
                        translatable("command.error.admin.game.switch_host.already_host")
                    }
                }

                game.host = target

                sendMessage {
                    translatable("command.success.admin.game.switch_host") {
                        args {
                            string("player", target.name)
                        }
                    }
                }

                SINGLE_SUCCESS
            }
        }
    }
}
