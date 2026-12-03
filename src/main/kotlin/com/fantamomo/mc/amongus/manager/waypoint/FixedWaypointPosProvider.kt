package com.fantamomo.mc.amongus.manager.waypoint

import com.fantamomo.mc.amongus.util.internal.NMS
import net.minecraft.core.Vec3i
import org.bukkit.Location

@NMS
data class FixedWaypointPosProvider(val pos: Vec3i) : WaypointPosProvider {
    constructor(location: Location) : this(Vec3i(location.blockX, location.blockY, location.blockZ))
    override fun pos() = pos
}