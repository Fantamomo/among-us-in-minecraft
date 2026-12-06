package com.fantamomo.mc.amongus.integration.voicechat

import com.fantamomo.mc.adventure.text.translatable
import com.fantamomo.mc.amongus.data.AmongUsConfig
import com.fantamomo.mc.amongus.game.GameManager
import com.fantamomo.mc.amongus.game.GamePhase
import com.fantamomo.mc.amongus.player.*
import com.fantamomo.mc.amongus.util.sendComponent
import de.maxhenkel.voicechat.api.VoicechatConnection
import de.maxhenkel.voicechat.api.events.*
import org.bukkit.entity.Player
import org.slf4j.Logger
import org.slf4j.LoggerFactory

/**
 * The class which listens on all events that are related to us.
 *
 * @author Fantamomo
 * @since 2.7-SNAPSHOT
 */
object VoiceChatEventListener {
    private val logger: Logger = LoggerFactory.getLogger(VoiceChatEventListener::class.java)

    fun register(registration: EventRegistration) {
        registration.registerEvent(VoicechatServerStartedEvent::class.java, this::onVoicechatServerStarted, 500)
        registration.registerEvent(MicrophonePacketEvent::class.java, this::onMicrophone, 500)
        registration.registerEvent(EntitySoundPacketEvent::class.java, this::onEntitySound, 500)
        registration.registerEvent(CreateGroupEvent::class.java, this::onCreateGroup, 500)
        registration.registerEvent(JoinGroupEvent::class.java, this::onJoinGroup, 500)
        registration.registerEvent(LeaveGroupEvent::class.java, this::onLeaveGroup, 500)
        registration.registerEvent(PlayerConnectedEvent::class.java, this::onPlayerConnected, 500)
        registration.registerEvent(PlayerDisconnectedEvent::class.java, this::onPlayerDisconnected, 500)
    }

    private fun onPlayerConnected(event: PlayerConnectedEvent) {
        val connection = event.connection ?: return
        val player = connection.player.player as? Player ?: return
        val amongUsPlayer = PlayerManager.getPlayer(player) ?: return
        amongUsPlayer.game.onVoiceChatConnectionChanged(amongUsPlayer, true)
    }

    private fun onPlayerDisconnected(event: PlayerDisconnectedEvent) {
        val player = event.playerUuid ?: return
        val amongUsPlayer = PlayerManager.getPlayer(player)?.humanOrNull ?: return
        amongUsPlayer.game.onVoiceChatConnectionChanged(amongUsPlayer, false)
    }

    private fun onVoicechatServerStarted(event: VoicechatServerStartedEvent) {
        AmongUsVoiceChatPlugin.registerVolumeCategory()
    }

    private fun onMicrophone(event: MicrophonePacketEvent) {
        val senderConnection = event.senderConnection ?: return
        val senderPlayer = senderConnection.player.player as? Player ?: return
        val sender = PlayerManager.getPlayer(senderPlayer) ?: return

        // I come from an among us player, so we cancel it
        // we don't need to check if the voice chat is enabled, because we wouldn't be here in the first place
        event.cancel()

        // if voice chat is not enabled for this game (e.g. chat fallback), do not send the sound packet
        if (!sender.game.voiceChatEnabled) return

        val soundPacket = event.packet

        val phase = sender.game.phase

        VoiceChatProximityChecker.markSpeaking(sender)

        var sendAtLeastOnce = false

        fun sendIfInReach(receiver: AmongUsPlayer, connection: VoicechatConnection, category: String?) {
            val audibility = VoiceChatProximityChecker.resolve(
                sender,
                receiver,
                whispering = event.packet.isWhispering,
                unlimitedRange = event.voicechat.voiceChatDistance
            ) ?: return

            when (audibility) {
                VoiceChatProximityChecker.Audibility.Unrestricted ->
                    event.voicechat.sendStaticSoundPacketTo(
                        connection,
                        soundPacket.staticSoundPacketBuilder().category(category).build()
                    )

                is VoiceChatProximityChecker.Audibility.Positional -> {
                    // The position and range encode how loud (muffled) and from which direction the voice is heard
                    val packet = event.packet.locationalSoundPacketBuilder()
                        .position(event.voicechat.createPosition(audibility.x, audibility.y, audibility.z))
                        .distance(audibility.range.toFloat())
                        .category(category)
                        .build()
                    event.voicechat.sendLocationalSoundPacketTo(connection, packet)
                }
            }
            sendAtLeastOnce = true
        }

        for (receiver in sender.game.players) {
            if (receiver === sender) continue
            if (receiver.isBot) continue
            val connection = receiver.voiceChatConnection ?: continue

            if (receiver.isAlive() && !sender.isAlive()) continue

            if (sender.isAlive() && !receiver.isAlive() && !AmongUsConfig.VoiceChat.deadPlayersCanHearAlive) continue

            if (!sender.isAlive() && !receiver.isAlive() && !AmongUsConfig.VoiceChat.deadPlayersEnabled) continue

            val category: VoiceChatVolumeCategory?

            when (phase) {
                GamePhase.LOBBY, GamePhase.STARTING -> {
                    if (!AmongUsConfig.VoiceChat.lobbyEnabled) continue
                    category = VoiceChatVolumeCategory.LOBBY
                }

                GamePhase.REVEALING_ROLES -> continue

                GamePhase.RUNNING -> {
                    if (!AmongUsConfig.VoiceChat.inGameEnabled) continue
                    sendIfInReach(receiver, connection, categoryIdFor(sender, receiver, VoiceChatVolumeCategory.IN_GAME))
                    continue
                }

                GamePhase.CALLING_MEETING,
                GamePhase.DISCUSSION,
                GamePhase.VOTING,
                GamePhase.ENDING_MEETING -> {
                    if (!AmongUsConfig.VoiceChat.meetingEnabled) {
                        // meeting voice chat is disabled, so we fall back to the in game restrictions
                        sendIfInReach(receiver, connection, categoryIdFor(sender, receiver, VoiceChatVolumeCategory.MEETING))
                        continue
                    }
                    category = VoiceChatVolumeCategory.MEETING
                }

                GamePhase.FINISHED -> {
                    // Voice chat is always enabled after the game has finished
                    category = null
                }
            }

            val packet = soundPacket.staticSoundPacketBuilder()
                .category(categoryIdFor(sender, receiver, category))
                .build()

            event.voicechat.sendStaticSoundPacketTo(connection, packet)
            sendAtLeastOnce = true
        }
        if (sendAtLeastOnce) {
            sender.game.voiceChatUsedAtLeastOnce = true
        }
    }

    /**
     * Resolves the id of the volume category a voice packet from [sender] to [receiver] should be played in.
     *
     * Dead/alive relations take precedence over the [phaseCategory]:
     * - dead -> dead uses [VoiceChatVolumeCategory.DEAD]
     * - alive -> dead uses [VoiceChatVolumeCategory.ALIVE]
     *
     * Returns `null` (no category, regular voice chat volume) if the category is not enabled,
     * since only enabled categories are sent to the clients.
     */
    private fun categoryIdFor(
        sender: AmongUsPlayer,
        receiver: AmongUsPlayer,
        phaseCategory: VoiceChatVolumeCategory?,
    ): String? {
        val category = when {
            receiver.isAlive() -> phaseCategory
            sender.isAlive() -> VoiceChatVolumeCategory.ALIVE
            else -> VoiceChatVolumeCategory.DEAD
        } ?: return null
        if (category !in AmongUsVoiceChatPlugin.enabledCategories) return null
        return category.id
    }

    /**
     * This is only used for sound packets from players outside the game.
     */
    private fun onEntitySound(event: EntitySoundPacketEvent) {
        // no games running, no need to process
        if (GameManager.getGames().isEmpty()) return

        val receiverConnection = event.receiverConnection ?: return
        val receiver = receiverConnection.player.player as? Player ?: return
        val amongUsReceiver = PlayerManager.getPlayer(receiver)

        val senderConnection = event.senderConnection ?: return
        val sender = senderConnection.player.player as? Player ?: return
        val amongUsSender = PlayerManager.getPlayer(sender)

        if (amongUsSender == null && amongUsReceiver == null) {
            // if both sender and receiver are not in a game, just return
            return
        }

        if (amongUsSender == null || amongUsReceiver == null) {
            // if one of the sender or receiver is not in a game, cancel the event
            event.cancel()
            return
        }

        if (amongUsSender.game !== amongUsReceiver.game) {
            // if the receiver and sender are in different games, cancel the event
            event.cancel()
            return
        }

        if (!amongUsSender.game.voiceChatEnabled) {
            // if voice chat is not enabled for this game, cancel the event
            // but we should never get here in the first place, but just in case
            event.cancel()
            return
        }

        if (amongUsReceiver.isAlive() && !amongUsSender.isAlive()) {
            // if the receiver is alive, but the sender not, cancel the event
            event.cancel()
            return
        }

        if (amongUsSender.isAlive() && !amongUsReceiver.isAlive()) {
            if (!AmongUsConfig.VoiceChat.deadPlayersCanHearAlive) {
                // if the sender is alive, but the receiver not and dead players can't hear alive players, cancel the event
                event.cancel()
                return
            }
        }

        if (!amongUsSender.isAlive() && !amongUsReceiver.isAlive()) {
            if (!AmongUsConfig.VoiceChat.deadPlayersEnabled) {
                // if the sender and receiver are both dead, but dead player voice chat are disabled, cancel the event
                event.cancel()
                return
            }
        }

        val phase = amongUsSender.game.phase

        when (phase) {
            GamePhase.LOBBY, GamePhase.STARTING -> {
                if (!AmongUsConfig.VoiceChat.lobbyEnabled) {
                    // if lobby voice chat are disabled, cancel the event
                    event.cancel()
                    return
                }
                // if lobby voice chat are enabled, just return
                return
            }

            GamePhase.REVEALING_ROLES -> {
                // in the revealing roles phase, always cancel the event
                event.cancel()
                return
            }

            GamePhase.RUNNING -> {
                if (!AmongUsConfig.VoiceChat.inGameEnabled) {
                    // if in game voice chat are disabled, cancel the event
                    event.cancel()
                    return
                }
            }

            GamePhase.CALLING_MEETING,
            GamePhase.DISCUSSION,
            GamePhase.VOTING,
            GamePhase.ENDING_MEETING -> {
                if (AmongUsConfig.VoiceChat.meetingEnabled) {
                    // if meeting voice chat are enabled, just return
                    return
                }
            }

            GamePhase.FINISHED -> {
                // if finished voice chat are enabled, just return
                return
            }
        }

        // we can only reach this point if we are in
        // RUNNING and inGame voice chat are enabled
        // or in a meeting, but meeting disabled so we fall back to the in game restricting

        if (!VoiceChatProximityChecker.shouldSendAudio(amongUsSender, amongUsReceiver)) {
            event.cancel()
        }
    }

    private fun onCreateGroup(event: CreateGroupEvent) = onGroupEvent(event)

    private fun onJoinGroup(event: JoinGroupEvent) = onGroupEvent(event)

    private fun onLeaveGroup(event: LeaveGroupEvent) = onGroupEvent(event)

    /**
     * We block the following group events:
     * - [CreateGroupEvent]
     * - [JoinGroupEvent]
     * - [LeaveGroupEvent]
     */
    private fun onGroupEvent(event: GroupEvent) {
        val connection = event.connection ?: return
        val player = connection.player.player as? Player ?: return
        val amongUsPlayer = PlayerManager.getPlayer(player) ?: return
        // if this change is caused by us, we don't want to block it
        if (amongUsPlayer.game.voiceChatGroupChanges) return
        event.cancel()
        amongUsPlayer.audience.sendComponent {
            when (event) {
                is CreateGroupEvent -> translatable("game.voicechat.blocked.group.create")
                is JoinGroupEvent -> translatable("game.voicechat.blocked.group.join")
                is LeaveGroupEvent -> translatable("game.voicechat.blocked.group.leave")
                else -> logger.warn("Unknown group event: $event")
            }
        }
    }
}