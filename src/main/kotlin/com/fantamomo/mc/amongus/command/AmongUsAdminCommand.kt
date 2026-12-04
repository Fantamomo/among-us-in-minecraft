@file:Suppress("UnstableApiUsage")

package com.fantamomo.mc.amongus.command

import com.fantamomo.mc.amongus.command.Permissions.required
import com.fantamomo.mc.amongus.command.subcommands.admin.areaCommand
import com.fantamomo.mc.amongus.command.subcommands.admin.settingsCommand
import com.fantamomo.mc.amongus.command.subcommands.admin.gameCommand

val AmongUsAdminCommand = paperCommand("amongusadmin") {
    Permissions.ADMIN.required()
    areaCommand()
    settingsCommand()
    gameCommand()
}