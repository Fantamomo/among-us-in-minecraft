package com.fantamomo.mc.amongus.util

import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.TooltipDisplay
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack

fun ItemStack.hideTooltip(): ItemStack = apply {
    setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true))
}

inline fun Inventory.removeItemIf(predicate: (ItemStack) -> Boolean) {
    contents.forEachIndexed { index, stack ->
        if (stack != null && predicate(stack)) {
            setItem(index, null)
        }
    }
}