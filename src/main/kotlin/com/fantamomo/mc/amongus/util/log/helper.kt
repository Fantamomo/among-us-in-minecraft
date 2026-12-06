package com.fantamomo.mc.amongus.util.log

import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.bukkit.Location
import java.util.*

fun JsonObjectBuilder.put(id: String, uuid: UUID?) {
    put(id, uuid?.toString())
}

data class ActionLogLocationObject(val x: Int, val y: Int, val z: Int) {
    companion object {
        fun Location.toActionLogLocationObject() = ActionLogLocationObject(blockX, blockY, blockZ)
    }
}

fun JsonObjectBuilder.putLocationObject(id: String, location: ActionLogLocationObject) {
    putJsonObject(id) {
        put("x", location.x)
        put("y", location.y)
        put("z", location.z)
    }
}