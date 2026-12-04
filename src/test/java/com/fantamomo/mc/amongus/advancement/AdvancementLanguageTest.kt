package com.fantamomo.mc.amongus.advancement

import java.util.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AdvancementLanguageTest {

    @Test
    fun testAdvancementKeysExistInAllLanguages() {
        val requiredKeys = listOf(
            "advancement.award.self",
            "advancement.award.other",
            "advancement.ui.title",
            "advancement.ui.status.completed",
            "advancement.ui.status.incomplete",
            "advancement.ui.status.in_progress",
            "advancement.ui.progress",
            "advancement.ui.previous_page",
            "advancement.ui.next_page",
            "advancement.ui.page",
            "advancement.ui.back",
            "advancement.ui.summary",
            "advancement.ui.type.single",
            "advancement.ui.type.progressive",
            "advancement.ui.type.sequenced",
            "advancement.ui.secret.name",
            "advancement.ui.secret.description",
            "advancement.ui.awarded_after_game",
            "advancement.ui.steps.best",
            "advancement.ui.steps.attempts",
            "advancement.ui.steps.part",
            "advancement.ui.steps.timeout",
            "advancement.ui.steps.failures",
            "advancement.ui.steps.group.all",
            "advancement.ui.steps.group.any",
            "advancement.fast_vent_kill",
            "advancement.fast_vent_kill.description",
            "advancement.fast_vent_kill.description.other",
            "advancement.the_perfect_kill",
            "advancement.the_perfect_kill.description",
            "advancement.the_perfect_kill.description.other",
            "advancement.first_game",
            "advancement.first_game.description",
            "advancement.first_game.description.other",
            "advancement.veteran",
            "advancement.veteran.description",
            "advancement.veteran.description.other",
            "advancement.task_master",
            "advancement.task_master.description",
            "advancement.task_master.description.other",
            "advancement.vent_rat",
            "advancement.vent_rat.description",
            "advancement.vent_rat.description.other",
            "advancement.self_report",
            "advancement.self_report.description",
            "advancement.self_report.description.other",
            "advancement.ghost_victory",
            "advancement.ghost_victory.description",
            "advancement.ghost_victory.description.other",
            "game.lobby.item.name.advancements",
            "command.error.advancements.not_player"
        )

        for (lang in listOf("lang_en_US.properties", "lang_de_DE.properties")) {
            val stream = javaClass.classLoader.getResourceAsStream("lang/$lang")
            assertNotNull(stream, "Language file lang/$lang should exist")
            val props = Properties().apply {
                stream.bufferedReader().use { load(it) }
            }

            assertEquals("2", props.getProperty("version"), "Language version should be 2 for $lang")

            for (key in requiredKeys) {
                val value = props.getProperty(key)
                assertNotNull(value, "Key '$key' is missing in $lang")
                assertTrue(value.isNotBlank(), "Key '$key' should not be blank in $lang")
            }
        }
    }

    /**
     * Every registered advancement needs a name and both descriptions, and every visible step of a sequenced
     * advancement needs its language key, so a missing translation fails the build instead of showing up in the GUI.
     */
    @OptIn(ExperimentalAdvancementApi::class)
    @Test
    fun testEveryAdvancementAndStepHasLanguageKeys() {
        val requiredKeys = Advancement.advancements.flatMap { advancement ->
            val keys = listOf("advancement.${advancement.id}", "advancement.${advancement.id}.description", "advancement.${advancement.id}.description.other")
            if (advancement is SequencedAdvancement) keys + advancement.runner.visibleSteps.map { it.languageKey } else keys
        }

        for (lang in listOf("lang_en_US.properties", "lang_de_DE.properties")) {
            val props = Properties().apply {
                this@AdvancementLanguageTest.javaClass.classLoader.getResourceAsStream("lang/$lang")!!.bufferedReader().use { load(it) }
            }
            val missing = requiredKeys.filter { props.getProperty(it).isNullOrBlank() }
            assertTrue(missing.isEmpty(), "Missing keys in $lang: $missing")
        }
    }
}
