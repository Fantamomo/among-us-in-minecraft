package com.fantamomo.mc.amongus.util.config

import kotlin.properties.ReadOnlyProperty
import kotlin.reflect.KProperty

/**
 * A single typed value of a [ConfigSection], similar to a `Column` in Kotlin Exposed.
 *
 * Values are created by the factory functions of [ConfigSection] and refined with builder calls.
 * Every builder call returns a **new** [ConfigValue], so the order of calls is the order in
 * which they are applied:
 *
 * ```
 * val maxGames by int("max-games").default(10).inRange(1..100)
 * val ttl by duration("ttl").nullable().default(24.hours)
 * val visibility by enumeration<Visibility>("visibility").default(Visibility.AUTO)
 * val disabled by stringList("disabled").map { list -> list.mapTo(HashSet()) { it.lowercase() } }.default(emptySet())
 * ```
 *
 * Resolution rules when the value is read:
 * 1. The key is set and decodes successfully → the decoded value.
 * 2. The key is missing (or `null`) → the default; if there is none, `null` for [nullable] values;
 *    otherwise a [MissingConfigValueException] is thrown.
 * 3. The key is set but invalid → a warning is logged and the same fallback as in 2. is used;
 *    if there is no fallback an [InvalidConfigValueException] is thrown.
 *
 * The result is cached until [MainConfig.reload] is called.
 *
 * @param T the Kotlin type of the value, nullable after [nullable].
 */
class ConfigValue<T> @PublishedApi internal constructor(
    /** The section this value belongs to. */
    val section: ConfigSection,
    /** The key inside [section]. */
    val key: String,
    /** The type used to decode (and encode) the value. */
    val type: ConfigType<T & Any>,
    /** Whether a missing value resolves to `null` instead of failing. */
    val isNullable: Boolean,
    private val defaultProvider: (() -> T)?,
) : ReadOnlyProperty<ConfigSection, T> {

    init {
        section.register(this)
    }

    /** The full path of this value, e.g. `ai.provider.type`. */
    val path: String
        get() = section.childPath(key)

    /** Whether a default value was defined via [default] or [defaultBy]. */
    val hasDefault: Boolean
        get() = defaultProvider != null

    /** The default value, or `null` if there is none (see [hasDefault]). */
    val defaultValue: T?
        get() = defaultProvider?.invoke()

    /** Whether the key is present in the config file (or its defaults). */
    val isSet: Boolean
        get() = section.handle.get(key) != null

    @Volatile
    private var cache: Cached? = null

    private class Cached(val generation: Int, val value: Any?)

    /** The current value. See the class documentation for the resolution rules. */
    val value: T
        get() {
            val generation = section.root.generation
            val cached = cache
            @Suppress("UNCHECKED_CAST")
            if (cached != null && cached.generation == generation) return cached.value as T
            val value = resolve()
            cache = Cached(generation, value)
            return value
        }

    private fun resolve(): T {
        val raw = section.handle.get(key) ?: return fallback()
        return try {
            type.decode(raw)
        } catch (e: Exception) {
            val reason = (if (e is ConfigDecodeException) e.message else null) ?: e.toString()
            val replacement = try {
                fallback()
            } catch (_: MissingConfigValueException) {
                throw InvalidConfigValueException(path, reason, e)
            }
            section.root.logger.warn("Invalid config value at '{}': {}. Using {} instead.", path, reason, replacement)
            replacement
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun fallback(): T = when {
        defaultProvider != null -> defaultProvider()
        isNullable -> null as T
        else -> throw MissingConfigValueException(path, type.description)
    }

    // Delegation

    operator fun provideDelegate(thisRef: ConfigSection, property: KProperty<*>): ConfigValue<T> {
        check(thisRef === section) {
            "ConfigValue '$path' must be delegated from the section it was created in (${section.path.ifEmpty { "<root>" }})"
        }
        return this
    }

    override fun getValue(thisRef: ConfigSection, property: KProperty<*>): T = value

    // Builders

    internal fun <R> copy(
        type: ConfigType<R & Any>,
        isNullable: Boolean,
        defaultProvider: (() -> R)?,
    ): ConfigValue<R> = ConfigValue(section, key, type, isNullable, defaultProvider)

    /** Makes the value optional: a missing value resolves to `null` (unless a [default] is set). */
    fun nullable(): ConfigValue<T?> = copy(type, true, defaultProvider)

    /** Uses [value] if the key is missing or invalid. */
    fun default(value: T): ConfigValue<T> = copy(type, isNullable) { value }

    /** Like [default], but the default is computed every time it is needed. */
    fun defaultBy(provider: () -> T): ConfigValue<T> = copy(type, isNullable, provider)

    /** Removes a previously set default. */
    fun noDefault(): ConfigValue<T> = copy(type, isNullable, null)

    /**
     * Rejects values for which [predicate] returns `false`; such values are treated like
     * any other invalid value (warning + fallback). Defaults are not validated.
     */
    fun validate(message: String = "is not valid", predicate: (T & Any) -> Boolean): ConfigValue<T> =
        copy(type.validate(message, predicate), isNullable, defaultProvider)

    /** Replaces the [ConfigType], keeping key, nullability and default. */
    fun withType(type: ConfigType<T & Any>): ConfigValue<T> = copy(type, isNullable, defaultProvider)

    override fun toString(): String = buildString {
        append("ConfigValue(").append(path).append(": ").append(type.description)
        if (isNullable) append('?')
        if (defaultProvider != null) append(" = ").append(defaultValue)
        append(')')
    }
}

// Builders depending on nullability

/**
 * Converts the value with [transform]. Returning `null` or throwing marks the config value as invalid.
 * An already set default is converted too, so `string("ttl").default("24h").map(Duration::parseOrNull)` works.
 *
 * @param reverse converts back, needed only for writing values (see [ConfigType.encode]).
 */
fun <T : Any, R : Any> ConfigValue<T>.map(reverse: ((R) -> T)? = null, transform: (T) -> R?): ConfigValue<R> {
    val default = mappedDefault(transform)?.let { provider ->
        { provider() ?: throw IllegalStateException("Default of config value '$path' is null") }
    }
    return copy(type.map(reverse = reverse, transform = transform), isNullable, default)
}

/** Nullable variant of [map]: `null` stays `null`. */
@JvmName("mapNullable")
fun <T : Any, R : Any> ConfigValue<T?>.map(reverse: ((R) -> T)? = null, transform: (T) -> R?): ConfigValue<R?> {
    val default = mappedDefault(transform)
    return copy(type.map(reverse = reverse, transform = transform), isNullable, default)
}

/**
 * Converts every element of a list with [transform], e.g. `stringList("disabled").mapContent { it.lowercase() }`.
 * If [transform] returns `null` or throws for any element, the whole value is invalid.
 * An already set default is converted too.
 *
 * @param reverse converts an element back, needed only for writing values (see [ConfigType.encode]).
 */
fun <T : Any, R : Any> ConfigValue<List<T>>.mapContent(
    reverse: ((R) -> T)? = null,
    transform: (T) -> R?,
): ConfigValue<List<R>> = map(reverse = reverse?.let(::listReverse), transform = listTransform(transform))

/** Nullable variant of [mapContent]: `null` stays `null`. */
@JvmName("mapContentNullable")
fun <T : Any, R : Any> ConfigValue<List<T>?>.mapContent(
    reverse: ((R) -> T)? = null,
    transform: (T) -> R?,
): ConfigValue<List<R>?> = map(reverse = reverse?.let(::listReverse), transform = listTransform(transform))

private fun <T : Any, R : Any> listTransform(transform: (T) -> R?): (List<T>) -> List<R> = { list ->
    list.mapIndexed { index, element ->
        transform(element) ?: throw ConfigDecodeException("element [$index]: invalid value '$element'")
    }
}

private fun <T : Any, R : Any> listReverse(reverse: (R) -> T): (List<R>) -> List<T> = { list -> list.map(reverse) }

/** Converts the default (if any) with [transform]; a `null` default stays `null`. */
private fun <T, R : Any> ConfigValue<T>.mappedDefault(transform: (T & Any) -> R?): (() -> R?)? {
    if (!hasDefault) return null
    return {
        defaultValue?.let { default ->
            transform(default)
                ?: throw IllegalStateException("Default value '$default' of config value '$path' is invalid")
        }
    }
}

/** Only accepts values inside [range]. */
fun <T : Comparable<T>> ConfigValue<T>.inRange(range: ClosedRange<T>): ConfigValue<T> =
    validate("must be between ${range.start} and ${range.endInclusive}") { it in range }

/** Only accepts values inside [range]. */
@JvmName("inRangeNullable")
fun <T : Comparable<T>> ConfigValue<T?>.inRange(range: ClosedRange<T>): ConfigValue<T?> =
    validate("must be between ${range.start} and ${range.endInclusive}") { it in range }

/** Only accepts strings that are not blank. */
fun ConfigValue<String>.notBlank(): ConfigValue<String> = validate("must not be blank") { it.isNotBlank() }

/** Only accepts strings that are not blank. */
@JvmName("notBlankNullable")
fun ConfigValue<String?>.notBlank(): ConfigValue<String?> = validate("must not be blank") { it.isNotBlank() }
