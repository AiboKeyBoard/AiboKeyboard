package com.aibokey.keyboard.keyboard.suggest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchDecoderTest {

    private val keys = arrayOf("dont", "dent", "dint", "so", "hello", "help", "this", "the", "tea")

    private fun best(typed: String, taps: List<Tap> = QwertyGeometry.taps(typed)): String? =
        TouchDecoder(keys).search(taps, maxCost = 6.0).firstOrNull()?.let { keys[it.entry] }

    private fun cost(typed: String, key: String, taps: List<Tap> = QwertyGeometry.taps(typed)): Double? =
        TouchDecoder(keys).search(taps, maxCost = 20.0, limit = 100).firstOrNull { keys[it.entry] == key }?.cost

    @Test
    fun `neighbouring keys are cheap, far keys are not`() {
        // k, i and p are all next to o.
        assertTrue(cost("dknt", "dont")!! < 2.5)
        assertTrue(cost("dpnt", "dont")!! < 2.5)
        assertTrue(cost("dint", "dont")!! < 2.5)
        // z is far from o.
        assertTrue(cost("dznt", "dont")!! > 5.0)
    }

    @Test
    fun `real touch positions matter`() {
        // A tap on k that landed at the top-right edge (towards o) is a better match for o than a centred one.
        val centred = cost("dknt", "dont")!!
        val towardsO = listOf(
            QwertyGeometry.tap('d'), QwertyGeometry.tap('k', 0.45f, -0.45f), QwertyGeometry.tap('n'), QwertyGeometry.tap('t'),
        )
        assertTrue(cost("dknt", "dont", towardsO)!! < centred)
    }

    @Test
    fun `missing doubled letters, repeated taps and swaps`() {
        assertTrue("helo → hello", cost("helo", "hello")!! < 1.0)
        assertTrue("sooo → so", cost("sooo", "so")!! < 1.0)
        assertTrue("thsi → this", cost("thsi", "this")!! < 2.0)
        assertEquals("so", best("sooooo"))
    }

    @Test
    fun `exact keys cost nothing`() {
        assertEquals(0.0, cost("tea", "tea")!!, 1e-9)
        assertNull(TouchDecoder(keys).search(emptyList(), 5.0).firstOrNull())
    }
}
