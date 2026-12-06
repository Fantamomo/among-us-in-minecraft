package com.fantamomo.mc.amongus.settings

import com.mojang.brigadier.arguments.ArgumentType
import net.kyori.adventure.text.Component
import org.bukkit.event.inventory.ClickType
import org.bukkit.inventory.ItemStack
import kotlin.reflect.KClass

interface SettingsType<T : Any> {
    val type: KClass<T>

    val argumentType: ArgumentType<T>

    fun stringRepresentation(value: T) = value.toString()

    fun componentRepresentation(value: T) = Component.text(stringRepresentation(value))

    /**
     * Implements do not need to call [com.fantamomo.mc.amongus.manager.ItemManager.mark] on the item stack they return.
     */
    fun itemRepresentation(value: T): ItemStack

    fun onItemClick(current: T, action: ClickType): T
}