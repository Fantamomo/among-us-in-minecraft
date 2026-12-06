package com.fantamomo.mc.amongus.util.log.elements

import com.fantamomo.mc.amongus.util.log.ActionLogLocationObject
import com.fantamomo.mc.amongus.util.log.IdActionElement
import com.fantamomo.mc.amongus.util.log.put
import com.fantamomo.mc.amongus.util.log.putLocationObject
import kotlinx.serialization.json.buildJsonObject
import java.util.*

object BeekeeperActionElement {
    class PlaceBeehive(val player: UUID, val position: ActionLogLocationObject) : IdActionElement("place_beehive") {
        override fun toJson() = buildJsonObject {
            put("player", player)
            putLocationObject("location", position)
        }
    }

    class BeeAttack(val target: UUID, val hivePosition: ActionLogLocationObject, val hiveOwner: UUID) : IdActionElement("bee_attack") {
        override fun toJson() = buildJsonObject {
            put("target", target)
            putLocationObject("hive_position", hivePosition)
            put("hive_owner", hiveOwner)
        }
    }

    class BeeAttackEnd(val target: UUID, val hivePosition: ActionLogLocationObject, val hiveOwner: UUID) : IdActionElement("bee_attack_end") {
        override fun toJson() = buildJsonObject {
            put("target", target)
            putLocationObject("hive_position", hivePosition)
            put("hive_owner", hiveOwner)
        }
    }
}