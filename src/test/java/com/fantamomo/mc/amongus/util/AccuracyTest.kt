package com.fantamomo.mc.amongus.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AccuracyTest {

    @Test
    fun angleBetweenKnownDirections() {
        val forward = toDirection(0f, 0f)
        assertEquals(0f, angleBetween(forward, forward), 0.01f)
        assertEquals(90f, angleBetween(forward, toDirection(90f, 0f)), 0.01f)
        assertEquals(180f, angleBetween(forward, toDirection(180f, 0f)), 0.01f)
        assertEquals(10f, angleBetween(forward, toDirection(10f, 0f)), 0.01f)
    }

    @Test
    fun perfectAimIsFullAccuracy() {
        assertEquals(1f, getAimAccuracy(37f, -12f, 37f, -12f, 0.5f), 0.0001f)
    }

    @Test
    fun oppositeDirectionIsZeroAccuracy() {
        assertEquals(0f, getAimAccuracy(0f, 0f, 180f, 0f, 1f))
    }

    @Test
    fun accuracyDecreasesWithError() {
        val values = listOf(0f, 1f, 2f, 4f, 5f).map { getAimAccuracy(it, 0f, 0f, 0f, 0f) }
        values.zipWithNext().forEach { [a, b] -> assertTrue(a > b, "not decreasing: $values") }
    }

    @Test
    fun largerRangeIsMoreForgiving() {
        // 10° off: outside the 6° window of range 0, inside the 66° window of range 1
        assertEquals(0f, getAimAccuracy(10f, 0f, 0f, 0f, 0f))
        assertTrue(getAimAccuracy(10f, 0f, 0f, 0f, 1f) > 0.9f)
    }

    @Test
    fun rangeIsClamped() {
        assertEquals(getAimAccuracy(20f, 0f, 0f, 0f, 1f), getAimAccuracy(20f, 0f, 0f, 0f, 5f))
        assertEquals(getAimAccuracy(3f, 0f, 0f, 0f, 0f), getAimAccuracy(3f, 0f, 0f, 0f, -5f))
    }

    @Test
    fun colorGoesFromRedOverYellowToGreen() {
        fun rgb(a: Float) = accuracyToColor(a).let { Triple(it.red, it.green, it.blue) }
        assertEquals(Triple(255, 0, 0), rgb(0f))
        assertEquals(Triple(255, 255, 0), rgb(0.5f))
        assertEquals(Triple(0, 255, 0), rgb(1f))
        assertEquals(rgb(0f), rgb(-1f))
        assertEquals(rgb(1f), rgb(2f))
    }
}
