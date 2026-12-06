package com.fantamomo.mc.amongus.util.log

import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject


fun JsonObjectBuilder.putLocation(id: String, location: Triple<Int, Int, Int>) {
    putJsonObject(id) {
        put("x", location.first)
        put("y", location.second)
        put("z", location.third)
    }
}