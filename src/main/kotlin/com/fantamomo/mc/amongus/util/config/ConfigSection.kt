package com.fantamomo.mc.amongus.util.config

import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.serialization.ConfigurationSerializable
import kotlin.time.Duration

/**
 * A section of a YAML config, similar to a `Table` in Kotlin Exposed.
 *
 * Values are declared with the type functions below and refined with builder calls on [ConfigValue]:
 *
 * ```
 * object AmongUsConfig : MainConfig() {
 *     override fun getConfig() = AmongUs.config
 *
 *     val animateScoreboard by boolean("animate-scoreboard").default(true)
 *
 *     object GameCreation : SubConfigSection("game-creation") {
 *         val maxGames by int("max-games").default(10)
 *     }
 * }
 * ```
 *
 * Nested sections are declared with [SubConfigSection], the root with [MainConfig].
 * New value types can be added from anywhere with an extension function using [value]:
 *
 * ```
 * fun ConfigSection.location(key: String) = value(key, ConfigTypes.serializable<Location>())
 * ```
 */
sealed class ConfigSection(
    /** The key of this section inside its parent, empty for the root. */
    val name: String,
) {

    /** The enclosing section, `null` for the root. */
    abstract val parent: ConfigSection?

    /** The root of this config. */
    abstract val root: MainConfig

    /** The full path of this section, e.g. `ai.provider`. Empty for the root. */
    val path: String
        get() = parent?.childPath(name) ?: name

    internal fun childPath(key: String): String = path.let { if (it.isEmpty()) key else "$it.$key" }

    // -- Bukkit section handle ----------------------------------------------------------------

    @Volatile
    private var cachedHandle: Pair<Int, ConfigurationSection>? = null

    /** Resolves the Bukkit section backing this section, called again after every [MainConfig.reload]. */
    protected abstract fun resolveHandle(): ConfigurationSection

    /** The Bukkit section backing this section. Never `null`, a missing section is empty. */
    val handle: ConfigurationSection
        get() {
            val generation = root.generation
            cachedHandle?.let { (cachedGeneration, handle) -> if (cachedGeneration == generation) return handle }
            val handle = resolveHandle()
            cachedHandle = generation to handle
            return handle
        }

    // -- Registry -----------------------------------------------------------------------------

    private val registeredValues = LinkedHashMap<String, ConfigValue<*>>()
    private val registeredChildren = mutableListOf<SubConfigSection>()

    /**
     * The values declared in this section, by key. If a key is declared more than once
     * (e.g. through builder calls) the last declaration wins.
     */
    val values: Collection<ConfigValue<*>>
        get() = synchronized(registeredValues) { registeredValues.values.toList() }

    /**
     * The sub sections declared in this section. Kotlin `object`s are initialized lazily,
     * so only sections that were accessed at least once are listed.
     */
    val children: List<SubConfigSection>
        get() = synchronized(registeredChildren) { registeredChildren.toList() }

    internal fun register(value: ConfigValue<*>) {
        synchronized(registeredValues) { registeredValues[value.key] = value }
    }

    private fun register(child: SubConfigSection) {
        synchronized(registeredChildren) { registeredChildren += child }
    }

    /**
     * Resolves every known value of this section and its [children], so problems are logged now
     * instead of on first access.
     *
     * @return the values that could not be resolved at all (required values that are missing or invalid).
     */
    fun preload(): List<ConfigException> = buildList {
        for (value in values) {
            try {
                value.value
            } catch (e: ConfigException) {
                add(e)
            }
        }
        for (child in children) addAll(child.preload())
    }

    // -- Sub sections -------------------------------------------------------------------------

    /**
     * A nested section, declared as an `object` inside its parent:
     *
     * ```
     * object AI : SubConfigSection("ai") {
     *     object Provider : SubConfigSection("provider")
     * }
     * ```
     */
    abstract inner class SubConfigSection(name: String) : ConfigSection(name) {
        final override val parent: ConfigSection get() = this@ConfigSection
        final override val root: MainConfig get() = this@ConfigSection.root

        init {
            this@ConfigSection.register(this)
        }

        override fun resolveHandle(): ConfigurationSection =
            parent.handle.getConfigurationSection(name) ?: EmptyConfigurationSection
    }

    // -- Types --------------------------------------------------------------------------------

    /** Declares a value of any [type]. All other type functions delegate to this one. */
    fun <T : Any> value(key: String, type: ConfigType<T>): ConfigValue<T> =
        ConfigValue(this, key, type, isNullable = false, defaultProvider = null)

    fun boolean(key: String): ConfigValue<Boolean> = value(key, ConfigTypes.BOOLEAN)

    fun int(key: String): ConfigValue<Int> = value(key, ConfigTypes.INT)

    fun long(key: String): ConfigValue<Long> = value(key, ConfigTypes.LONG)

    fun double(key: String): ConfigValue<Double> = value(key, ConfigTypes.DOUBLE)

    fun float(key: String): ConfigValue<Float> = value(key, ConfigTypes.FLOAT)

    fun string(key: String): ConfigValue<String> = value(key, ConfigTypes.STRING)

    /** A [Duration] such as `30s`, `5m` or `24h`. */
    fun duration(key: String): ConfigValue<Duration> = value(key, ConfigTypes.DURATION)

    fun uuid(key: String): ConfigValue<java.util.UUID> = value(key, ConfigTypes.UUID)

    /**
     * An enum constant, matched by name ignoring case and `-`/`_`.
     *
     * @param by what a constant is identified by, defaults to its name (e.g. `{ it.llm.id }`).
     */
    inline fun <reified E : Enum<E>> enumeration(
        key: String,
        noinline by: (E) -> String = Enum<E>::name,
    ): ConfigValue<E> = value(key, ConfigTypes.enum(E::class.java, by))

    fun <T : Any> list(key: String, element: ConfigType<T>): ConfigValue<List<T>> = value(key, ConfigTypes.list(element))

    fun <T : Any> set(key: String, element: ConfigType<T>): ConfigValue<Set<T>> = value(key, ConfigTypes.set(element))

    /** A section (or inline map) with string keys. */
    fun <V : Any> map(key: String, valueType: ConfigType<V>): ConfigValue<Map<String, V>> =
        value(key, ConfigTypes.map(valueType))

    fun stringList(key: String): ConfigValue<List<String>> = list(key, ConfigTypes.STRING)

    fun stringSet(key: String): ConfigValue<Set<String>> = set(key, ConfigTypes.STRING)

    fun intList(key: String): ConfigValue<List<Int>> = list(key, ConfigTypes.INT)

    /** A list of enum constants, see [enumeration]. */
    inline fun <reified E : Enum<E>> enumerationList(
        key: String,
        noinline by: (E) -> String = Enum<E>::name,
    ): ConfigValue<List<E>> = list(key, ConfigTypes.enum(E::class.java, by))

    /** A Bukkit [ConfigurationSerializable] such as `ItemStack` or `Location`. */
    inline fun <reified T : ConfigurationSerializable> serializable(key: String): ConfigValue<T> =
        value(key, ConfigTypes.serializable(T::class.java))

    override fun toString(): String = "${this::class.simpleName}(${path.ifEmpty { "<root>" }})"
}
