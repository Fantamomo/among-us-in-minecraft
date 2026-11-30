package com.fantamomo.mc.amongus.integration.voicechat

import com.fantamomo.mc.amongus.data.AmongUsConfig
import com.fantamomo.mc.amongus.integration.voicechat.VoiceChatVolumeCategory.entries
import com.fantamomo.mc.amongus.player.HumanAmongUsPlayer
import de.maxhenkel.voicechat.api.VoicechatApi
import de.maxhenkel.voicechat.api.VoicechatPlugin
import de.maxhenkel.voicechat.api.VoicechatServerApi
import de.maxhenkel.voicechat.api.VolumeCategory
import de.maxhenkel.voicechat.api.events.EventRegistration
import de.maxhenkel.voicechat.net.AddCategoryPacket
import de.maxhenkel.voicechat.net.NetManager
import de.maxhenkel.voicechat.net.RemoveCategoryPacket
import de.maxhenkel.voicechat.plugins.impl.VolumeCategoryImpl
import org.slf4j.Logger
import org.slf4j.LoggerFactory

/**
 * The implementation of [VoicechatPlugin] to interact with the voice chat plugin.
 *
 * This class is only loaded if [com.fantamomo.mc.amongus.AmongUsConstants.VOICE_CHAT_AVAILABLE] is `true`.
 *
 * **Warning: Accessing this class when [com.fantamomo.mc.amongus.AmongUsConstants.VOICE_CHAT_AVAILABLE] is `false`
 * might lead to a [ClassNotFoundException]
 *
 * @author Fantamomo
 * @since 2.7-SNAPSHOT
 */
object AmongUsVoiceChatPlugin : VoicechatPlugin {
    private val logger: Logger = LoggerFactory.getLogger(AmongUsVoiceChatPlugin::class.java)

    private var initialized = false
    private var voicechatApi: VoicechatServerApi? = null

    val enabledCategories: Map<VoiceChatVolumeCategory, VolumeCategory>
        field: MutableMap<VoiceChatVolumeCategory, VolumeCategory> = mutableMapOf()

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
    fun getVoiceChatApi(): VoicechatServerApi =
        voicechatApi ?: throw IllegalStateException("Voice chat api object is null")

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

    fun registerVolumeCategory() {
        if (!AmongUsConfig.VoiceChat.useVoiceChatCategories) return
        val api = getVoiceChatApi()
        for (category in entries) {
            if (category.isEnabled()) {
                val volumeCategory = category.build(api)
                if (volumeCategory !is VolumeCategoryImpl) {
                    logger.warn("Volume category $volumeCategory (of ${category.name}) is not a VolumeCategoryImpl")
                    continue
                }
                enabledCategories[category] = volumeCategory

                // we dont actually register the category in the Simple Voice Chat system,
                // if we would, the categories would be visible to ALL players, even those that are not in a game
                // so instead of telling everyone about the categories, we only tell the players that are in a game
                // this is done via some packet magic and internals of Simple Voice Chat
//                api.registerVolumeCategory(category.build(api))
            }
        }
    }

    fun sendCategoriesToPlayer(player: HumanAmongUsPlayer) {
        for (category in enabledCategories) {
            val packet = AddCategoryPacket(category.value as VolumeCategoryImpl)
            NetManager.sendToClient(player.player, packet)
        }
    }

    fun removeCategoriesFromPlayer(player: HumanAmongUsPlayer) {
        for (category in enabledCategories) {
            val packet = RemoveCategoryPacket(category.key.id)
            NetManager.sendToClient(player.player, packet)
        }
    }
}