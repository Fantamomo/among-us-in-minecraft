package com.fantamomo.mc.amongus.util

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class GameNameGeneratorTest {

    /** The shortest maxLength that [GameNameGenerator.generate] accepts. */
    private val shortest: Int = (1..50).first { length ->
        runCatching { GameNameGenerator.generate(maxLength = length) }.isSuccess
    }

    @Test
    fun namesAreAdjectiveAndNoun() {
        val random = Random(1)
        repeat(500) {
            val name = GameNameGenerator.generate(random = random)
            val words = name.split(' ')
            assertTrue(words.size >= 2, "unexpected name '$name'")
            assertTrue(words.all { w -> w.first().isUpperCase() }, "not capitalised: '$name'")
        }
    }

    @Test
    fun noRepetitiveNames() {
        val random = Random(2)
        repeat(2000) {
            val name = GameNameGenerator.generate(random = random)
            val adjective = name.substringBefore(' ')
            val nounWords = name.substringAfter(' ').split(' ')
            assertTrue(
                nounWords.none { it.startsWith(adjective, true) || adjective.startsWith(it, true) },
                "repetitive name '$name'"
            )
        }
    }

    @Test
    fun respectsMaxLength() {
        val random = Random(3)
        for (max in shortest..20) {
            repeat(50) {
                val name = GameNameGenerator.generate(maxLength = max, random = random)
                assertTrue(name.length <= max, "'$name' is longer than $max")
            }
        }
    }

    @Test
    fun tooShortMaxLengthIsRejected() {
        assertFailsWith<IllegalArgumentException> { GameNameGenerator.generate(maxLength = shortest - 1) }
    }

    @Test
    fun neverReturnsTakenNames() {
        val random = Random(4)
        val taken = mutableSetOf<String>()
        repeat(500) {
            val name = GameNameGenerator.generate(taken, random = random)
            assertTrue(taken.add(name), "'$name' was returned twice")
        }
    }

    @Test
    fun sameSeedGivesSameName() {
        assertEquals(
            GameNameGenerator.generate(random = Random(99)),
            GameNameGenerator.generate(random = Random(99))
        )
    }

    @Test
    fun exhaustingShortNamesThrows() {
        val taken = mutableSetOf<String>()
        assertFailsWith<IllegalStateException> {
            repeat(100_000) { taken += GameNameGenerator.generate(taken, maxLength = shortest) }
        }
        assertTrue(taken.isNotEmpty())
        assertTrue(taken.all { it.length <= shortest })
    }

    @Test
    fun fallsBackToNumericSuffixWhenEverythingIsTaken() {
        val max = shortest + 2
        val taken = mutableSetOf<String>()
        // take every base name with at most `max` characters
        while (true) {
            val name = GameNameGenerator.generate(taken, maxLength = max)
            if (name.last().isDigit()) {
                assertTrue(name.endsWith(" 2"), "unexpected suffix in '$name'")
                assertTrue(name.removeSuffix(" 2") in taken)
                assertTrue(name.length <= max)
                break
            }
            taken += name
        }
        assertNotEquals(0, taken.size)
    }
}
