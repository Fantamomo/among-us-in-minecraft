package com.fantamomo.mc.amongus.integration.voicechat

import de.maxhenkel.voicechat.api.VoicechatApi
import de.maxhenkel.voicechat.api.VoicechatPlugin
import de.maxhenkel.voicechat.api.VoicechatServerApi
import de.maxhenkel.voicechat.api.events.EventRegistration
import org.slf4j.Logger
import org.slf4j.LoggerFactory

object AmongUsVoiceChatPlugin : VoicechatPlugin {
    private val logger: Logger = LoggerFactory.getLogger(AmongUsVoiceChatPlugin::class.java)

    private var initialized = false
    private var voicechatApi: VoicechatServerApi? = null

    /**
     * Checks whether the voice chat integration has been initialized.
     *
     * **Warning:** Before calling this method, check
     * [com.fantamomo.mc.amongus.AmongUsConstants.VOICE_CHAT_AVAILABLE]
     * to ensure that the Simple Voice Chat mod is installed.
     *
     * Calling this method when Simple Voice Chat is not available may cause
     * a [NoClassDefFoundError] because this class depends on the Simple Voice Chat API.
     */
    fun isInitialized() = initialized

    /**
     * Returns the initialized Simple Voice Chat server API instance.
     *
     * **Warning:** Before calling this method, check
     * [com.fantamomo.mc.amongus.AmongUsConstants.VOICE_CHAT_AVAILABLE]
     * and [isInitialized] to ensure that the Simple Voice Chat mod is installed and the integration is available.
     *
     * Calling this method when Simple Voice Chat is not available may cause
     * a [NoClassDefFoundError] because this class depends on the Simple Voice Chat API.
     *
     * @throws IllegalStateException if the voice chat API has not been initialized yet.
     */
    fun getVoiceChatApi(): VoicechatServerApi = voicechatApi ?: throw IllegalStateException("Voice chat api object is null")

    override fun getPluginId() = "AmongUs"

    override fun initialize(api: VoicechatApi?) {
        if (api == null) throw IllegalArgumentException("Voice chat api object is null")
        if (api !is VoicechatServerApi) throw IllegalArgumentException("Voice chat api object is not a server api")
        initialized = true
        voicechatApi = api
        logger.info("Initialized voice chat integration")
    }

    override fun registerEvents(registration: EventRegistration?) {
        if (registration == null) throw IllegalArgumentException("Event registration object is null")

        VoiceChatEventListener.register(registration)

        logger.info("Successfully registered voice chat events")
    }
}