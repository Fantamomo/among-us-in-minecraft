package com.fantamomo.mc.amongus.util.log.elements

import com.fantamomo.mc.amongus.util.log.IdActionElement
import com.fantamomo.mc.amongus.util.log.put
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.*

object AdvancementActionElements {

    class Awarded(val player: UUID, val advancement: String) : IdActionElement("advancement_awarded") {
        override fun toJson() = buildJsonObject {
            put("player", player)
            put("advancement", advancement)
        }
    }
}