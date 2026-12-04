package com.fantamomo.mc.amongus.command.subcommands.admin.game

import com.fantamomo.mc.adventure.text.args
import com.fantamomo.mc.adventure.text.translatable
import com.fantamomo.mc.amongus.command.PaperCommand
import com.fantamomo.mc.amongus.command.Permissions
import com.fantamomo.mc.amongus.command.Permissions.required
import com.fantamomo.mc.amongus.command.arguments.AmongUsPlayerArgumentType
import com.fantamomo.mc.amongus.command.arguments.AmongUsPlayerSelectorArgumentResolver
import com.fantamomo.mc.amongus.command.arguments.RoleArgumentType
import com.fantamomo.mc.amongus.command.sendMessage
import com.fantamomo.mc.amongus.game.GamePhase
import com.fantamomo.mc.amongus.languages.component
import com.fantamomo.mc.amongus.languages.string
import com.fantamomo.mc.amongus.player.AmongUsPlayer
import com.fantamomo.mc.amongus.player.PlayerManager
import com.fantamomo.mc.amongus.role.Role
import com.fantamomo.mc.amongus.role.Team
import com.fantamomo.mc.brigadier.*
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.entity.Player

internal fun PaperCommand.roleGameCommand() = literal("role") {
    Permissions.ADMIN_GAME_ROLE.required()
    guard {
        val targetResolver = optionalArg<AmongUsPlayerSelectorArgumentResolver>("target")

        val target = targetResolver?.resolve(source)?.firstOrNull()
            ?: (source.sender as? Player)?.let { PlayerManager.getPlayer(it) }

        if (target == null) {
            sendMessage {
                translatable("command.error.admin.game.role.not_player")
            }
            return@guard abort()
        }

        val game = target.game

        if (game.phase != GamePhase.LOBBY) {
            sendMessage {
                translatable("command.error.admin.game.role.not_in_lobby")
            }
            return@guard abort()
        }

        setArgument("player", target)

        continueCommand()
    }

    roleSubCommand(
        name = "force",
        successKeySelf = "command.success.admin.game.role.force",
        successKeyOther = "command.success.admin.game.role.force.other"
    ) { player, role ->
        player.game.roleManager.forceRole(player, role)
    }

    roleSubCommand(
        name = "block",
        successKeySelf = "command.success.admin.game.role.block",
        successKeyOther = "command.success.admin.game.role.block.other"
    ) { player, role ->
        player.game.roleManager.blockRole(player, role)
    }

    roleSubCommand(
        name = "unblock",
        successKeySelf = "command.success.admin.game.role.unblock",
        successKeyOther = "command.success.admin.game.role.unblock.other"
    ) { player, role ->
        player.game.roleManager.unblockRole(player, role)
    }

    roleSubCommand(
        name = "allow",
        successKeySelf = "command.success.admin.game.role.allow",
        successKeyOther = "command.success.admin.game.role.allow.other"
    ) { player, role ->
        player.game.roleManager.allowRole(player, role)
    }

    literal("team") {
        Team.teams.forEach(::subRoleTeamGameCommand)
        literal("random") {
            argument("target", AmongUsPlayerArgumentType.SINGLE) {
                execute {
                    val amongUsPlayer = arg<AmongUsPlayer>("player")
                    amongUsPlayer.game.roleManager.restrictTeam(amongUsPlayer, null)
                    sendMessage {
                        translatable("command.success.admin.game.role.team.random.other") {
                            args {
                                string("player", amongUsPlayer.name)
                            }
                        }
                    }
                    SINGLE_SUCCESS
                }
            }
            execute {
                val amongUsPlayer = arg<AmongUsPlayer>("player")
                amongUsPlayer.game.roleManager.restrictTeam(amongUsPlayer, null)
                sendMessage {
                    translatable("command.success.admin.game.role.team.random")
                }
                SINGLE_SUCCESS
            }
        }
    }
}

private fun PaperCommand.subRoleTeamGameCommand(team: Team, step: Boolean = true) {
    if (team is Team.NEUTRAL && step) {
        literal("neutral") {
            subRoleTeamGameCommand(team, false)
        }
        return
    }
    literal(team.name) {
        roleTeamGameCommand(team)
    }
}
private fun KtCommandBuilder<CommandSourceStack, *>.roleTeamGameCommand(team: Team) {
    argument("target", AmongUsPlayerArgumentType.SINGLE) {
        execute {
            val amongUsPlayer = arg<AmongUsPlayer>("player")
            amongUsPlayer.game.roleManager.restrictTeam(amongUsPlayer, team)
            sendMessage {
                translatable("command.success.admin.game.role.team.other") {
                    args {
                        string("player", amongUsPlayer.name)
                        string("team", team.name)
                    }
                }
            }
            SINGLE_SUCCESS
        }
    }
    execute {
        val amongUsPlayer = arg<AmongUsPlayer>("player")
        amongUsPlayer.game.roleManager.restrictTeam(amongUsPlayer, team)
        sendMessage {
            translatable("command.success.admin.game.role.team") {
                args {
                    string("team", team.name)
                }
            }
        }
        SINGLE_SUCCESS
    }
}

private fun PaperCommand.roleSubCommand(
    name: String,
    successKeySelf: String,
    successKeyOther: String,
    action: (AmongUsPlayer, Role<*, *>) -> Unit
) = literal(name) {
    argument("role", RoleArgumentType.ALL) {
        fun KtCommandBuilder<CommandSourceStack, *>.executeRole(targeted: Boolean) = execute {
            val amongUsPlayer = arg<AmongUsPlayer>("player")
            val role = arg<Role<*, *>>("role")

            action(amongUsPlayer, role)

            sendMessage {
                translatable(if (targeted) successKeyOther else successKeySelf) {
                    args {
                        if (targeted) {
                            string("player", amongUsPlayer.name)
                        }
                        component("role", role.name)
                    }
                }
            }

            SINGLE_SUCCESS
        }

        argument("target", AmongUsPlayerArgumentType.SINGLE) {
            executeRole(true)
        }

        executeRole(false)
    }
}
