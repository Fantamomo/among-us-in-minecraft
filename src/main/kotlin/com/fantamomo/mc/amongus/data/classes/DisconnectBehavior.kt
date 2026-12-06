package com.fantamomo.mc.amongus.data.classes;

/**
 * What happens if a player's voice chat disconnects while a game is running.
 */
enum class DisconnectBehavior {
    /** Voice chat stays enabled for everyone else; the disconnected player is ignored by the fallback check. */
    CONTINUE,

    /** The usual fallback rules apply (see `fallback-to-text-chat`), which may disable voice chat for everyone. */
    DISABLE;

    companion object {
        fun getOrNull(value: String) = entries.find { it.name.equals(value.trim().replace('-', '_'), true) }
    }
}