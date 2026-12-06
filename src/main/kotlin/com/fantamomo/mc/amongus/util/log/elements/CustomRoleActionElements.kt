package com.fantamomo.mc.amongus.util.log.elements

import com.fantamomo.mc.amongus.util.log.IdActionElement
import com.fantamomo.mc.amongus.util.log.put
import kotlinx.serialization.json.buildJsonObject
import java.util.*

object CustomRoleActionElements {
    class SnitchOneTaskLeft(val player: UUID) : IdActionElement("snitch_one_task_left") {
        override fun toJson() = buildJsonObject {
            put("player", player)
        }
    }

    class SnitchFinishedTasks(val player: UUID) : IdActionElement("snitch_finished_tasks") {
        override fun toJson() = buildJsonObject {
            put("player", player)
        }
    }

    class ExecutionerTargetSelected(val player: UUID, val target: UUID?) : IdActionElement("executioner_target_selected") {
        override fun toJson() = buildJsonObject {
            put("player", player)
            put("target", target)
        }
    }
}