package com.example

import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.example.engine.BookmarkStore
import com.example.ui.screens.HomeCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase5ETest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun confirmationAndStatusStrings_arePresentAndNonBlank() {
        val ids = listOf(
            R.string.confirm_remove_recent_title,
            R.string.confirm_remove_recent_body,
            R.string.confirm_delete_pages_title,
            R.string.confirm_delete_pages_body,
            R.string.confirm_cancel_batch_title,
            R.string.confirm_cancel_batch_body,
            R.string.confirm_remove_bookmark_title,
            R.string.confirm_remove_bookmark_body,
            R.string.action_cancel,
            R.string.action_delete,
            R.string.action_stop,
            R.string.batch_status_done,
            R.string.batch_status_failed,
            R.string.batch_status_cancelled,
            R.string.batch_status_running,
            R.string.batch_status_queued
        )
        for (id in ids) {
            assertTrue("String resource $id should be non-blank", context.getString(id).isNotBlank())
        }
    }

    @Test
    fun animatorDurationScale_zeroSignalsReducedMotion() {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        val reduced = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
        assertTrue(reduced)

        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        val normal = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
        assertFalse(normal)
    }

    @Test
    fun homeCategories_preserveOrderForBottomBarAndNavigationRail() {
        assertEquals(
            listOf(
                HomeCategory.CREATE,
                HomeCategory.ORGANIZE,
                HomeCategory.ALL,
                HomeCategory.CONVERT,
                HomeCategory.WORKFLOW
            ),
            HomeCategory.entries.toList()
        )
    }

    @Test
    fun bookmarkStore_supportsAddAndConfirmedRemoval() {
        val uri = "content://com.example.test/phase5e_sample.pdf"
        assertTrue(BookmarkStore.get(context, uri).isEmpty())

        val added = BookmarkStore.toggle(context, uri, 4)
        assertTrue(added)
        assertEquals(listOf(4), BookmarkStore.get(context, uri))

        val removed = BookmarkStore.toggle(context, uri, 4)
        assertFalse(removed)
        assertTrue(BookmarkStore.get(context, uri).isEmpty())
    }
}
