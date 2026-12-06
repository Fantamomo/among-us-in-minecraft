package com.fantamomo.mc.amongus.command.subcommands.admin

import com.fantamomo.mc.adventure.text.*
import com.fantamomo.mc.amongus.command.PaperCommand
import com.fantamomo.mc.amongus.command.Permissions
import com.fantamomo.mc.amongus.command.sendMessage
import com.fantamomo.mc.amongus.data.AmongUsDebug
import com.fantamomo.mc.amongus.languages.component
import com.fantamomo.mc.amongus.languages.string
import com.fantamomo.mc.amongus.player.PlayerManager
import com.fantamomo.mc.amongus.settings.SettingsInventory
import com.fantamomo.mc.amongus.settings.SettingsKey
import com.fantamomo.mc.amongus.settings.SettingsType
import com.fantamomo.mc.amongus.util.sendComponent
import com.fantamomo.mc.brigadier.*
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player

internal fun PaperCommand.settingsCommand() = literal("settings") {
    requires { sender is Player && sender.hasPermission(Permissions.SETTINGS) }

    execute {
        val sender = source.sender as Player

        val auPlayer = PlayerManager.getPlayer(sender)

        if (auPlayer == null) {
            sendMessage {
                translatable("command.error.admin.settings.not_joined")
            }
            return@execute NO_SUCCESS
        }

        val settingsInventory = SettingsInventory(auPlayer)
        sender.openInventory(settingsInventory.inventory)

        SINGLE_SUCCESS
    }

    val keys = SettingsKey.keys()

    for (key in keys) {
        literal(key.key) {
            literalExecute("get") {
                val player = source.sender as Player
                val amongUsPlayer = PlayerManager.getPlayer(player)
                if (amongUsPlayer == null) {
                    sendMessage {
                        translatable("command.error.admin.settings.not_joined")
                    }
                    return@literalExecute 0
                }
                val value = amongUsPlayer.game.settings[key]

                @Suppress("UNCHECKED_CAST")
                val type = key.type as SettingsType<Any>
                source.sender.sendComponent {
                    translatable("command.success.admin.settings.get") {
                        args {
                            component("key") {
                                content(key.key)
                                hoverEvent(KHoverEventType.ShowText) {
                                    append(key.settingsDisplayName)
                                    if (key.settingsDescription != null) {
                                        newLine()
                                        append(key.settingsDescription)
                                    }
                                }
                            }
                            val defaultDebugValue =
                                key.defaultValueOnDebug?.takeIf { AmongUsDebug.DebugValues.SET_SETTING_VALUES_FOR_DEBUG.isEnabled() }
                            if (defaultDebugValue != null) {
                                component("original") {
                                    translatable("command.success.admin.settings.get.original") {
                                        args {
                                            string("original_value", type.stringRepresentation(defaultDebugValue))
                                        }
                                        hoverEvent(
                                            KHoverEventType.ShowText,
                                            Component.translatable("command.success.admin.settings.get.original.tooltip")
                                        )
                                    }
                                }
                            } else {
                                component("original", Component.empty())
                            }
                            string("default_value", type.stringRepresentation(key.effectiveDefaultValue))
                            string("value", type.stringRepresentation(value))
                        }
                    }
                }
                SINGLE_SUCCESS
            }
            literal("set") {
                argument("value", key.type.argumentType) {
                    execute {
                        val player = source.sender as Player
                        val amongUsPlayer = PlayerManager.getPlayer(player)
                        if (amongUsPlayer == null) {
                            sendMessage {
                                translatable("command.error.admin.settings.not_joined")
                            }
                            return@execute 0
                        }

                        val value = arg<Any>("value")

                        @Suppress("UNCHECKED_CAST")
                        amongUsPlayer.game.settings[key as SettingsKey<Any, *>] = value

                        player.sendComponent {
                            translatable("command.success.admin.settings.set") {
                                args {
                                    component("key") {
                                        content(key.key)
                                        hoverEvent(KHoverEventType.ShowText) {
                                            append(key.settingsDisplayName)
                                            if (key.settingsDescription != null) {
                                                newLine()
                                                append(key.settingsDescription)
                                            }
                                        }
                                    }
                                    string("value", key.type.stringRepresentation(value))
                                }
                            }
                        }

                        SINGLE_SUCCESS
                    }
                }
            }
            literalExecute("reset") {
                val player = source.sender as Player
                val amongUsPlayer = PlayerManager.getPlayer(player)
                if (amongUsPlayer == null) {
                    sendMessage {
                        translatable("command.error.admin.settings.not_joined")
                    }
                    return@literalExecute 0
                }
                amongUsPlayer.game.settings.remove(key)
                player.sendComponent {
                    translatable("command.success.admin.settings.reset") {
                        args {
                            component("key") {
                                content(key.key)
                                hoverEvent(KHoverEventType.ShowText) {
                                    append(key.settingsDisplayName)
                                    if (key.settingsDescription != null) {
                                        newLine()
                                        append(key.settingsDescription)
                                    }
                                }
                            }
                            @Suppress("UNCHECKED_CAST")
                            key as SettingsKey<Any, *>
                            string("value", key.type.stringRepresentation(key.defaultValue))
                        }
                    }
                }
                SINGLE_SUCCESS
            }
        }
    }
}