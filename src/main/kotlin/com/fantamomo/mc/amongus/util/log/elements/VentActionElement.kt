package com.fantamomo.mc.amongus.util.log.elements

import com.fantamomo.mc.amongus.util.log.ActionLogLocationObject
import com.fantamomo.mc.amongus.util.log.IdActionElement
import com.fantamomo.mc.amongus.util.log.put
import com.fantamomo.mc.amongus.util.log.putLocationObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.*

object VentActionElement {
    class Enter(val player: UUID, val ventGroup: Int, val location: ActionLogLocationObject) : IdActionElement("enter_vent") {
        override fun toJson() = buildJsonObject {
            put("player", player)
            put("ventGroup", ventGroup)
            putLocationObject("location", location)
        }
    }

    class Exit(val player: UUID, val ventGroup: Int, val location: ActionLogLocationObject) : IdActionElement("exit_vent") {
        override fun toJson() = buildJsonObject {
            put("player", player)
            put("ventGroup", ventGroup)
            putLocationObject("location", location)
        }
    }

    class Switch(val player: UUID, val ventGroup: Int, val from: ActionLogLocationObject, val to: ActionLogLocationObject) : IdActionElement("switch_vent") {
        override fun toJson() = buildJsonObject {
            put("player", player)
            put("ventGroup", ventGroup)
            putLocationObject("from", from)
            putLocationObject("to", to)
        }
    }

    class StartCreating(val player: UUID, val ventGroup: Int, val location: ActionLogLocationObject) : IdActionElement("start_creating_vent") {
        override fun toJson() = buildJsonObject {
            put("player", player.toString())
            put("ventGroup", ventGroup)
            putLocationObject("location", location)
        }
    }

    class FailedCreating(val player: UUID, val ventGroup: Int, val location: ActionLogLocationObject) : IdActionElement("failed_creating_vent") {
        override fun toJson() = buildJsonObject {
            put("player", player)
            put("ventGroup", ventGroup)
            putLocationObject("location", location)
        }
    }

    class FinishCreating(val player: UUID, val ventGroup: Int, val location: ActionLogLocationObject) : IdActionElement("finish_creating_vent") {
        override fun toJson() = buildJsonObject {
            put("player", player)
            put("ventGroup", ventGroup)
            putLocationObject("location", location)
        }
    }
}