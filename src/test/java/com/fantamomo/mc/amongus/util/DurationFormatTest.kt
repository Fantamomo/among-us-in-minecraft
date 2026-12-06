package com.fantamomo.mc.amongus.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.microseconds
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

class DurationFormatTest {

    @Test
    fun zeroIsZeroSeconds() {
        assertEquals("0s", Duration.ZERO.toSmartString())
    }

    @Test
    fun subMillisecondDurationsAreShownAsZero() {
        assertEquals("0s", 500.microseconds.toSmartString())
    }

    @Test
    fun combinesUnitsFromLargestToSmallest() {
        assertEquals("1m 30s", 90.seconds.toSmartString())
        assertEquals("1d 2h 3m", (1.days + 2.hours + 3.minutes).toSmartString())
        assertEquals("1s 500ms", 1500.milliseconds.toSmartString())
    }

    @Test
    fun skipsZeroUnitsInTheMiddle() {
        assertEquals("1h 5s", (1.hours + 5.seconds).toSmartString())
    }

    @Test
    fun negativeDurationsGetAMinusSign() {
        assertEquals("-1m 30s", (-90).seconds.toSmartString())
    }

    @Test
    fun minUnitDropsSmallerUnits() {
        assertEquals("1s", 1500.milliseconds.toSmartString(DurationUnit.SECONDS))
        assertEquals("2m", (2.minutes + 59.seconds).toSmartString(DurationUnit.MINUTES))
    }

    @Test
    fun ticksAreTwentyPerWholeSecond() {
        assertEquals(0L, Duration.ZERO.ticks)
        assertEquals(60L, 3.seconds.ticks)
        assertEquals(1200L, 1.minutes.ticks)
        // partial seconds are truncated
        assertEquals(20L, 1999.milliseconds.ticks)
    }
}
