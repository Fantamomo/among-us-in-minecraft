package com.fantamomo.mc.amongus.util.log

import kotlinx.serialization.json.*

open class IdActionElement(override val action: String) : ActionElement {
    override fun toJson(): JsonElement? = null

    override fun toString(): String {
        val dataString: String = when (val data = toJson()) {
            is JsonNull, null -> super.toString()

            is JsonObject, is JsonArray -> data.toString()

            is JsonPrimitive -> "($data)"
        }
        val name = this::class.java.simpleName
        return "$name<$action>$dataString"
    }
}