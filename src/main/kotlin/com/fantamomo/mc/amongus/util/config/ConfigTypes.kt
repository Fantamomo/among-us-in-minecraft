package com.fantamomo.mc.amongus.util.config

import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.serialization.ConfigurationSerializable
import java.util.*
import kotlin.time.Duration
import kotlin.uuid.Uuid

/**
 * The built-in [ConfigType]s.
 *
 * Scalars are decoded leniently where the meaning is unambiguous: `"10"` is a valid integer,
 * `10` is a valid double and `"yes"` is a valid boolean. Everything else is rejected.
 */
object ConfigTypes {

    val BOOLEAN: ConfigType<Boolean> = ConfigType.of("boolean", encode = { it }) { raw ->
        when (raw) {
            is Boolean -> raw
            is String -> when (raw.trim().lowercase()) {
                "true", "yes", "on" -> true
                "false", "no", "off" -> false
                else -> typeMismatch("boolean", raw)
            }

            else -> typeMismatch("boolean", raw)
        }
    }

    val LONG: ConfigType<Long> = ConfigType.of("integer", encode = { it }) { raw ->
        when (raw) {
            is Byte, is Short, is Int, is Long -> raw.toLong()
            is Float, is Double -> {
                val double = raw.toDouble()
                if (double % 1.0 != 0.0 || double !in Long.MIN_VALUE.toDouble()..Long.MAX_VALUE.toDouble())
                    typeMismatch("integer", raw)
                double.toLong()
            }

            is String -> raw.trim().toLongOrNull() ?: typeMismatch("integer", raw)
            else -> typeMismatch("integer", raw)
        }
    }

    val INT: ConfigType<Int> = ConfigType.of("integer", encode = { it }) { raw ->
        val long = LONG.decode(raw)
        if (long !in Int.MIN_VALUE..Int.MAX_VALUE) typeMismatch("integer between ${Int.MIN_VALUE} and ${Int.MAX_VALUE}", raw)
        long.toInt()
    }

    val DOUBLE: ConfigType<Double> = ConfigType.of("number", encode = { it }) { raw ->
        when (raw) {
            is Number -> raw.toDouble()
            is String -> raw.trim().toDoubleOrNull() ?: typeMismatch("number", raw)
            else -> typeMismatch("number", raw)
        }
    }

    val FLOAT: ConfigType<Float> = DOUBLE.map(reverse = Float::toDouble) { it.toFloat() }

    /** Any scalar (string, number, boolean) as its text. Lists and sections are rejected. */
    val STRING: ConfigType<String> = ConfigType.of("string", encode = { it }) { raw ->
        when (raw) {
            is String -> raw
            is Number, is Boolean, is Char -> raw.toString()
            else -> typeMismatch("string", raw)
        }
    }

    /** A [Duration] in Kotlin's format (`"24h"`, `"1h 30m"`, `"45s"`) or ISO-8601 (`"PT24H"`). */
    val DURATION: ConfigType<Duration> = STRING.map("duration (e.g. '30s', '5m', '24h')", reverse = Duration::toString) {
        Duration.parseOrNull(it.trim())
    }

    @Suppress("RemoveRedundantQualifierName")
    val UUID: ConfigType<UUID> = STRING.map("UUID", reverse = java.util.UUID::toString) {
        java.util.UUID.fromString(it.trim())
    }

    @Suppress("RemoveRedundantQualifierName")
    val Uuid: ConfigType<Uuid> = STRING.map("Uuid", reverse = kotlin.uuid.Uuid::toString) {
        kotlin.uuid.Uuid.parse(it.trim())
    }

    // Enums

    /**
     * An enum constant, matched against [key] of every constant.
     *
     * Matching ignores case, surrounding whitespace and treats `-`, `_` and spaces as equal,
     * so `in-game`, `IN_GAME` and `In Game` all match a constant named `IN_GAME`.
     * Encoding writes `key(constant)` lower-cased with `-` (e.g. `in-game`) when [key] is the default.
     *
     * @param key the text a constant is identified by, defaults to its [Enum.name].
     */
    fun <E : Enum<E>> enum(
        clazz: Class<E>,
        key: (E) -> String = Enum<E>::name,
    ): ConfigType<E> {
        val enumConstants = clazz.enumConstants
        val constants = enumConstants.associateBy { normalizeEnumKey(key(it)) }
        val description = "one of ${enumConstants.joinToString { enumKeyForDisplay(key(it)) }}"
        return ConfigType.of(description, encode = { enumKeyForDisplay(key(it)) }) { raw ->
            constants[normalizeEnumKey(STRING.decode(raw))] ?: typeMismatch(description, raw)
        }
    }

    inline fun <reified E : Enum<E>> enum(noinline key: (E) -> String = Enum<E>::name): ConfigType<E> =
        enum(E::class.java, key)

    private fun normalizeEnumKey(key: String) = key.trim().replace('-', '_').replace(' ', '_').lowercase()
    private fun enumKeyForDisplay(key: String) = key.replace('_', '-').lowercase()

    // Collections

    /**
     * A list of [element]s. A single scalar value is accepted as a list with one element,
     * so `commands: /msg` behaves like `commands: [/msg]`.
     */
    fun <T : Any> list(element: ConfigType<T>): ConfigType<List<T>> =
        ConfigType.of("list of ${element.description}", encode = { list -> list.map(element::encode) }) { raw ->
            val rawList = when (raw) {
                is List<*> -> raw
                is ConfigurationSection, is Map<*, *> -> typeMismatch("list of ${element.description}", raw)
                else -> listOf(raw)
            }
            rawList.mapIndexed { index, item ->
                if (item == null) throw ConfigDecodeException("element [$index] is null")
                try {
                    element.decode(item)
                } catch (e: ConfigDecodeException) {
                    throw ConfigDecodeException("element [$index]: ${e.message}", e)
                }
            }
        }

    /** Like [list], but duplicates are removed (insertion order is kept). */
    fun <T : Any> set(element: ConfigType<T>): ConfigType<Set<T>> =
        list(element).map("set of ${element.description}", reverse = Set<T>::toList) { it.toCollection(LinkedHashSet()) }

    /** A section (or inline map) with string keys and [value]s. Insertion order is kept. */
    fun <V : Any> map(value: ConfigType<V>): ConfigType<Map<String, V>> =
        ConfigType.of("map of ${value.description}", encode = { map -> map.mapValues { value.encode(it.value) } }) { raw ->
            val entries: Map<String, Any?> = when (raw) {
                is ConfigurationSection -> raw.getKeys(false).associateWith { raw.get(it) }
                is Map<*, *> -> raw.entries.associate { it.key.toString() to it.value }
                else -> typeMismatch("map of ${value.description}", raw)
            }
            entries.mapValuesTo(LinkedHashMap()) { [key, item] ->
                if (item == null) throw ConfigDecodeException("entry '$key' is null")
                try {
                    value.decode(item)
                } catch (e: ConfigDecodeException) {
                    throw ConfigDecodeException("entry '$key': ${e.message}", e)
                }
            }
        }

    // Bukkit

    /**
     * A Bukkit [ConfigurationSerializable] (e.g. `ItemStack`, `Location`, `Vector`, `Color`),
     * which Bukkit already deserializes while loading the file.
     */
    fun <T : ConfigurationSerializable> serializable(clazz: Class<T>): ConfigType<T> =
        ConfigType.of(clazz.simpleName, encode = { it }) { raw ->
            if (clazz.isInstance(raw)) clazz.cast(raw) else typeMismatch(clazz.simpleName, raw)
        }

    inline fun <reified T : ConfigurationSerializable> serializable(): ConfigType<T> = serializable(T::class.java)
}
