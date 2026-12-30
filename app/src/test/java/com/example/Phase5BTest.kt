package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.engine.RecentFile
import com.example.engine.RecentFiles
import com.example.engine.RecentToolsStore
import com.example.ui.screens.HomeCategory
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.formatRecentMeta
import com.example.ui.screens.matchHomeSearch
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase5BTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        RecentFiles.clear(context)
        RecentToolsStore.clear(context)
    }

    @Test
    fun homeCategory_matchesRequiredNavigationOrder() {
        assertEquals(
            listOf("Create", "Edit", "All", "Convert", "Batch"),
            HomeCategory.entries.map { it.label }
        )
    }

    @Test
    fun recentToolsStore_deduplicatesCapsSanitizesAndPersists() {
        RecentToolsStore.record(context, "merge")
        RecentToolsStore.record(context, "scan")
        RecentToolsStore.record(context, "compress")
        RecentToolsStore.record(context, "   ") // ignored
        RecentToolsStore.record(context, "merge") // moves to front

        assertEquals(listOf("merge", "compress", "scan"), RecentToolsStore.list(context))

        // Cap at 6 items
        listOf("t1", "t2", "t3", "t4", "t5").forEach { RecentToolsStore.record(context, it) }
        val capped = RecentToolsStore.list(context)
        assertEquals(6, capped.size)
        assertEquals("t5", capped.first())

        // Corrupt blank lines ignored safely
        context.getSharedPreferences("pdfkit_recent_tools", Context.MODE_PRIVATE)
            .edit()
            .putString("routes", "\n  \nscan\n\nmerge\nscan\n")
            .commit()
        assertEquals(listOf("scan", "merge"), RecentToolsStore.list(context))

        RecentToolsStore.clear(context)
        assertTrue(RecentToolsStore.list(context).isEmpty())
    }

    @Test
    fun recentFiles_supportsLegacyRowsAndOptionalMetadata() {
        val prefs = context.getSharedPreferences("pdfkit_recent", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("items", "content://docs/legacy.pdf\tLegacy Report.pdf\t1700000000000\n")
            .commit()

        val legacy = RecentFiles.list(context)
        assertEquals(1, legacy.size)
        assertEquals("Legacy Report.pdf", legacy[0].name)
        assertEquals(-1L, legacy[0].sizeBytes)
        assertEquals(0, legacy[0].pageCount)

        // Update metadata cleanly
        RecentFiles.updateMeta(context, "content://docs/legacy.pdf", sizeBytes = 2048L, pageCount = 7, lastPage = 3)
        val enriched = RecentFiles.list(context).first()
        assertEquals(2048L, enriched.sizeBytes)
        assertEquals(7, enriched.pageCount)
        assertEquals(3, enriched.lastPage)

        // Re-adding without metadata preserves existing metadata
        RecentFiles.add(context, Uri.parse("content://docs/legacy.pdf"), "Legacy Report.pdf")
        val kept = RecentFiles.list(context).first()
        assertEquals(2048L, kept.sizeBytes)
        assertEquals(7, kept.pageCount)
        assertEquals(3, kept.lastPage)

        val formatted = formatRecentMeta(kept)
        assertTrue(formatted.contains("7 pages"))
        assertTrue(formatted.contains("p. 3"))
    }

    @Test
    fun matchHomeSearch_searchesBothToolsAndRecentDocuments() {
        val recents = listOf(
            RecentFile("content://docs/1", "Quarterly Merge Budget.pdf", 1L),
            RecentFile("content://docs/2", "Holiday Photos.pdf", 2L)
        )

        assertTrue(matchHomeSearch("   ", recents = recents).isEmpty)

        val dual = matchHomeSearch("merge", recents = recents)
        assertTrue(dual.tools.any { it.route == "merge" })
        assertEquals(1, dual.documents.size)
        assertEquals("Quarterly Merge Budget.pdf", dual.documents.first().name)

        val byCategory = matchHomeSearch("convert", recents = recents)
        assertTrue(byCategory.tools.isNotEmpty())
        assertTrue(byCategory.documents.isEmpty())

        val noMatch = matchHomeSearch("zzzz_no_such_item", recents = recents)
        assertTrue(noMatch.isEmpty)
        assertEquals(0, noMatch.totalCount)
    }

    @Test
    fun backupRules_excludeNewRecentToolsPrefs() {
        val backupXml = File("src/main/res/xml/backup_rules.xml").readText()
        val extractionXml = File("src/main/res/xml/data_extraction_rules.xml").readText()
        assertFalse(backupXml.contains("pdfkit_recent_tools"))
        assertFalse(extractionXml.contains("pdfkit_recent_tools"))
    }

    @Test
    fun homeScreen_headerControlsOrderAndExpandableUnifiedSearch() {
        RecentFiles.add(context, Uri.parse("content://docs/m1.pdf"), "Annual Merge Notes.pdf")

        composeRule.setContent {
            MyApplicationTheme {
                HomeScreen(onToolSelected = {}, onNavigate = {})
            }
        }

        // Brand title is Nexus (not PDF Toolkit)
        composeRule.onNodeWithText("Nexus").assertIsDisplayed()
        composeRule.onNodeWithText("PDF Toolkit").assertDoesNotExist()

        // Search input is collapsed initially
        composeRule.onNodeWithTag("home_search_input").assertDoesNotExist()

        // Theme button sits strictly left of Search button
        val themeBounds = composeRule.onNodeWithTag("theme_picker_button").getBoundsInRoot()
        val searchBounds = composeRule.onNodeWithTag("home_search_button").getBoundsInRoot()
        assertTrue(
            "Expected theme button left of search button ($themeBounds vs $searchBounds)",
            themeBounds.right <= searchBounds.left + androidx.compose.ui.unit.Dp(2f)
        )

        // All required nav tabs and hero/quick tags exist
        composeRule.onNodeWithTag("open_pdf_hero_card").assertExists()
        composeRule.onNodeWithTag("quick_scan_button").assertExists()
        composeRule.onNodeWithTag("quick_merge_button").assertExists()
        composeRule.onNodeWithTag("nav_tab_create").assertExists()
        composeRule.onNodeWithTag("nav_tab_organize").assertExists()
        composeRule.onNodeWithTag("nav_tab_all").assertExists()
        composeRule.onNodeWithTag("nav_tab_convert").assertExists()
        composeRule.onNodeWithTag("nav_tab_workflow").assertExists()

        // Tap Search to expand and match both tools & recent documents
        composeRule.onNodeWithTag("home_search_button").performClick()
        composeRule.onNodeWithTag("home_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("home_search_input").performTextInput("Merge")
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Tools").assertIsDisplayed()
        composeRule.onNodeWithText("Merge PDFs").assertIsDisplayed()
        composeRule.onNodeWithText("Recent documents").assertIsDisplayed()
        composeRule.onNodeWithText("Annual Merge Notes.pdf").assertIsDisplayed()
    }
}
