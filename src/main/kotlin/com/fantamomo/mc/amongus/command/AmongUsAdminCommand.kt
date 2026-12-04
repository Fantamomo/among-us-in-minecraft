@file:Suppress("UnstableApiUsage")

package com.fantamomo.mc.amongus.command

import com.fantamomo.mc.amongus.command.Permissions.required
import com.fantamomo.mc.amongus.command.subcommands.areaCommand
import com.fantamomo.mc.amongus.command.subcommands.settingsCommand

val AmongUsAdminCommand = paperCommand("amongusadmin") {
    Permissions.ADMIN.required()
    areaCommand()
    settingsCommand()
    gameCommand()
}