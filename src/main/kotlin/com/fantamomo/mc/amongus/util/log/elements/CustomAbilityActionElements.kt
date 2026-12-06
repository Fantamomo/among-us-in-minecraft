package com.fantamomo.mc.amongus.util.log.elements

import com.fantamomo.mc.amongus.util.log.IdActionElement
import com.fantamomo.mc.amongus.util.log.put
import kotlinx.serialization.json.buildJsonObject
import java.util.*

object CustomAbilityActionElements {
    class ArsonistDouse(val arsonist: UUID, val target: UUID) : IdActionElement("arsonist_douse") {
        override fun toJson() = buildJsonObject {
            put("arsonist", arsonist)
            put("target", target)
        }
    }

    class CamouflageModeActivated(val player: UUID) : IdActionElement("camouflage_mode_activated") {
        override fun toJson() = buildJsonObject {
            put("player", player)
        }
    }

    class CannibalEatBody(val cannibal: UUID, val body: UUID) : IdActionElement("cannibal_eat_body") {
        override fun toJson() = buildJsonObject {
            put("cannibal", cannibal)
            put("body", body)
        }
    }

    class RevealTeam(val seer: UUID, val target: UUID) : IdActionElement("reveal_team") {
        override fun toJson() = buildJsonObject {
            put("seer", seer)
            put("target", target)
        }
    }
}