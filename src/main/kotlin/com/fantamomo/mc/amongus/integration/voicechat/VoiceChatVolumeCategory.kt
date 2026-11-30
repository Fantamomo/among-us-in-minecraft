package com.fantamomo.mc.amongus.integration.voicechat

import com.fantamomo.mc.amongus.data.AmongUsConfig
import de.maxhenkel.voicechat.api.VoicechatServerApi
import de.maxhenkel.voicechat.api.VolumeCategory

/**
 * When [AmongUsConfig.VoiceChat.useVoiceChatCategories] is enabled,
 * we send player audio to VoiceChat in different categories.
 *
 * That allows players to control the volume of different categories separately.
 *
 * @author Fantamomo
 * @since 2.7-SNAPSHOT
 */
enum class VoiceChatVolumeCategory(
    val id: String,
    val displayName: String,
    val description: String,
    private val enabled: () -> Boolean,
) {
    LOBBY(
        "among_us_lobby",
        "AU: Lobby",
        "Players talking in the lobby",
        { AmongUsConfig.VoiceChat.lobbyEnabled },
    ),
    IN_GAME(
        "among_us_in_game",
        "AU: In-Game",
        "Players talking during a game (outside of meetings)",
        { AmongUsConfig.VoiceChat.inGameEnabled },
    ),
    MEETING(
        "among_us_meeting",
        "AU: Meeting",
        "Players talking during a meeting",
        { AmongUsConfig.VoiceChat.meetingEnabled },
    ),
    DEAD(
        "among_us_dead",
        "AU: Dead",
        "Dead players talking to each other",
        { AmongUsConfig.VoiceChat.deadPlayersEnabled },
    ),
    ALIVE(
        "among_us_alive",
        "AU: Alive",
        "Living players as heard by dead players",
        { AmongUsConfig.VoiceChat.deadPlayersEnabled && AmongUsConfig.VoiceChat.deadPlayersCanHearAlive },
    );

    init {
        require(id.length in 1..16 && id.all { it in 'a'..'z' || it == '_' }) {
            "Invalid volume category id '$id': must be 1-16 chars, only a-z and _"
        }
        require(name.length <= 16) {
            "Invalid volume category name '$name': must be 1-16 chars"
        }
    }

    fun isEnabled(): Boolean = enabled()

    fun build(api: VoicechatServerApi): VolumeCategory =
        api.volumeCategoryBuilder()
            .setId(id)
            .setName(displayName)
            .setDescription(description.ifEmpty { null })
            .build()
}