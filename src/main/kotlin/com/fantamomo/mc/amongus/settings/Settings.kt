package com.fantamomo.mc.amongus.settings

import com.fantamomo.mc.amongus.data.AmongUsDebug
import com.fantamomo.mc.amongus.game.Game
import com.fantamomo.mc.amongus.util.GameProvider
import com.fantamomo.mc.amongus.util.log.elements.GameActionElements

class Settings(override val game: Game) : GameProvider {
    private val data: MutableMap<String, Any> = mutableMapOf()
    private val recentlyChanged: MutableList<SettingsKey<*, *>> = mutableListOf()

    init {
        if (AmongUsDebug.DebugValues.DEFAULT_DISABLE_WIN_CHECK.isEnabled()) {
            set(SettingsKey.DEV.DO_WIN_CHECK, false)
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> getOrNull(key: SettingsKey<T, *>): T? = data[key.key] as? T

    fun <T : Any> getOrDefault(key: SettingsKey<T, *>, defaultValue: T) = getOrNull(key) ?: defaultValue

    operator fun <T : Any> get(key: SettingsKey<T, *>) = getOrDefault(key, key.effectiveDefaultValue)

    operator fun <T : Any> set(key: SettingsKey<T, *>, value: T) {
        set(key, value, true)
    }

    fun <T : Any> set(key: SettingsKey<T, *>, value: T, addToRecentlyChanged: Boolean = true) {
        if (addToRecentlyChanged) addRecentlyChanged(key)
        if (addToRecentlyChanged) game.actionLog.add(GameActionElements.SettingsChange.of(this, key, value))
        game.abortStartCooldown(GameActionElements.StartCountdownAborted.Reason.SETTING_CHANGED)
        data[key.key] = value
    }

    @Suppress("UNCHECKED_CAST")
    fun remove(key: SettingsKey<*, *>, addToRecentlyChanged: Boolean = true): Boolean {
        if (addToRecentlyChanged) addRecentlyChanged(key)
        if (addToRecentlyChanged) {
            val type = GameActionElements.SettingsChange.of(
                this,
                key as SettingsKey<Any, *>,
                key.effectiveDefaultValue
            )
            game.actionLog.add(type)
        }
        game.abortStartCooldown(GameActionElements.StartCountdownAborted.Reason.SETTING_CHANGED)
        return data.remove(key.key) != null
    }

    fun getRecentlyChanged(): List<SettingsKey<*, *>> = recentlyChanged

    private fun addRecentlyChanged(key: SettingsKey<*, *>) {
        if (recentlyChanged.contains(key)) return
        recentlyChanged.addFirst(key)
        if (recentlyChanged.size > 5) recentlyChanged.removeLast()
    }
}