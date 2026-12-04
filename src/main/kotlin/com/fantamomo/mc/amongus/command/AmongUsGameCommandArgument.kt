package com.fantamomo.mc.amongus.command

import com.fantamomo.mc.amongus.command.subcommands.game.*
import com.fantamomo.mc.amongus.data.AmongUsConfig
import com.fantamomo.mc.brigadier.literal


fun PaperCommand.gameCommand() = literal("game") {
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