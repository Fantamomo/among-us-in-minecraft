package com.fantamomo.mc.amongus.advancement.progressive

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class VentBounceDetectorTest {
    private val a = Uuid.random()
    private val b = Uuid.random()
    private val c = Uuid.random()

    /** Same moment as in VentRatAdvancement: right after the 15th enter. */
    private fun VentBounceDetector.checkAt15th(visits: List<Pair<Uuid, Uuid>>): Boolean {
        visits.forEachIndexed { index, [enter, exit] ->
            onEnter(enter)
            if (index == visits.lastIndex) return isCheating()
            onExit(exit)
        }
        error("unreachable")
    }

    @Test
    fun sameVentFifteenTimesIsCheating() {
        assertTrue(VentBounceDetector().checkAt15th(List(15) { a to a }))
    }

    @Test
    fun travellingBetweenVentsIsFine() {
        val route = listOf(a to b, b to c, c to a)
        assertFalse(VentBounceDetector().checkAt15th(List(15) { route[it % 3] }))
    }

    @Test
    fun occasionalPeekingIsFine() {
        // travel, peek out of the vent once, travel on
        val pattern = listOf(a to b, b to b, b to c, c to a)
        assertFalse(VentBounceDetector().checkAt15th(List(15) { pattern[it % 4] }))
    }

    @Test
    fun mixingInRealVentsDoesNotHelp() {
        // 4 bounces, 1 real vent, repeated: streak never reaches 5, but total bounces do
        val pattern = listOf(a to a, a to a, a to a, a to a, a to b)
        assertTrue(VentBounceDetector().checkAt15th(List(15) { pattern[it % 5] }))
    }

    @Test
    fun clearResetsHistory() {
        val detector = VentBounceDetector()
        repeat(10) { detector.onEnter(a); detector.onExit(a) }
        detector.clear()
        detector.onEnter(a)
        assertFalse(detector.isCheating())
    }
}
