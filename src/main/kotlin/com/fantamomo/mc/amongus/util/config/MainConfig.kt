package com.fantamomo.mc.amongus.util.config

import org.bukkit.configuration.ConfigurationSection
import org.slf4j.Logger
import org.slf4j.LoggerFactory

/**
 * The root of a config, backed by the [ConfigurationSection] returned by [getConfig].
 *
 * All values are read lazily and cached. After the underlying file was reloaded
 * (e.g. with `plugin.reloadConfig()`), call [reload] so every value is read again.
 */
abstract class MainConfig : ConfigSection("") {

    final override val parent: ConfigSection? get() = null
    final override val root: MainConfig get() = this

    /** Used to report invalid values. */
    open val logger: Logger = LoggerFactory.getLogger(this::class.java)

    /** Incremented by [reload]; cached sections and values of an older generation are read again. */
    @Volatile
    var generation: Int = 0
        private set

    /** Returns the Bukkit config this config reads from. Called again after every [reload]. */
    protected abstract fun getConfig(): ConfigurationSection

    final override fun resolveHandle(): ConfigurationSection = getConfig()

    /** Drops all cached values; they are read from [getConfig] again on next access. */
    fun reload() {
        synchronized(this) { generation++ }
    }
}
