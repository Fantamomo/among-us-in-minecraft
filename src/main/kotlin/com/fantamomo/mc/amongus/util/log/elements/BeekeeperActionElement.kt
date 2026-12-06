package com.fantamomo.mc.amongus.util.log.elements

import com.fantamomo.mc.amongus.util.log.IdActionElement
import com.fantamomo.mc.amongus.util.log.putLocation
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.*

object BeekeeperActionElement {
    class PlaceBeehive(val player: UUID, val position: Triple<Int, Int, Int>) : IdActionElement("place_beehive") {
        override fun toJson() = buildJsonObject {
            put("player", player.toString())
            putLocation("location", position)
        }
    }

    class BeeAttack(val target: UUID, val hivePosition: Triple<Int, Int, Int>, val hiveOwner: UUID) : IdActionElement("bee_attack") {
        override fun toJson() = buildJsonObject {
            put("target", target.toString())
            putLocation("hive_position", hivePosition)
            put("hive_owner", hiveOwner.toString())
        }
    }

    class BeeAttackEnd(val target: UUID, val hivePosition: Triple<Int, Int, Int>, val hiveOwner: UUID) : IdActionElement("bee_attack_end") {
        override fun toJson() = buildJsonObject {
            put("target", target.toString())
            putLocation("hive_position", hivePosition)
            put("hive_owner", hiveOwner.toString())
        }
    }
}