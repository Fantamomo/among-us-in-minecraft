package com.fantamomo.mc.amongus.command.subcommands.admin

import com.fantamomo.mc.amongus.command.PaperCommand
import com.fantamomo.mc.amongus.command.subcommands.admin.game.*
import com.fantamomo.mc.amongus.data.AmongUsConfig
import com.fantamomo.mc.brigadier.literal


internal fun PaperCommand.gameCommand() = literal("game") {
    createGameCommand()
    joinGameCommand()
    listGameCommand()
    startGameCommand()
    taskGameCommand()
    letWinGameCommand()
    killPlayerGameCommand()
    roleGameCommand()
    playerInfoGameCommand()
    switchHostGameCommand()
    if (AmongUsConfig.Bots.enabled) botGameCommand()
}