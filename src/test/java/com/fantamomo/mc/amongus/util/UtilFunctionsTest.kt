package com.fantamomo.mc.amongus.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class UtilFunctionsTest {

    @Test
    fun applyIfRunsBlockOnlyWhenTrue() {
        assertEquals(10, 5.applyIf(true) { this * 2 })
        assertEquals(5, 5.applyIf(false) { this * 2 })
    }

    @Test
    fun applyUnlessRunsBlockOnlyWhenFalse() {
        assertEquals("x", "a".applyUnless(false) { "x" })
        assertEquals("a", "a".applyUnless(true) { "x" })
    }

    @Test
    fun catchWrapsResultAndExceptions() {
        assertEquals(3, "abc".catch { length }.getOrThrow())
        val failure = "abc".catch { toInt() }
        assertTrue(failure.isFailure)
        assertIs<NumberFormatException>(failure.exceptionOrNull())
    }

    @Test
    fun classExistsChecksTheClasspath() {
        assertTrue(classExists("kotlin.Unit"))
        assertFalse(classExists("com.fantamomo.does.not.Exist"))
    }
}
