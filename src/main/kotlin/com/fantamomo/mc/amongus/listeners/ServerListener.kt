package com.fantamomo.mc.amongus.listeners

import com.fantamomo.mc.amongus.AmongUs
import com.fantamomo.mc.amongus.AmongUsConstants
import com.fantamomo.mc.amongus.data.AmongUsConfig
import com.fantamomo.mc.amongus.integration.voicechat.AmongUsVoiceChatPlugin
import com.fantamomo.mc.amongus.player.LastPlayerLocationManager
import com.fantamomo.mc.amongus.util.internal.MorphSkinManager
import de.maxhenkel.voicechat.api.BukkitVoicechatService
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.server.ServerLoadEvent
import org.bukkit.event.server.ServiceRegisterEvent

object ServerListener : Listener {

    @EventHandler
    fun onServerLoad(event: ServerLoadEvent) {
        if (event.type == ServerLoadEvent.LoadType.RELOAD) {
            // This should normally never happen.
            // Paper disables /reload when lifecycle events are registered.
            // If this executes, the server was likely forced to reload anyway.
            AmongUs.slF4JLogger.apply {
                error("")
                error("========== AMONGUS RELOAD WARNING ==========")
                error("A SERVER RELOAD WAS DETECTED.")
                error("This plugin does NOT support reloading.")
                error("")
                error("Reloading can lead to:")
                error("- Corrupted internal game state")
                error("- Broken task or scheduler execution")
                error("- Memory leaks due to duplicate classes and objects")
                error("- Inconsistent player or match data")
                error("")
                error("ACTION REQUIRED:")
                error("-> Completely STOP the server.")
                error("-> Start it again normally.")
                error(" ")
                error("DO NOT use /reload with this plugin installed.")
                error("============================================")
                error("")
            }
        } else {
            LastPlayerLocationManager.load()
        }
        MorphSkinManager.init()
    }

    @EventHandler
    fun onServiceRegister(event: ServiceRegisterEvent) {
        // to interact with Simple Voice Chat, we need to register our Among Us voice chat plugin,
        // if we would follow the instructions in the Simple Voice Chat documentation,
        // we would access the BukkitVoicechatService in onEnable in our plugin.
        // The problem is that it doesn't matter, where or how we look for BukkitVoicechatService
        // we are always to late or early, so instead of hopping to find the right time,
        // we wait for the ServiceRegisterEvent to be fired (which fires when a service is registered)
        // look if it is BukkitVoicechatService and if it is, register our Among Us voice chat plugin
        // the downside is that we do not log if the voice chat plugin is available but we missed the registration
        // or something else went wrong, because we can not be sure that the registration might happen later
        val service = event.provider.provider as? BukkitVoicechatService ?: return
        if (AmongUsConfig.VoiceChat.enabled) {
            if (AmongUsConstants.VOICE_CHAT_AVAILABLE) {
                try {
                    service.registerPlugin(AmongUsVoiceChatPlugin)
                } catch (e: Exception) {
                    AmongUs.slF4JLogger.error("An error occurred while trying to register the Among Us voice chat plugin, voice chat support may not be available", e)
                }
            } else {
                AmongUs.slF4JLogger.warn("Voice chat is enabled but not available, please download the Voice Chat plugin and install it or set 'voice-chat.enabled' to 'false' in the config")
            }
        } else if (AmongUsConstants.VOICE_CHAT_AVAILABLE && !AmongUsConfig.VoiceChat.ignoreVoiceChatInstallation) {
            AmongUs.slF4JLogger.warn("It seams like the voice chat plugin is installed, but not enabled in the among us config, please enable it in the config, so that we can restrict voice chat usage.")
            AmongUs.slF4JLogger.warn("You can hide this message by setting 'voice-chat.ignore-voice-chat-installation' to 'true' in the config.")
        }
    }
}