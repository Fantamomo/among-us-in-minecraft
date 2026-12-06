package com.fantamomo.mc.amongus.util.log.elements

import com.fantamomo.mc.amongus.util.log.IdActionElement
import com.fantamomo.mc.amongus.util.log.putLocation
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.*

object VentActionElement {
    class Enter(val player: UUID, val ventGroup: Int, val location: Triple<Int, Int, Int>) : IdActionElement("enter_vent") {
        override fun toJson() = buildJsonObject {
            put("player", player.toString())
            put("ventGroup", ventGroup)
            putLocation("location", location)
        }
    }

    class Exit(val player: UUID, val ventGroup: Int, val location: Triple<Int, Int, Int>) : IdActionElement("exit_vent") {
        override fun toJson() = buildJsonObject {
            put("player", player.toString())
            put("ventGroup", ventGroup)
            putLocation("location", location)
        }
    }

    class Switch(val player: UUID, val ventGroup: Int, val from: Triple<Int, Int, Int>, val to: Triple<Int, Int, Int>) : IdActionElement("switch_vent") {
        override fun toJson() = buildJsonObject {
            put("player", player.toString())
            put("ventGroup", ventGroup)
            putLocation("from", from)
            putLocation("to", to)
        }
    }

    class StartCreating(val player: UUID, val ventGroup: Int, val location: Triple<Int, Int, Int>) : IdActionElement("start_creating_vent") {
        override fun toJson() = buildJsonObject {
            put("player", player.toString())
            put("ventGroup", ventGroup)
            putLocation("location", location)
        }
    }

    class FailedCreating(val player: UUID, val ventGroup: Int, val location: Triple<Int, Int, Int>) : IdActionElement("failed_creating_vent") {
        override fun toJson() = buildJsonObject {
            put("player", player.toString())
            put("ventGroup", ventGroup)
            putLocation("location", location)
        }
    }

    class FinishCreating(val player: UUID, val ventGroup: Int, val location: Triple<Int, Int, Int>) : IdActionElement("finish_creating_vent") {
        override fun toJson() = buildJsonObject {
            put("player", player.toString())
            put("ventGroup", ventGroup)
            putLocation("location", location)
        }
    }
}