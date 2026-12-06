package com.fantamomo.mc.amongus.manager.waypoint

import com.fantamomo.mc.amongus.util.internal.NMS
import net.minecraft.core.Vec3i

@NMS
fun interface WaypointPosProvider {
    fun pos(): Vec3i
}