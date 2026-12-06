package com.fantamomo.mc.amongus.util.config

import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration
import kotlin.test.*
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

class ConfigSystemTest {

    enum class Visibility { PUBLIC, UNLISTED, PRIVATE, AUTO }
    enum class DisconnectBehavior { CONTINUE, DISABLE }
    enum class Provider(val id: String) { OpenRouter("openrouter"), Local("local-llm") }

    object TestConfig : MainConfig() {
        var yaml = YamlConfiguration()
        override fun getConfig(): ConfigurationSection = yaml

        val animateScoreboard by boolean("animate-scoreboard").default(true)

        object MsgCommandBlocker : SubConfigSection("msg-command-blocker") {
            val disabled by boolean("disabled").default(false)
            val commands by stringList("commands").default(emptyList())
        }

        object MorphBlender : SubConfigSection("morph-blender") {
            val blender by string("blender").default("virus")
            val visibility by enumeration<Visibility>("visibility").default(Visibility.AUTO)
        }

        object Roles : SubConfigSection("roles") {
            val disabled by stringList("disabled")
                .map { list -> list.map { it.lowercase() }.toSet() }
                .default(emptySet())
        }

        object GameCreation : SubConfigSection("game-creation") {
            val maxGames by int("max-games").default(10).inRange(1..100)
        }

        object ActionLogUpload : SubConfigSection("action-log-upload") {
            val ttl by duration("ttl").validate("must be positive") { it.isPositive() }.nullable().default(24.hours)
            val ttlFromString by string("ttl").default("24h").map(transform = Duration::parseOrNull)
        }

        object AI : SubConfigSection("ai") {
            val model by string("model").default("qwen/qwen3-32b").map { it.split(";") }

            object ProviderSection : SubConfigSection("provider") {
                val type by enumeration<Provider>("type") { it.id }.nullable().default(Provider.OpenRouter)
                val baseUrl by string("base-url").default("")
            }
        }

        object VoiceChat : SubConfigSection("voice-chat") {
            val inGameDistance by double("in-game-distance").default(10.0)
            val behavior by enumeration<DisconnectBehavior>("in-game-disconnect-behavior").default(DisconnectBehavior.CONTINUE)
            val optional by string("optional").nullable()
            val required by int("required")
        }

        object Content : SubConfigSection("content") {
            val lower by stringList("lower").default(listOf("A", "B")).mapContent { it.lowercase() }
            val durations by stringList("durations").nullable().mapContent { Duration.parseOrNull(it) }
        }
    }

    private fun load(text: String) {
        TestConfig.yaml = YamlConfiguration().apply { loadFromString(text.trimIndent()) }
        TestConfig.reload()
    }

    @Test
    fun `defaults are used when keys are missing`() {
        load("")
        assertTrue(TestConfig.animateScoreboard)
        assertFalse(TestConfig.MsgCommandBlocker.disabled)
        assertEquals(emptyList(), TestConfig.MsgCommandBlocker.commands)
        assertEquals(Visibility.AUTO, TestConfig.MorphBlender.visibility)
        assertEquals(emptySet(), TestConfig.Roles.disabled)
        assertEquals(10, TestConfig.GameCreation.maxGames)
        assertEquals(24.hours, TestConfig.ActionLogUpload.ttl)
        assertEquals(24.hours, TestConfig.ActionLogUpload.ttlFromString)
        assertEquals(listOf("qwen/qwen3-32b"), TestConfig.AI.model)
        assertEquals(Provider.OpenRouter, TestConfig.AI.ProviderSection.type)
        assertNull(TestConfig.VoiceChat.optional)
        assertFailsWith<MissingConfigValueException> { TestConfig.VoiceChat.required }
    }

    @Test
    fun `values are read and converted`() {
        load(
            """
            animate-scoreboard: false
            msg-command-blocker:
              commands: [msg, tell]
            morph-blender:
              visibility: unlisted
            roles:
              disabled: [Impostor, SHERIFF]
            game-creation:
              max-games: "42"
            action-log-upload:
              ttl: 1h
            ai:
              model: a;b
              provider:
                type: local_LLM
            voice-chat:
              in-game-distance: 5
              in-game-disconnect-behavior: disable
              optional: hi
              required: 3
            """
        )
        assertFalse(TestConfig.animateScoreboard)
        assertEquals(listOf("msg", "tell"), TestConfig.MsgCommandBlocker.commands)
        assertEquals(Visibility.UNLISTED, TestConfig.MorphBlender.visibility)
        assertEquals(setOf("impostor", "sheriff"), TestConfig.Roles.disabled)
        assertEquals(42, TestConfig.GameCreation.maxGames)
        assertEquals(1.hours, TestConfig.ActionLogUpload.ttl)
        assertEquals(listOf("a", "b"), TestConfig.AI.model)
        assertEquals(Provider.Local, TestConfig.AI.ProviderSection.type)
        assertEquals(5.0, TestConfig.VoiceChat.inGameDistance)
        assertEquals(DisconnectBehavior.DISABLE, TestConfig.VoiceChat.behavior)
        assertEquals("hi", TestConfig.VoiceChat.optional)
        assertEquals(3, TestConfig.VoiceChat.required)
        assertTrue(TestConfig.preload().isEmpty())
    }

    @Test
    fun `invalid values fall back`() {
        load(
            """
            game-creation:
              max-games: 1000
            action-log-upload:
              ttl: -5h
            morph-blender:
              visibility: nope
            ai:
              provider:
                type: nope
            voice-chat:
              required: abc
            """
        )
        assertEquals(10, TestConfig.GameCreation.maxGames)
        assertEquals(24.hours, TestConfig.ActionLogUpload.ttl)
        assertEquals(Visibility.AUTO, TestConfig.MorphBlender.visibility)
        assertEquals(Provider.OpenRouter, TestConfig.AI.ProviderSection.type)
        assertFailsWith<InvalidConfigValueException> { TestConfig.VoiceChat.required }
    }

    @Test
    fun `mapContent converts elements and defaults`() {
        load("")
        assertEquals(listOf("a", "b"), TestConfig.Content.lower)
        assertNull(TestConfig.Content.durations)
        load("content:\n  lower: [X, Y]\n  durations: [1h, 2h]")
        assertEquals(listOf("x", "y"), TestConfig.Content.lower)
        assertEquals(listOf(1.hours, 2.hours), TestConfig.Content.durations)
        load("content:\n  durations: [1h, nope]")
        assertNull(TestConfig.Content.durations)
    }

    @Test
    fun `reload reads values again`() {
        load("game-creation:\n  max-games: 5")
        assertEquals(5, TestConfig.GameCreation.maxGames)
        load("game-creation:\n  max-games: 6")
        assertEquals(6, TestConfig.GameCreation.maxGames)
    }

    @Test
    fun `paths and encoding`() {
        assertEquals("ai.provider", TestConfig.AI.ProviderSection.path)
        val type = ConfigTypes.enum<DisconnectBehavior>()
        assertEquals("continue", type.encode(DisconnectBehavior.CONTINUE))
        assertEquals(listOf("1h"), ConfigTypes.list(ConfigTypes.DURATION).encode(listOf(1.hours)))
    }
}
