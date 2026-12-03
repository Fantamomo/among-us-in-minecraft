package com.fantamomo.mc.amongus.player.bot.nav

import com.fantamomo.mc.amongus.util.internal.NMS
import net.minecraft.core.BlockPos

@NMS
class NavNode(
    val pos: BlockPos,
    val type: NavNodeType,
) {
    val neighbors: MutableList<NavNodeConnection> = mutableListOf()
}