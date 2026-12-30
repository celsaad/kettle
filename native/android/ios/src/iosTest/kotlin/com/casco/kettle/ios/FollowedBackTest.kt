package com.casco.kettle.ios

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals

/** A swipe as the shell hears it: how far it went, then gone back or not. */
class FollowedBackTest {
    private val heard = mutableListOf<String>()
    private val back =
        FollowedBack(CoroutineScope(Dispatchers.Unconfined)) { progress ->
            try {
                progress.collect { heard += "$it" }
                heard += "back"
            } catch (cancelled: CancellationException) {
                heard += "cancelled"
                throw cancelled
            }
        }

    @Test
    fun `a swipe let go past the middle goes back after what it showed`() {
        back.follow(0.25f)
        back.follow(0.75f)
        back.complete()

        assertEquals(listOf("0.25", "0.75", "back"), heard)
    }

    @Test
    fun `a swipe taken back never goes back and the next one is its own`() {
        back.follow(0.25f)
        back.cancel()
        back.follow(0.5f)
        back.complete()

        assertEquals(listOf("0.25", "cancelled", "0.5", "back"), heard)
    }

    @Test
    fun `a tap goes back with nothing to follow`() {
        back.complete()

        assertEquals(listOf("back"), heard)
    }

    @Test
    fun `a swipe past the far edge stops at it`() {
        back.follow(1.4f)
        back.complete()

        assertEquals(listOf("1.0", "back"), heard)
    }
}
