package com.fantamomo.mc.amongus.data

import com.fantamomo.mc.amongus.AmongUs
import com.fantamomo.mc.amongus.ai.AiProvider
import com.fantamomo.mc.amongus.util.internal.MorphSkinManager
import com.fantamomo.mc.amongus.util.skinblender.VirusSkinBlender
import org.bukkit.configuration.ConfigurationSection
import kotlin.time.Duration

object AmongUsConfig {

    private val config = AmongUs.config

    open class ConfigSection(vararg sectionId: String) {
        val section = sectionId.fold(config as ConfigurationSection) { acc, id ->
            acc.getConfigurationSection(id) ?: acc.createSection(id)
        }
    }

    @Suppress("UnusedExpression")
    fun init() {
        MsgCommandBlocker; MorphBlender; Roles; Modifications; GameCreation; VoiceChat
    }

    object MsgCommandBlocker : ConfigSection("msg-command-blocker") {
        val disabled = section.getBoolean("disabled", false)
        val legacy = section.getBoolean("legacy", false)
        val commands = section.getStringList("commands")
    }

    object MorphBlender : ConfigSection("morph-blender") {
        val enabled = section.getBoolean("enabled", false)
        val blender = section.getString("blender", VirusSkinBlender.id)
        val visibility = section.getString("visibility")?.let(MorphSkinManager.Visibility::getOrNull)
            ?: MorphSkinManager.Visibility.AUTO
    }

    object Roles : ConfigSection("roles") {
        val disabled = section.getStringList("disabled").map { it.lowercase() }.toSet()
    }

    object Modifications : ConfigSection("modifications") {
        val disabled = section.getStringList("disabled").map { it.lowercase() }.toSet()
    }

    object GameCreation : ConfigSection("game-creation") {
        val everyoneCanCreate = section.getBoolean("everyone-can-create", false)
        val maxGames = section.getInt("max-games", 10)
        val ignoreAdmins = section.getBoolean("ignore-admins", true)
    }

    object ActionLogUpload : ConfigSection("action-log-upload") {
        val enabled = section.getBoolean("enabled", false)
        val url =
            section.getString("url", "http://localhost:29243") // todo: replace with url of the real server when it's up
        val sendToPlayers = section.getBoolean("send-to-players", true)
        val ttl = section.getString("ttl", "24h")?.let { Duration.parseOrNull(it) }?.takeIf { it.isPositive() }
    }

    object AI : ConfigSection("ai") {
        val enabled = section.getBoolean("enabled", false)

        object Provider : ConfigSection("ai", "provider") {
            val type = section.getString("type", "openrouter")?.let { AiProvider.getOrNull(it) }
            val baseUrl = section.getString("base-url", "").orEmpty()
            val chatCompletionsPath = section.getString("chat-completions-path", "").orEmpty()
            val modelPath = section.getString("model-path", "").orEmpty()
            val embeddingsPath = section.getString("embeddings-path", "").orEmpty()
        }
        val model = section.getString("model", "qwen/qwen3-32b")!!.split(";")

        val generateGameSummary = section.getBoolean("generate-game-summary", true)
        val latencyWarning = section.getBoolean("latency-warning", true)
    }

    object Bots : ConfigSection("bots") {
        val enabled = section.getBoolean("enabled", true)

        val onlyAdmins = section.getBoolean("only-admins", false)
        val adminIgnoreBotsLimit = section.getBoolean("admin-ignore-bots-limit", false)
        val maxBotsPerGame = section.getInt("max-bots-per-game", 5)
    }

    object VoiceChat : ConfigSection("voice-chat") {
        val enabled = section.getBoolean("enabled", false)
        val ignoreVoiceChatInstallation = section.getBoolean("ignore-voice-chat-installation", false)

        val inGameEnabled = section.getBoolean("in-game-enabled", true)
        val inGameDistance = section.getDouble("in-game-distance", 10.0)
        val inGameIgnoreWalls = section.getBoolean("in-game-ignore-walls", false)

        val lobbyEnabled = section.getBoolean("lobby-enabled", true)
        val meetingEnabled = section.getBoolean("meeting-enabled", true)

        val deadPlayersEnabled = section.getBoolean("dead-players-enabled", true)
        val deadPlayersCanHearAlive = section.getBoolean("dead-players-can-hear-alive", true)

        val requireMod = section.getBoolean("require-mod", false)
        val fallbackToTextChat = section.getBoolean("fallback-to-text-chat", false)
        val fallbackToTextChatWithBots = section.getBoolean("fallback-to-text-chat-with-bots", false)

        val inGameDisconnectBehavior = section.getString("in-game-disconnect-behavior")
            ?.let(DisconnectBehavior::getOrNull)
            ?: DisconnectBehavior.CONTINUE

        val useVoiceChatCategories = section.getBoolean("use-voice-chat-categories", true)

        val createGroups = section.getBoolean("create-groups", true)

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
    }

    val animateScoreboard = config.getBoolean("animate-scoreboard", true)
}