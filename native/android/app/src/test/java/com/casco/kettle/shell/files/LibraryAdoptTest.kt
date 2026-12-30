package com.casco.kettle.shell.files

import android.os.Looper
import com.casco.kettle.domain.Library
import com.casco.kettle.shell.runner.NO_LOG
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** The runner's adopt: written off the main thread, and shown on it, where the screens' state is. */
@RunWith(RobolectricTestRunner::class)
class LibraryAdoptTest {
    @After
    fun clear() {
        LibraryAdopt.adoptTargetWeight = null
        LibraryAdopt.onLibraryWritten = null
    }

    @Test
    fun `hands the screens the written library on the main thread`() {
        val written = Stamped(Library(1, emptyList(), emptyList(), emptyList()), 1L)
        val writing = CountDownLatch(1)
        var shownOn: Looper? = null
        var shown: Stamped<Library>? = null
        LibraryAdopt.adoptTargetWeight = { _, _ -> written.also { writing.countDown() } }
        LibraryAdopt.onLibraryWritten = {
            shownOn = Looper.myLooper()
            shown = it
        }
        LibraryAdopt.adoptLoad("bench", 62.5, NO_LOG)
        assertTrue(writing.await(WAIT_SEC, TimeUnit.SECONDS))
        // Written, and the main thread hasn't run: nothing off it may have shown the library.
        Thread.sleep(SETTLE_MS)
        assertNull(shown)

        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(written, shown)
        assertEquals(Looper.getMainLooper(), shownOn)
    }

    private companion object {
        const val WAIT_SEC = 5L
        const val SETTLE_MS = 100L
    }
}
