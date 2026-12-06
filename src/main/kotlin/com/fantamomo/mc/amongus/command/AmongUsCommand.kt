package com.fantamomo.mc.amongus.command

import com.fantamomo.mc.amongus.command.subcommands.player.*
import com.fantamomo.mc.amongus.data.AmongUsConfig

val AmongUsCommand = paperCommand("amongus") {
    statsCommand()
    colorCommand()
    trimCommand()
    joinCommand()
    leaveCommand()
    createCommand()
    settingsCommand()
    startCommand()
    banCommand()
    inviteCommand()
    advancementsCommand()
    if (AmongUsConfig.Bots.enabled) botCommand()
}
