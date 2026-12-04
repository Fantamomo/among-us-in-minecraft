package com.fantamomo.mc.amongus.util

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CollectionsTest {
    private val source = (1..10).toList()

    @Test
    fun distinctReturnsRequestedCountWithoutDuplicates() {
        repeat(50) { seed ->
            val result = source.randomListDistinct(4, Random(seed))
            assertEquals(4, result.size)
            assertEquals(4, result.toSet().size)
            assertTrue(source.containsAll(result))
        }
    }

    @Test
    fun distinctWithCountAtLeastSizeReturnsEverything() {
        assertEquals(source, source.randomListDistinct(10))
        assertEquals(source, source.randomListDistinct(99))
    }

    @Test
    fun distinctDoesNotMutateTheSource() {
        val list = source.toMutableList()
        list.randomListDistinct(5, Random(1))
        assertEquals(source, list)
    }

    @Test
    fun distinctCanPickEveryElement() {
        val seen = (0 until 200).flatMap { source.randomListDistinct(1, Random(it)) }.toSet()
        assertEquals(source.toSet(), seen)
    }

    @Test
    fun withDuplicatesReturnsRequestedCount() {
        val result = listOf("a", "b").randomListWithDuplicates(20, Random(3))
        assertEquals(20, result.size)
        assertTrue(result.all { it == "a" || it == "b" })
    }

    @Test
    fun emptyAndZeroCountsReturnEmptyLists() {
        assertEquals(emptyList(), emptyList<Int>().randomListWithDuplicates(5))
        assertEquals(emptyList(), source.randomListWithDuplicates(0))
        assertEquals(emptyList(), source.randomListDistinct(0))
    }

    @Test
    fun negativeCountsAreRejected() {
        assertFailsWith<IllegalArgumentException> { source.randomListDistinct(-1) }
        assertFailsWith<IllegalArgumentException> { source.randomListWithDuplicates(-1) }
    }

    @Test
    fun zeroWeightIsNeverChosen() {
        val weights = mapOf("never" to 0.0, "always" to 1.0)
        val random = Random(42)
        repeat(1000) { assertEquals("always", weights.randomWithWeights(random)) }
    }

    @Test
    fun weightsAreRoughlyProportional() {
        val weights = mapOf("a" to 1.0, "b" to 3.0)
        val random = Random(7)
        val counts = List(10_000) { weights.randomWithWeights(random) }.groupingBy { it }.eachCount()
        val ratio = counts.getValue("b").toDouble() / counts.getValue("a")
        assertTrue(ratio in 2.6..3.4, "expected ~3:1, got $counts")
    }
}
