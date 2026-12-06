package com.fantamomo.mc.amongus.advancement

import com.fantamomo.mc.amongus.advancement.utils.step.StepInfo
import com.fantamomo.mc.amongus.advancement.utils.step.step
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalAdvancementApi::class)
class AdvancementPartIdsTest {

    /**
     * [createRunner] never touches its receiver, so an (unchecked) placeholder is enough here
     * and the runners in these tests do not need their own advancement objects.
     */
    @Suppress("UNCHECKED_CAST")
    private fun <T> placeholder(): T = null as T

    private val advancement: SequencedAdvancement = placeholder()

    @Test
    fun testStepsAreExtractedInSourceOrder() {
        val runner = advancement.createRunner {
            step("first") {
                step("nested") { awaitCustomLogic { } }
            }
            withTimeout(1.seconds) {
                step("in_timeout") { }
            }
            repeat(2) {
                step("in_loop") { }
            }
            step("last") { }
        }

        assertEquals(listOf("first", "nested", "in_timeout", "in_loop", "last"), runner.allSteps.map { it.key })
        assertEquals(listOf("first", "in_timeout", "in_loop", "last"), runner.steps.map { it.key })
    }

    @Test
    fun testStepHierarchy() {
        val runner = advancement.createRunner {
            step("a") {
                step("a1") { }
                step("a2") {
                    step("a2x") { }
                }
            }
            step("b") { }
        }

        val a = runner.step("a")
        val a2 = runner.step("a2")
        val a2x = runner.step("a2x")
        assertEquals(listOf("a1", "a2"), a.children.map(StepInfo::key))
        assertEquals(listOf("a2x"), a2.children.map(StepInfo::key))
        assertNull(a.parent)
        assertSame(a, a2.parent)
        assertSame(a2, a2x.parent)
        assertEquals(listOf(0, 1, 2, 0), listOf("a", "a2", "a2x", "b").map { runner.step(it).depth })
        assertEquals(listOf(0, 1, 0, 1), listOf("a", "a2", "a2x", "b").map { runner.step(it).index })
    }

    @Test
    fun testStepArgumentsAreCopied() {
        val runner = advancement.createRunner {
            step("custom", languageKey = "custom.language.key") { }
            step("default") { }
        }

        assertEquals("custom.language.key", runner.step("custom").declaredLanguageKey)
        assertEquals("custom.language.key", runner.step("custom").languageKey)
        assertNull(runner.step("default").declaredLanguageKey)
        assertEquals(StepInfo.defaultLanguageKey("id", "default"), "advancement.id.part.default")
    }

    @Test
    fun testParallelBranchesAreGrouped() {
        val runner = advancement.createRunner {
            step("before") { }
            allOf {
                branch("all_a") {
                    step("all_a_nested") { }
                }
                branch("all_b") { }
                branch { step("in_unnamed_branch") { } }
            }
            race {
                branch("race_a") { }
                branch("race_b") { }
            }
            step("after") { }
        }

        assertEquals(
            listOf("before", "all_a", "all_b", "in_unnamed_branch", "race_a", "race_b", "after"),
            runner.steps.map { it.key }
        )
        val allA = runner.step("all_a")
        val raceA = runner.step("race_a")
        assertEquals(allA.groupId, runner.step("all_b").groupId)
        assertEquals(allA.groupId, runner.step("in_unnamed_branch").groupId)
        assertEquals(raceA.groupId, runner.step("race_b").groupId)
        assertTrue(allA.groupId >= 0 && raceA.groupId >= 0 && allA.groupId != raceA.groupId)
        assertTrue(allA.groupRequiresAll)
        assertFalse(raceA.groupRequiresAll)
        assertEquals(-1, runner.step("all_a_nested").groupId, "a group only applies to its direct steps")
        assertEquals(-1, runner.step("before").groupId)

        assertEquals(
            listOf("1", "2a", "2b", "2c", "3a", "3b", "4"),
            runner.steps.map { it.displayIndex }
        )
        assertTrue(allA.isFirstInGroup)
        assertFalse(runner.step("all_b").isFirstInGroup)
        assertEquals("1", runner.step("all_a_nested").displayIndex)
    }

    @Test
    fun testHiddenStepsAndTimeouts() {
        val runner = advancement.createRunner {
            step("visible", timeoutSeconds = 7) { }
            step("hidden", hidden = true) {
                step("child_of_hidden") { }
            }
            step("last") { }
        }

        assertEquals(7, runner.step("visible").timeoutSeconds)
        assertTrue(runner.step("hidden").hidden)
        assertEquals(listOf("visible", "last"), runner.visibleSteps.map { it.key })
        assertEquals(listOf("1", "2"), runner.visibleSteps.map { it.displayIndex })
    }

    @Test
    fun testRunnerWithoutStepsHasNoSteps() {
        val runner = advancement.createRunner { }

        assertEquals(emptyList(), runner.steps)
        assertEquals(emptyList(), runner.allSteps)
    }
}
