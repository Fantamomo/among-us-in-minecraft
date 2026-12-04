package com.fantamomo.mc.amongus.util.config

/**
 * Describes how a raw YAML value is turned into a typed Kotlin value and back.
 *
 * The raw value is what Bukkit's [org.bukkit.configuration.ConfigurationSection.get] returns:
 * a [String], [Boolean], [Number], [List], nested [org.bukkit.configuration.ConfigurationSection],
 * a [Map] (inside lists) or an already deserialized
 * [org.bukkit.configuration.serialization.ConfigurationSerializable]. It is never `null`:
 * missing values are handled by [ConfigValue] (default / nullable), not by the type.
 *
 * Types are composable: [list], [map], [validate] and friends wrap other types.
 * To support a new kind of value, implement this interface (or derive one with [map]) and pass it
 * to [ConfigSection.value], ideally behind a small extension function on [ConfigSection]:
 *
 * ```
 * fun ConfigSection.location(key: String) = value(key, LocationType)
 * ```
 *
 * @see ConfigTypes for the built-in types.
 */
interface ConfigType<T : Any> {

    /** Human readable name, used in error messages (e.g. `"integer"`, `"list of string"`). */
    val description: String

    /**
     * Converts [raw] into [T].
     *
     * @throws ConfigDecodeException if [raw] is not a valid [T].
     */
    fun decode(raw: Any): T

    /**
     * Converts [value] back into something Bukkit can store in a YAML file.
     *
     * @throws UnsupportedOperationException if this type cannot be written back.
     */
    fun encode(value: T): Any

    companion object {
        /** Creates a type from two functions. */
        fun <T : Any> of(
            description: String,
            encode: ((T) -> Any)? = null,
            decode: (Any) -> T,
        ): ConfigType<T> = SimpleConfigType(description, encode, decode)
    }
}

private class SimpleConfigType<T : Any>(
    override val description: String,
    private val encoder: ((T) -> Any)?,
    private val decoder: (Any) -> T,
) : ConfigType<T> {
    override fun decode(raw: Any): T = decoder(raw)

    override fun encode(value: T): Any =
        encoder?.invoke(value) ?: throw UnsupportedOperationException("Type '$description' cannot be encoded")

    override fun toString() = description
}

/**
 * Thrown by [ConfigType.decode] if a raw value cannot be converted.
 * The message should describe what was expected, it is shown to the server admin.
 */
open class ConfigDecodeException(message: String, cause: Throwable? = null) : Exception(message, cause)

internal fun Any.describeRaw(): String = when (this) {
    is String -> "'$this'"
    is org.bukkit.configuration.ConfigurationSection -> "a section"
    is Map<*, *> -> "a map"
    is List<*> -> "a list"
    else -> "$this (${this::class.simpleName})"
}

/**
 * Throws a [ConfigDecodeException] saying that [expected] was expected but [raw] was found.
 */
fun typeMismatch(expected: String, raw: Any): Nothing =
    throw ConfigDecodeException("expected $expected but got ${raw.describeRaw()}")

// Combinators

/**
 * Derives a new type by converting the decoded value with [transform].
 *
 * If [transform] returns `null` or throws, the value is treated as invalid.
 * [reverse] is used for [ConfigType.encode]; without it the new type cannot be encoded.
 */
fun <T : Any, R : Any> ConfigType<T>.map(
    description: String = this.description,
    reverse: ((R) -> T)? = null,
    transform: (T) -> R?,
): ConfigType<R> = MappedConfigType(this, description, reverse, transform)

private class MappedConfigType<T : Any, R : Any>(
    private val base: ConfigType<T>,
    override val description: String,
    private val reverse: ((R) -> T)?,
    private val transform: (T) -> R?,
) : ConfigType<R> {
    override fun decode(raw: Any): R {
        val value = base.decode(raw)
        val result = try {
            transform(value)
        } catch (e: ConfigDecodeException) {
            throw e
        } catch (e: Exception) {
            throw ConfigDecodeException("invalid $description ${raw.describeRaw()}: ${e.message}", e)
        }
        return result ?: throw ConfigDecodeException("invalid $description ${raw.describeRaw()}")
    }

    override fun encode(value: R): Any {
        val reverse = reverse ?: throw UnsupportedOperationException("Type '$description' cannot be encoded")
        return base.encode(reverse(value))
    }

    override fun toString() = description
}

/**
 * Returns a type that rejects decoded values for which [predicate] returns `false`.
 */
fun <T : Any> ConfigType<T>.validate(message: String = "is not valid", predicate: (T) -> Boolean): ConfigType<T> =
    ValidatedConfigType(this, message, predicate)

private class ValidatedConfigType<T : Any>(
    private val base: ConfigType<T>,
    private val message: String,
    private val predicate: (T) -> Boolean,
) : ConfigType<T> by base {
    override fun decode(raw: Any): T {
        val value = base.decode(raw)
        if (!predicate(value)) throw ConfigDecodeException("value ${raw.describeRaw()} $message")
        return value
    }

    override fun toString() = base.toString()
}

/** A list whose elements are of this type. */
fun <T : Any> ConfigType<T>.list(): ConfigType<List<T>> = ConfigTypes.list(this)

/** A set whose elements are of this type. */
fun <T : Any> ConfigType<T>.set(): ConfigType<Set<T>> = ConfigTypes.set(this)
