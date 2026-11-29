package com.fantamomo.mc.amongus.integration.voicechat

import com.fantamomo.mc.amongus.data.AmongUsConfig
import com.fantamomo.mc.amongus.game.GamePhase
import com.fantamomo.mc.amongus.player.AmongUsPlayer
import com.fantamomo.mc.amongus.player.PlayerManager
import com.fantamomo.mc.amongus.player.isAlive
import com.fantamomo.mc.amongus.player.isBot
import de.maxhenkel.voicechat.api.VoicechatConnection
import de.maxhenkel.voicechat.api.events.EntitySoundPacketEvent
import de.maxhenkel.voicechat.api.events.EventRegistration
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent
import org.bukkit.entity.Player

object VoiceChatEventListener {

    fun register(registration: EventRegistration) {
        registration.registerEvent(MicrophonePacketEvent::class.java, this::onMicrophone, 500)
        registration.registerEvent(EntitySoundPacketEvent::class.java, this::onEntitySound, 500)
    }

    fun onMicrophone(event: MicrophonePacketEvent) {
        val senderConnection = event.senderConnection ?: return
        val senderPlayer = senderConnection.player.player as? Player ?: return
        val sender = PlayerManager.getPlayer(senderPlayer) ?: return

        // I come from an among us player, so we cancel it
        // we don't need to check if the voice chat is enabled, because we wouldn't be here in the first place
        event.cancel()

        // if voice chat is not enabled for this game (e.g. chat fallback), do not send the sound packet
        if (!sender.game.voiceChatEnabled) return

        @Suppress("DEPRECATION") // TODO: use the new builder function
        val soundPacket = event.packet.toStaticSoundPacket()

        val phase = sender.game.phase

        VoiceChatProximityChecker.markSpeaking(sender)

        fun sendIfInReach(receiver: AmongUsPlayer, connection: VoicechatConnection) {
            val audibility = VoiceChatProximityChecker.resolve(
                sender,
                receiver,
                whispering = event.packet.isWhispering,
                unlimitedRange = event.voicechat.voiceChatDistance
            ) ?: return

            when (audibility) {
                VoiceChatProximityChecker.Audibility.Unrestricted ->
                    event.voicechat.sendStaticSoundPacketTo(connection, soundPacket)

                is VoiceChatProximityChecker.Audibility.Positional -> {
                    // The position and range encode how loud (muffled) and from which direction the voice is heard
                    val packet = event.packet.locationalSoundPacketBuilder()
                        .position(event.voicechat.createPosition(audibility.x, audibility.y, audibility.z))
                        .distance(audibility.range.toFloat())
                        .build()
                    event.voicechat.sendLocationalSoundPacketTo(connection, packet)
                }
            }
        }

        for (receiver in sender.game.players) {
            if (receiver === sender) continue
            if (receiver.isBot) continue
            val connection = receiver.voiceChatConnection ?: continue

            if (receiver.isAlive() && !sender.isAlive()) continue

            if (sender.isAlive() && !receiver.isAlive() && !AmongUsConfig.VoiceChat.deadPlayersCanHearAlive) continue

            if (!sender.isAlive() && !receiver.isAlive() && !AmongUsConfig.VoiceChat.deadPlayersEnabled) continue

            when (phase) {
                GamePhase.LOBBY, GamePhase.STARTING -> {
                    if (!AmongUsConfig.VoiceChat.lobbyEnabled) continue
                }

                GamePhase.REVEALING_ROLES -> continue

                GamePhase.RUNNING -> {
                    if (!AmongUsConfig.VoiceChat.inGameEnabled) continue
                    sendIfInReach(receiver, connection)
                    continue
                }

                GamePhase.CALLING_MEETING,
                GamePhase.DISCUSSION,
                GamePhase.VOTING,
                GamePhase.ENDING_MEETING -> {
                    if (!AmongUsConfig.VoiceChat.meetingEnabled) {
                        sendIfInReach(receiver, connection)
                        continue
                    }
                }

                GamePhase.FINISHED -> {
                    // Voice chat is always enabled after the game has finished
                }
            }

            event.voicechat.sendStaticSoundPacketTo(connection, soundPacket)
        }
    }

    /**
     * This is more a fallback, then a real solution,
     * because we cancel the onMicrophone event and send it out directly.
     */
    fun onEntitySound(event: EntitySoundPacketEvent) {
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
}