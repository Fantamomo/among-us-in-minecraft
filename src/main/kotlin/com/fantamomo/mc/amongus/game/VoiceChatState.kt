package com.fantamomo.mc.amongus.game

import com.fantamomo.mc.amongus.player.AmongUsPlayer

/**
 * Describes why voice chat is currently disabled in a [Game].
 *
 * `null` (see [Game.voiceChatDisableReason]) means voice chat is enabled.
 *
 * @author Fantamomo
 * @since 2.7-SNAPSHOT
 */
sealed interface VoiceChatDisableReason {
    /** The player responsible for voice chat being disabled, if any. */
    val player: AmongUsPlayer? get() = null

    /**
     * Simple Voice Chat is not installed, or its Among Us integration is disabled.
     *
     * Changes from or to this reason are never announced to the players.
     */
    data object NotAvailable : VoiceChatDisableReason

    /** A bot is in the game and [com.fantamomo.mc.amongus.data.AmongUsConfig.VoiceChat.fallbackToTextChatWithBots] is enabled. */
    data class BotInGame(override val player: AmongUsPlayer) : VoiceChatDisableReason

    /** A human player has no (connected) voice chat and [com.fantamomo.mc.amongus.data.AmongUsConfig.VoiceChat.fallbackToTextChat] is enabled. */
    data class PlayerWithoutVoiceChat(override val player: AmongUsPlayer) : VoiceChatDisableReason
}

/**
 * The event that caused the voice chat state of a [Game] to be recalculated.
 *
 * Used to tell the players exactly *why* voice chat was enabled or disabled.
 *
 * @author Fantamomo
 * @since 2.7-SNAPSHOT
 */
sealed interface VoiceChatUpdateCause {
    val player: AmongUsPlayer

    data class PlayerJoined(override val player: AmongUsPlayer) : VoiceChatUpdateCause
    data class PlayerLeft(override val player: AmongUsPlayer) : VoiceChatUpdateCause
    data class BotJoined(override val player: AmongUsPlayer) : VoiceChatUpdateCause
    data class BotLeft(override val player: AmongUsPlayer) : VoiceChatUpdateCause
    data class VoiceChatConnected(override val player: AmongUsPlayer) : VoiceChatUpdateCause
    data class VoiceChatDisconnected(override val player: AmongUsPlayer) : VoiceChatUpdateCause
}
