package com.fantamomo.mc.amongus.util.log.elements

import com.fantamomo.mc.amongus.player.AmongUsPlayerType
import com.fantamomo.mc.amongus.player.info.DeadReason
import com.fantamomo.mc.amongus.util.log.IdActionElement
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.util.*

object PlayerActionElements {
    private val logger: Logger = LoggerFactory.getLogger(PlayerActionElements::class.java)

    class PlayerJoin(val player: UUID, val type: AmongUsPlayerType) : IdActionElement("player_join") {
        override fun toJson(): JsonElement = buildJsonObject {
            put("player", player.toString())
            put("type", type.name.lowercase())
        }
    }

    class PlayerDisconnect(val player: UUID) : IdActionElement("player_disconnect") {
        override fun toJson(): JsonElement = buildJsonObject {
            put("player", player.toString())
        }
    }

    class PlayerRejoin(val player: UUID) : IdActionElement("player_rejoin") {
        override fun toJson(): JsonElement = buildJsonObject {
            put("player", player.toString())
        }
    }

    class PlayerRemove(val player: UUID) : IdActionElement("player_remove") {
        override fun toJson(): JsonElement = buildJsonObject {
            put("player", player.toString())
        }
    }

    class PlayerLeave(val player: UUID) : IdActionElement("player_leave") {
        override fun toJson(): JsonElement = buildJsonObject {
            put("player", player.toString())
        }
    }

    class PlayerDeath(val player: UUID, val reason: DeadReason) : IdActionElement("player_death") {
        override fun toJson(): JsonElement = buildJsonObject {
            put("player", player.toString())
            when (reason) {
                !is DeadReason.Murdered if reason !is DeadReason.Poisoned -> {
                    val name = when (reason) {
                        DeadReason.Command -> "command"
                        DeadReason.Disconnected -> "disconnected"
                        DeadReason.Ejected -> "ejected"
                        DeadReason.Suicide -> "suicide"
                        DeadReason.Unknown -> "unknown"
                    }
                    put("reason", name)
                }

                is DeadReason.Murdered -> {
                    putJsonObject("reason") {
                        put("type", "murdered")
                        put("killer", reason.murderer.uuid.toString())
                    }
                }

                is DeadReason.Poisoned -> {
                    putJsonObject("reason") {
                        put("type", "poisoned")
                        put("killer", reason.witch.uuid.toString())
                    }
                }

                else -> {
//                    error("unreachable") // while this code is unreachable, it would be bad to throw an expected when there's one time when it gets reached, so we log it instead
                    logger.error("unreachable code was reached??? (reason = $reason, player = $player), please report this to the plugin author")
                }
            }
        }
    }

    class PlayerChat(val player: UUID, val type: String, val message: String) : IdActionElement("player_chat") {
        override fun toJson(): JsonElement = buildJsonObject {
            put("player", player.toString())
            put("type", type)
            put("message", message)
        }
    }

    class PlayerChatFailed(val player: UUID, val message: String) : IdActionElement("player_chat_failed") {
        override fun toJson(): JsonElement = buildJsonObject {
            put("player", player.toString())
            put("message", message)
        }
    }
}