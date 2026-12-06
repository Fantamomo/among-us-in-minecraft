package com.fantamomo.mc.amongus.util.log.elements

import com.fantamomo.mc.amongus.util.log.IdActionElement
import com.fantamomo.mc.amongus.util.log.put
import kotlinx.serialization.json.buildJsonObject
import java.util.*

object MorphActionElements {
    class StartMorph(val player: UUID, val target: UUID) : IdActionElement("start_morph") {
        override fun toJson() = buildJsonObject {
            put("player", player)
            put("target", target)
        }
    }
    class EndMorph(val player: UUID) : IdActionElement("end_morph") {
        override fun toJson() = buildJsonObject {
            put("player", player)
        }
    }
}