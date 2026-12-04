package com.fantamomo.mc.amongus.advancement.sequence

import com.fantamomo.mc.amongus.advancement.*
import com.fantamomo.mc.amongus.advancement.utils.step.StepFailedException
import com.fantamomo.mc.amongus.advancement.utils.step.step
import com.fantamomo.mc.amongus.advancement.utils.step.stepFailed
import kotlin.test.*
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalAdvancementApi::class)
class SequenceEngineTest {

    /** [createRunner] never touches its receiver, see [com.fantamomo.mc.amongus.advancement.AdvancementPartIdsTest]. */
    @Suppress("UNCHECKED_CAST")
    private fun <T> placeholder(): T = null as T

    private val advancement: SequencedAdvancement = placeholder()

    private fun SequenceTestHarness.assertNoLeaks() {
        assertEquals(0, listenerCount, "event listeners leaked")
        assertEquals(0, timerCount, "timers leaked")
    }

    private fun SequenceTestHarness.lastResult() = finishedAttempts.last().second

    @Test
    fun testLinearSequence() {
        val runner = advancement.createRunner {
            step("a") { awaitEvent<TestEventA>() }
            step("b") { awaitEvent<TestEventB>() }
        }
        sequenceTest(runner) {
            emit(TestEventB())
            assertEquals(0, completed)
            emit(TestEventA())
            assertEquals(0, completed)
            emit(TestEventB())
            assertEquals(1, completed)
            assertTrue(supervisor.isStopped)
            assertNoLeaks()
            assertEquals(setOf("a", "b"), finishedAttempts.single { it.second.isSuccess }.first.completedSteps)
        }
    }

    @Test
    fun testFilterIgnoresOtherEvents() {
        val runner = advancement.createRunner {
            awaitEvent<TestEventA> { it.value == 2 }
        }
        sequenceTest(runner) {
            emit(TestEventA(1))
            assertEquals(0, completed)
            emit(TestEventA(2))
            assertEquals(1, completed)
        }
    }

    @Test
    fun testSlidingWindowStartsNewAttemptAfterFirstAction() {
        // kill 5 players within 5 minutes, see AdvancementSequenceRunner
        val runner = advancement.createRunner {
            step("first") { awaitEvent<TestEventA>() }
            withTimeout(5.minutes) {
                repeat(4) { awaitEvent<TestEventA>() }
            }
        }
        sequenceTest(runner) {
            for (at in listOf(0.seconds, 80.seconds, 152.seconds, 220.seconds, 304.seconds)) {
                advance(at - now)
                emit(TestEventA())
            }
            assertEquals(0, completed, "the first attempt was 4 seconds too late")
            advance(360.seconds - now)
            emit(TestEventA())
            assertEquals(1, completed, "the attempt that started with the second kill made it")
            assertNoLeaks()
        }
    }

    @Test
    fun testOnlyOneAttemptWaitsForTheFirstAction() {
        val runner = advancement.createRunner {
            awaitCustomLogic {
                awaitEvent<TestEventA>()
                awaitEvent<TestEventA>()
            }
            awaitEvent<TestEventB>()
        }
        sequenceTest(runner) {
            emit(TestEventA())
            // still inside the first action, no new attempt
            assertEquals(1, supervisor.attempts.size)
            emit(TestEventA())
            assertEquals(2, supervisor.attempts.size)
            assertEquals(1, supervisor.attempts.count { !it.isFirstActionCompleted })
        }
    }

    @Test
    fun testAwaitEventsWaitsForAnyTypeAndRespectsTimeouts() {
        val runner = advancement.createRunner {
            awaitEvent<TestEventC>()
            val event = withTimeout(5.seconds) { awaitEvents(TestEventA::class, TestEventB::class) }
            if (event !is TestEventB) fail()
        }
        sequenceTest(runner) {
            emit(TestEventC())
            advance(6.seconds)
            assertIs<SequenceTimeoutException>(lastResult().exceptionOrNull())
            emit(TestEventC())
            emit(TestEventB())
            assertEquals(1, completed)
            assertNoLeaks()
        }
    }

    @Test
    fun testStepTimeoutAndFailedStep() {
        val runner = advancement.createRunner {
            step("start") { awaitEvent<TestEventC>() }
            step("quick", timeoutSeconds = 3) { awaitEvent<TestEventA>() }
            step("check") {
                val event = awaitEvent<TestEventB>()
                if (event.value != 1) stepFailed()
            }
        }
        assertEquals(3, runner.step("quick").timeoutSeconds)
        sequenceTest(runner) {
            emit(TestEventC())
            advance(4.seconds)
            val timedOut = finishedAttempts.last().first
            assertEquals("quick", timedOut.failedStep?.key)
            assertEquals(setOf("start"), timedOut.completedSteps)

            emit(TestEventC())
            emit(TestEventA())
            emit(TestEventB(0))
            val failed = finishedAttempts.last()
            assertIs<StepFailedException>(failed.second.exceptionOrNull())
            assertEquals("check", failed.first.failedStep?.key)
            assertEquals(setOf("start", "quick"), failed.first.completedSteps)
            assertEquals(0, completed)
        }
    }

    @Test
    fun testWithTimeoutOrNullOnlyCatchesItsOwnTimeout() {
        var inner: Any? = "not set"
        val runner = advancement.createRunner {
            awaitEvent<TestEventC>()
            withTimeout(10.seconds) {
                inner = withTimeoutOrNull(2.seconds) { awaitEvent<TestEventA>() }
                withTimeoutOrNull(60.seconds) { awaitEvent<TestEventB>() }
            }
        }
        sequenceTest(runner) {
            emit(TestEventC())
            advance(3.seconds)
            assertNull(inner, "the inner timeout returns null")
            advance(10.seconds)
            assertIs<SequenceTimeoutException>(lastResult().exceptionOrNull(), "the outer timeout is not swallowed")
            assertEquals(0, completed)
        }
    }

    @Test
    fun testForbidFailsTheGuardedBlockAndCleansUp() {
        var cleanedUp = false
        val runner = advancement.createRunner {
            step("first") { awaitEvent<TestEventA>() }
            forbid(TestEventC::class, { it.value == 1 }) {
                step("second") {
                    try {
                        awaitEvent<TestEventA>()
                    } finally {
                        cleanedUp = true
                    }
                }
            }
        }
        sequenceTest(runner) {
            emit(TestEventA())
            emit(TestEventC(0)) // does not match the guard
            emit(TestEventC(1))
            assertTrue(cleanedUp)
            assertIs<GuardViolationException>(lastResult().exceptionOrNull())
            assertEquals("second", finishedAttempts.last().first.failedStep?.key)

            emit(TestEventA())
            emit(TestEventA())
            assertEquals(1, completed)
            assertNoLeaks()
        }
    }

    @Test
    fun testAllOfCompletesInAnyOrder() {
        var results: Pair<Int, Int>? = null
        val runner = advancement.createRunner {
            val (a, b) = allOf {
                branch("a") { awaitEvent<TestEventA>().value } to branch("b") { awaitEvent<TestEventB>().value }
            }
            results = a.result to b.result
        }
        sequenceTest(runner) {
            emit(TestEventB(2))
            assertEquals(0, completed)
            emit(TestEventA(1))
            assertEquals(1, completed)
            assertEquals(1 to 2, results)
            assertNoLeaks()
        }
    }

    @Test
    fun testAllOfFailureCancelsSiblings() {
        var siblingCancelled: Throwable? = null
        val runner = advancement.createRunner {
            awaitEvent<TestEventC>()
            allOf {
                branch("a") { if (awaitEvent<TestEventA>().value == 0) fail("bad a") }
                branch("b") {
                    try {
                        awaitEvent<TestEventB>()
                    } catch (e: Throwable) {
                        siblingCancelled = e
                        throw e
                    }
                }
            }
        }
        sequenceTest(runner) {
            emit(TestEventC())
            emit(TestEventA(0))
            assertIs<BranchCancelledException>(siblingCancelled)
            assertIs<SequenceFailedException>(lastResult().exceptionOrNull())
            assertEquals("a", finishedAttempts.last().first.failedStep?.key)
            supervisor.stop()
            assertNoLeaks()
        }
    }

    @Test
    fun testRaceFirstBranchWinsAndLosersAreCancelled() {
        var loserCancelled = false
        var winner: String? = null
        val runner = advancement.createRunner {
            winner = race {
                branch("a") {
                    try {
                        awaitEvent<TestEventA>()
                        "a"
                    } finally {
                        loserCancelled = true
                    }
                }
                branch("b") { awaitEvent<TestEventB>(); "b" }
            }
        }
        sequenceTest(runner) {
            emit(TestEventB())
            assertEquals("b", winner)
            assertTrue(loserCancelled)
            assertEquals(1, completed)
            assertNoLeaks()
        }
    }

    @Test
    fun testRaceFailingBranchOnlyDropsOut() {
        val runner = advancement.createRunner {
            race {
                branch("a") { if (awaitEvent<TestEventA>().value == 0) fail() }
                branch("b") { awaitEvent<TestEventB>() }
            }
        }
        sequenceTest(runner) {
            emit(TestEventA(0)) // a drops out, b keeps waiting
            assertTrue(finishedAttempts.isEmpty())
            emit(TestEventB())
            assertEquals(1, completed)
        }
    }

    @Test
    fun testRaceFailsWhenEveryBranchFailed() {
        val runner = advancement.createRunner {
            awaitEvent<TestEventC>()
            race {
                branch { awaitEvent<TestEventA>(); fail("a") }
                branch { withTimeout(1.seconds) { awaitEvent<TestEventB>() } }
            }
        }
        sequenceTest(runner) {
            emit(TestEventC())
            emit(TestEventA())
            assertTrue(finishedAttempts.isEmpty())
            advance(2.seconds)
            assertIs<SequenceTimeoutException>(lastResult().exceptionOrNull())
            assertEquals(0, completed)
        }
    }

    @Test
    fun testTimeoutCancelsNestedBranches() {
        val cancelled = mutableListOf<String>()
        val runner = advancement.createRunner {
            awaitEvent<TestEventC>()
            withTimeout(5.seconds) {
                allOf {
                    branch { try { awaitEvent<TestEventA>() } finally { cancelled += "a" } }
                    branch { try { awaitEvent<TestEventB>() } finally { cancelled += "b" } }
                }
            }
        }
        sequenceTest(runner) {
            emit(TestEventC())
            emit(TestEventA())
            advance(6.seconds)
            assertEquals(listOf("a", "b"), cancelled)
            assertIs<SequenceTimeoutException>(lastResult().exceptionOrNull())
            supervisor.stop()
            assertNoLeaks()
        }
    }

    @Test
    fun testBranchesCompletingWithoutSuspending() {
        val runner = advancement.createRunner {
            awaitEvent<TestEventA>()
            val value = race {
                branch { 1 }
                branch { awaitEvent<TestEventB>(); 2 }
            }
            if (value != 1) fail()
            allOf {
                branch { }
                branch { }
            }
        }
        sequenceTest(runner) {
            emit(TestEventA())
            assertEquals(1, completed)
            assertNoLeaks()
        }
    }

    @Test
    fun testWithListenerCollectsInTheBackground() {
        var count = 0
        val runner = advancement.createRunner {
            awaitEvent<TestEventC>()
            withListener(TestEventA::class, { count++ }) {
                awaitEvent<TestEventB>()
            }
            if (count != 2) fail()
        }
        sequenceTest(runner) {
            emit(TestEventC())
            emit(TestEventA())
            emit(TestEventA())
            emit(TestEventB())
            emit(TestEventA()) // after the block, not counted
            assertEquals(2, count)
            assertEquals(1, completed)
        }
    }

    @Test
    fun testDelayAndAwaitCondition() {
        var flag = false
        val runner = advancement.createRunner {
            awaitEvent<TestEventA>()
            delay(2.seconds)
            awaitCondition(checkEvery = 1.seconds) { flag }
        }
        sequenceTest(runner) {
            emit(TestEventA())
            advance(5.seconds)
            assertEquals(0, completed)
            flag = true
            advance(1.seconds)
            assertEquals(1, completed)
            assertNoLeaks()
        }
    }

    @Test
    fun testStopRunsFinallyAndDoesNotRestart() {
        var stopped: Throwable? = null
        val runner = advancement.createRunner {
            try {
                awaitInfinity()
            } catch (e: Throwable) {
                stopped = e
                throw e
            }
        }
        sequenceTest(runner) {
            supervisor.stop()
            assertIs<SequenceStoppedException>(stopped)
            assertTrue(supervisor.attempts.isEmpty())
            assertNoLeaks()
        }
    }

    @Test
    fun testRunnerThatNeverWaitsIsDisabled() {
        var runs = 0
        val runner = advancement.createRunner {
            runs++
            fail()
        }
        sequenceTest(runner) {
            assertEquals(1, runs)
            assertTrue(supervisor.isDisabled)
            assertEquals(1, warnings.size)
        }
    }

    @Test
    fun testFirstActionWithoutWaitingDoesNotSpawnAttempts() {
        val runner = advancement.createRunner {
            awaitCondition { true }
            awaitEvent<TestEventA>()
            fail()
        }
        sequenceTest(runner) {
            assertEquals(1, supervisor.attempts.size)
            emit(TestEventA())
            // the failed attempt is replaced by exactly one new attempt
            assertEquals(1, supervisor.attempts.size)
            assertFalse(supervisor.isDisabled)
        }
    }

    @Test
    fun testUnexpectedExceptionsAreReported() {
        val runner = advancement.createRunner {
            awaitEvent<TestEventA>()
            error("bug")
        }
        sequenceTest(runner) {
            emit(TestEventA())
            assertEquals("bug", errors.single().message)
            assertFalse(supervisor.isDisabled)
        }
    }

    @Test
    fun testAttemptLimit() {
        val runner = advancement.createRunner {
            awaitEvent<TestEventA>()
            awaitInfinity()
        }
        sequenceTest(runner, maxAttempts = 3) {
            repeat(10) { emit(TestEventA()) }
            assertEquals(3, supervisor.attempts.size)
            assertEquals(1, warnings.size)
        }
    }
}
