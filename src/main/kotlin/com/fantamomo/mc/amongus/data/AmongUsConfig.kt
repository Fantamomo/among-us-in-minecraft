package com.fantamomo.mc.amongus.data

import com.fantamomo.mc.amongus.AmongUs
import com.fantamomo.mc.amongus.ai.AiProvider
import com.fantamomo.mc.amongus.data.classes.DisconnectBehavior
import com.fantamomo.mc.amongus.util.config.MainConfig
import com.fantamomo.mc.amongus.util.config.map
import com.fantamomo.mc.amongus.util.config.mapContent
import com.fantamomo.mc.amongus.util.internal.MorphSkinManager
import com.fantamomo.mc.amongus.util.skinblender.VirusSkinBlender
import io.ktor.http.*
import org.bukkit.configuration.ConfigurationSection
import kotlin.time.Duration.Companion.hours

object AmongUsConfig : MainConfig() {

    private var internalTestingConfigOverride: ConfigurationSection? = null

    override fun getConfig() = internalTestingConfigOverride ?: AmongUs.config

    @Suppress("UnusedExpression")
    fun init() {
        MsgCommandBlocker; MorphBlender; Roles; Modifications; GameCreation; VoiceChat
    }

    object MsgCommandBlocker : SubConfigSection("msg-command-blocker") {
        val disabled by boolean("disabled")
            .default(false)
        val legacy by boolean("legacy")
            .default(false)
        val commands by stringList("commands")
            .default(listOf("msg", "tell", "w", "me", "minecraft:tell", "minecraft:msg", "minecraft:w", "minecraft:me"))
    }

    object MorphBlender : SubConfigSection("morph-blender") {
        val enabled by boolean("enabled")
            .default(false)
        val blender by string("blender")
            .default(VirusSkinBlender.id)
        val visibility by enumeration<MorphSkinManager.Visibility>("visibility")
            .default(MorphSkinManager.Visibility.AUTO)
    }

    object Roles : SubConfigSection("roles") {
        val disabled by stringList("disabled")
            .mapContent { it.lowercase() }
            .default(emptyList())
            .map { it.toSet() }
    }

    object Modifications : SubConfigSection("modifications") {
        val disabled by stringList("disabled")
            .mapContent { it.lowercase() }
            .default(emptyList())
            .map { it.toSet() }
    }

    object GameCreation : SubConfigSection("game-creation") {
        val everyoneCanCreate by boolean("everyone-can-create")
            .default(false)
        val maxGames by int("max-games")
            .default(10)
        val ignoreAdmins by boolean("ignore-admins")
            .default(true)
    }

    object ActionLogUpload : SubConfigSection("action-log-upload") {
        val enabled by boolean("enabled")
            .default(true)
        val url by string("url")
            .default("https://logs.among-us-in-minecraft.fantamomo.com")
            .validate { parseUrl(it) != null }
        val sendToPlayers by boolean("send-to-players")
            .default(true)
        val ttl by duration("ttl")
            .validate { it.isPositive() }
            .default(48.hours)
    }

    object AI : SubConfigSection("ai") {
        val enabled by boolean("enabled")
            .default(false)

        object Provider : SubConfigSection("provider") {
            val type by enumeration<AiProvider>("type")
                .nullable()
                .default(AiProvider.OpenRouter)
            val baseUrl by string("base-url")
                .default("")
            val chatCompletionsPath by string("chat-completions-path")
                .default("")
            val modelPath by string("model-path")
                .default("")
            val embeddingsPath by string("embeddings-path")
                .default("")
            val responsesAPIPath by string("responses-api-path")
                .default("")
            val moderationsPath by string("moderations-path")
                .default("")
            val modelsPath by string("models-path")
                .default("")
        }

        val model by string("model")
            .default("google/gemini-2.5-flash")
            .map { it.split(";") }

        val generateGameSummary by boolean("generate-game-summary")
            .default(true)
        val latencyWarning by boolean("latency-warning")
            .default(true)
    }

    object Bots : SubConfigSection("bots") {
        val enabled by boolean("enabled")
            .default(true)

        val onlyAdmins by boolean("only-admins")
            .default(false)
        val adminIgnoreBotsLimit by boolean("admin-ignore-bots-limit")
            .default(true)
        val maxBotsPerGame by int("max-bots-per-game")
            .default(5)
    }

    object VoiceChat : SubConfigSection("voice-chat") {
        val enabled by boolean("enabled")
            .default(true)
        val ignoreVoiceChatInstallation by boolean("ignore-voice-chat-installation")
            .default(false)

        val inGameEnabled by boolean("in-game-enabled")
            .default(true)
        val inGameDistance by double("in-game-distance")
            .default(10.0)
        val inGameIgnoreWalls by boolean("in-game-ignore-walls")
            .default(false)

        val lobbyEnabled by boolean("lobby-enabled")
            .default(true)
        val meetingEnabled by boolean("meeting-enabled")
            .default(true)

        val deadPlayersEnabled by boolean("dead-players-enabled")
            .default(true)
        val deadPlayersCanHearAlive by boolean("dead-players-can-hear-alive")
            .default(true)

        val requireMod by boolean("require-mod")
            .default(false)
        val fallbackToTextChat by boolean("fallback-to-text-chat")
            .default(true)
        val fallbackToTextChatWithBots by boolean("fallback-to-text-chat-with-bots")
            .default(false)

        val inGameDisconnectBehavior by enumeration<DisconnectBehavior>("in-game-disconnect-behavior")
            .default(DisconnectBehavior.CONTINUE)

        val useVoiceChatCategories by boolean("use-voice-chat-categories")
            .default(true)

        val createGroups by boolean("create-groups")
            .default(true)

        val removePrevGroup by boolean("remove-prev-group")
            .default(true)
    }

    val animateScoreboard by boolean("animate-scoreboard")
        .default(true)
}