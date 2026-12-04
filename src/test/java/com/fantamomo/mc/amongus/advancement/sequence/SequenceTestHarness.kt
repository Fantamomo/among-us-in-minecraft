package com.fantamomo.mc.amongus.advancement.sequence

import com.fantamomo.mc.amongus.advancement.*
import com.fantamomo.mc.amongus.events.AmongUsEvent
import com.fantamomo.mc.amongus.player.HumanAmongUsPlayer
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** Test events, the real ones need a running game. */
data class TestEventA(val value: Int = 0) : AmongUsEvent
data class TestEventB(val value: Int = 0) : AmongUsEvent
data class TestEventC(val value: Int = 0) : AmongUsEvent

/**
 * A [SequenceHost] with an in-memory event bus and a virtual clock, used to run sequences in tests.
 *
 * ```
 * sequenceTest(runner) {
 *     emit(TestEventA())
 *     advance(5.seconds)
 *     assertTrue(completed)
 * }
 * ```
 */
@OptIn(ExperimentalAdvancementApi::class)
internal class SequenceTestHarness(runner: AdvancementSequenceRunner, maxAttempts: Int = SequenceSupervisor.DEFAULT_MAX_ATTEMPTS) :
    SequenceHost, SequenceSupervisor.Listener {

    override val player: HumanAmongUsPlayer
        get() = error("There is no player in sequence tests")

    private class Timer(var at: Duration, val period: Duration?, val action: () -> Unit) {
        var cancelled = false
    }

    private val listeners = mutableMapOf<Class<*>, MutableList<(AmongUsEvent) -> Unit>>()
    private val timers = mutableListOf<Timer>()

    var now: Duration = Duration.ZERO
        private set

    var completed = 0
        private set
    val finishedAttempts = mutableListOf<Pair<AdvancementSequence, Result<Unit>>>()
    val errors = mutableListOf<Throwable>()
    val warnings = mutableListOf<String>()

    val supervisor = SequenceSupervisor(runner, this, this, maxAttempts)

    /** Number of registered event listeners, to check that nothing leaks. */
    val listenerCount: Int get() = listeners.values.sumOf { it.size }

    /** Number of active timers, to check that nothing leaks. */
    val timerCount: Int get() = timers.count { !it.cancelled }

    override fun <E : AmongUsEvent> listen(type: Class<E>, handler: (E) -> Unit): Registration {
        @Suppress("UNCHECKED_CAST")
        val wrapped = handler as (AmongUsEvent) -> Unit
        listeners.getOrPut(type) { mutableListOf() }.add(wrapped)
        return Registration { listeners[type]?.remove(wrapped) }
    }

    override fun schedule(delay: Duration, action: () -> Unit): Registration = addTimer(delay, null, action)

    override fun repeat(period: Duration, action: () -> Unit): Registration = addTimer(period, period, action)

    private fun addTimer(delay: Duration, period: Duration?, action: () -> Unit): Registration {
        val timer = Timer(now + delay.coerceAtLeast(1.milliseconds), period, action)
        timers += timer
        return Registration { timer.cancelled = true }
    }

    /** Delivers [event] like the event manager does (exact class, copy of the listener list). */
    fun emit(event: AmongUsEvent) {
        listeners[event::class.java]?.toList()?.forEach { it(event) }
    }

    /** Moves the virtual clock forward and runs all timers that are due, in order. */
    fun advance(duration: Duration) {
        val target = now + duration
        while (true) {
            timers.removeAll { it.cancelled }
            val next = timers.filter { it.at <= target }.minByOrNull { it.at } ?: break
            now = next.at
            if (next.period != null) next.at += next.period else timers -= next
            next.action()
        }
        now = target
    }

    override fun onAttemptFinished(sequence: AdvancementSequence, result: Result<Unit>) {
        finishedAttempts += sequence to result
    }

    override fun onError(sequence: AdvancementSequence, exception: Throwable) {
        errors += exception
    }

    override fun onCompleted(sequence: AdvancementSequence) {
        completed++
    }

    override fun onWarning(reason: String) {
        warnings += reason
    }
}

@OptIn(ExperimentalAdvancementApi::class)
internal fun sequenceTest(
    runner: AdvancementSequenceRunner,
    maxAttempts: Int = SequenceSupervisor.DEFAULT_MAX_ATTEMPTS,
    block: SequenceTestHarness.() -> Unit
) = SequenceTestHarness(runner, maxAttempts).apply {
    supervisor.start()
    block()
}
