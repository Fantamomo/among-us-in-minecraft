package com.fantamomo.mc.amongus.command.subcommands.admin.game

import com.fantamomo.mc.adventure.text.*
import com.fantamomo.mc.amongus.command.PaperCommand
import com.fantamomo.mc.amongus.command.Permissions
import com.fantamomo.mc.amongus.command.Permissions.required
import com.fantamomo.mc.amongus.command.arguments.AmongUsPlayerArgumentType
import com.fantamomo.mc.amongus.command.arguments.AmongUsPlayerSelectorArgumentResolver
import com.fantamomo.mc.amongus.command.sendMessage
import com.fantamomo.mc.amongus.languages.component
import com.fantamomo.mc.amongus.languages.numeric
import com.fantamomo.mc.amongus.languages.string
import com.fantamomo.mc.amongus.player.*
import com.fantamomo.mc.brigadier.*
import com.mojang.brigadier.arguments.BoolArgumentType
import io.papermc.paper.command.brigadier.CommandSourceStack
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.entity.Player
import java.util.*

internal fun PaperCommand.playerInfoGameCommand() = literal("info") {
    Permissions.ADMIN_GAME_INFO.required()
    argument("target", AmongUsPlayerArgumentType.SINGLE) {
        argument("reveal", BoolArgumentType.bool()) {
            playerInfoGameCommandExecute()
        }
        playerInfoGameCommandExecute()
    }
}

private fun KtCommandBuilder<CommandSourceStack, *>.playerInfoGameCommandExecute() = execute {
    val targetResolver = arg<AmongUsPlayerSelectorArgumentResolver>("target")
    val target: AmongUsPlayer = targetResolver.resolve(source).first()
    val reveal = optionalArg<Boolean>("reveal") ?: false

    val senderPlayer = (source.executor as? Player)?.let { PlayerManager.getPlayer(it) }
    val hideSensitive = senderPlayer != null && senderPlayer.game === target.game && !reveal

    fun Component.maskText(): Component = if (!hideSensitive) this else textComponent {
        content("[HIDDEN]")
        color(NamedTextColor.DARK_RED)
        hoverEvent(KHoverEventType.ShowText, this@maskText)
    }

    fun KTextComponent.maskBool(block: KTextComponent.() -> Unit) {
        if (!hideSensitive) block() else {
            content("[?]")
            color(NamedTextColor.RED)
            hoverEvent(KHoverEventType.ShowText, block)
        }
    }

    val role = target.internal.assignedRole
    val modification = target.modification
    val tasks = target.tasks.toList()
    val completedTasks = tasks.count { it.completed }
    val pendingTasks = tasks.size - completedTasks
    val location = target.location
    val mannequin = target.mannequinController.getEntity()
    val isMorphed = target.game.morphManager.isMorphed(target)

    sendMessage {
        translatable("command.success.admin.game.info.header") {
            args {
                string("player", target.name)
                string("uuid", target.uuid.toString())
            }
        }
    }
    if (hideSensitive) {
        sendMessage { translatable("command.success.admin.game.info.sensitive_hint") }
    }

    sendMessage { translatable("command.success.admin.game.info.section.identity") }
    sendMessage {
        translatable("command.success.admin.game.info.locale") {
            args {
                string("locale", target.locale.toLanguageTag())
                string("language", target.locale.getDisplayLanguage(Locale.US))
            }
        }
    }

    sendMessage {
        translatable("command.success.admin.game.info.color") {
            args {
                component("color") {
                    append(target.color.capitalizeColoredName)
                    hoverEvent(
                        KHoverEventType.ShowText,
                        Component.text(target.color.name.lowercase().replaceFirstChar(Char::uppercase))
                    )
                }
                component(
                    "visible_color",
                    target.visibleColor.capitalizeColoredName.maskText()
                        .hoverEvent(
                            HoverEvent.showText(
                                Component.text(
                                    target.visibleColor.name
                                        .lowercase()
                                        .replaceFirstChar(Char::uppercase)
                                )
                            )
                        )
                )
                component("morphed") {
                    maskBool {
                        translatable(
                            if (isMorphed) "command.success.admin.game.info.yes"
                            else "command.success.admin.game.info.no"
                        )
                    }
                }
            }
        }
    }
    target.armorTrim?.let { trim ->
        sendMessage {
            translatable("command.success.admin.game.info.armor_trim") {
                args {
                    component("material", trim.material.description())
                    component("pattern", trim.pattern.description())
                }
            }
        }
    } ?: sendMessage { translatable("command.success.admin.game.info.armor_trim.none") }

    sendMessage { translatable("command.success.admin.game.info.section.game") }
    sendMessage {
        translatable("command.success.admin.game.info.game") {
            args {
                string("code", target.game.code)
                string("area", target.game.area.name)
                string("phase", target.game.phase.name.lowercase().replaceFirstChar(Char::uppercase))
                numeric("players", target.game.players.size)
                numeric("max_players", target.game.maxPlayers)
            }
        }
    }

    sendMessage { translatable("command.success.admin.game.info.section.status") }
    sendMessage {
        translatable("command.success.admin.game.info.host") {
            args {
                component("value") {
                    translatable(
                        if (target.isHost()) "command.success.admin.game.info.yes"
                        else "command.success.admin.game.info.no"
                    )
                }
            }
        }
    }
    sendMessage {
        translatable("command.success.admin.game.info.online") {
            args {
                component("value") {
                    translatable(
                        if (target.humanOrNull?.player != null) "command.success.admin.game.info.yes"
                        else "command.success.admin.game.info.no"
                    )
                }
            }
        }
    }
    sendMessage {
        translatable("command.success.admin.game.info.alive") {
            args {
                component("value") {
                    translatable(
                        if (target.isAlive()) "command.success.admin.game.info.alive.yes"
                        else "command.success.admin.game.info.alive.no"
                    )
                }
            }
        }
    }
    if (!target.isAlive()) {
        val reasonComponent = (target.deadReason?.name ?: Component.translatable("dead.reason.unknown")).maskText()
        sendMessage {
            translatable("command.success.admin.game.info.dead_reason") {
                args { component("reason", reasonComponent) }
            }
        }
    }
    target.humanOrNull?.disconnectedAt?.let {
        sendMessage {
            translatable("command.success.admin.game.info.disconnected_at") {
                args { string("time", it.toString()) }
            }
        }
    }

    sendMessage {
        translatable("command.success.admin.game.info.ghost_form") {
            args {
                component("value") {
                    maskBool {
                        translatable(
                            if (target.isInGhostForm()) "command.success.admin.game.info.yes"
                            else "command.success.admin.game.info.no"
                        )
                    }
                }
            }
        }
    }
    sendMessage {
        translatable("command.success.admin.game.info.meetings_pressed") {
            args { numeric("count", target.meetingButtonsPressed) }
        }
    }

    sendMessage { translatable("command.success.admin.game.info.section.location") }
    sendMessage {
        translatable("command.success.admin.game.info.location") {
            args {
                numeric("x", location.blockX)
                numeric("y", location.blockY)
                numeric("z", location.blockZ)
                string("world", location.world.name)
            }
        }
    }
    sendMessage {
        translatable("command.success.admin.game.info.location.entity_type") {
            args {
                string(
                    "type", when {
                        target.humanOrNull?.player != null -> "Player"
                        mannequin != null -> "Mannequin"
                        else -> "None"
                    }
                )
            }
        }
    }
    sendMessage {
        translatable("command.success.admin.game.info.vented") {
            args {
                component("value") {
                    translatable(
                        if (target.isVented()) "command.success.admin.game.info.yes"
                        else "command.success.admin.game.info.no"
                    )
                }
            }
        }
    }
    sendMessage {
        translatable("command.success.admin.game.info.near_vent") {
            args {
                component("value") {
                    translatable(
                        if (target.isNearVent()) "command.success.admin.game.info.yes"
                        else "command.success.admin.game.info.no"
                    )
                }
            }
        }
    }
    sendMessage {
        translatable("command.success.admin.game.info.in_cams") {
            args {
                component("value") {
                    translatable(
                        if (target.isInCams()) "command.success.admin.game.info.yes"
                        else "command.success.admin.game.info.no"
                    )
                }
            }
        }
    }

    sendMessage { translatable("command.success.admin.game.info.section.role") }
    if (role != null) {
        sendMessage {
            translatable("command.success.admin.game.info.role") {
                args {
                    component("role", role.name.maskText())
                    component(
                        "team",
                        Component.text(role.definition.team.name, role.definition.team.textColor).maskText()
                    )
                }
            }
        }
        sendMessage {
            translatable("command.success.admin.game.info.role.can_do_tasks") {
                args {
                    component("value") {
                        maskBool {
                            translatable(
                                if (target.canDoTasks()) "command.success.admin.game.info.yes"
                                else "command.success.admin.game.info.no"
                            )
                        }
                    }
                }
            }
        }
        sendMessage {
            translatable("command.success.admin.game.info.role.can_see_lights") {
                args {
                    component("value") {
                        maskBool {
                            translatable(
                                if (target.canSeeWhenLightsSabotage()) "command.success.admin.game.info.yes"
                                else "command.success.admin.game.info.no"
                            )
                        }
                    }
                }
            }
        }
    } else {
        sendMessage { translatable("command.success.admin.game.info.role.none") }
    }

    sendMessage { translatable("command.success.admin.game.info.section.modification") }
    if (modification != null) {
        sendMessage {
            translatable("command.success.admin.game.info.modification") {
                args {
                    component("modification", modification.definition.name.maskText())
                }
            }
        }
    } else {
        sendMessage { translatable("command.success.admin.game.info.modification.none") }
    }

    sendMessage {
        translatable("command.success.admin.game.info.section.abilities") {
            args { numeric("count", target.abilities.size) }
        }
    }
    if (target.abilities.isEmpty()) {
        sendMessage { translatable("command.success.admin.game.info.abilities.none") }
    } else {
        for (ability in target.abilities) {
            sendMessage {
                translatable("command.success.admin.game.info.ability.entry") {
                    args {
                        component(
                            "ability",
                            Component.text(ability.definition.id, NamedTextColor.AQUA).maskText()
                        )
                        numeric("items", ability.items.size)
                    }
                }
            }
        }
    }

    sendMessage {
        translatable("command.success.admin.game.info.section.tasks") {
            args {
                numeric("completed", completedTasks)
                numeric("pending", pendingTasks)
                numeric("total", tasks.size)
            }
        }
    }
    if (tasks.isEmpty()) {
        sendMessage { translatable("command.success.admin.game.info.tasks.none") }
    } else {
        for (registeredTask in tasks) {
            sendMessage {
                translatable(
                    if (registeredTask.completed) "command.success.admin.game.info.task.entry.completed"
                    else "command.success.admin.game.info.task.entry.pending"
                ) {
                    args { string("task", registeredTask.task.task.id) }
                }
            }
        }
    }

    sendMessage { translatable("command.success.admin.game.info.footer") }

    SINGLE_SUCCESS
}