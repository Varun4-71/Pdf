package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.engine.BookmarkStore
import com.example.engine.RecentFiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase4PrivacyTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        RecentFiles.clear(context)
        BookmarkStore.clear(context)
    }

    @Test
    fun bookmarkStore_usesCollisionResistantSha256KeysAndMigratesLegacy() {
        // "Aa" and "BB" share the exact same 32-bit Java hashCode (2112)
        assertEquals("Aa".hashCode(), "BB".hashCode())
        val k1 = BookmarkStore.keyFor("Aa")
        val k2 = BookmarkStore.keyFor("BB")
        assertTrue(k1.startsWith("b2_") && k1.length == 35)
        assertNotEquals(k1, k2)

        assertTrue(BookmarkStore.toggle(context, "Aa", 2))
        assertEquals(listOf(2), BookmarkStore.get(context, "Aa"))
        assertTrue(BookmarkStore.get(context, "BB").isEmpty())

        // Legacy key read + migration on toggle
        val legacyDoc = "content://docs/legacy.pdf"
        val legacyKey = "b_" + Integer.toHexString(legacyDoc.hashCode())
        val prefs = context.getSharedPreferences("pdfkit_bookmarks", Context.MODE_PRIVATE)
        prefs.edit().putString(legacyKey, "1,5").apply()

        assertEquals(listOf(1, 5), BookmarkStore.get(context, legacyDoc))
        assertTrue(BookmarkStore.toggle(context, legacyDoc, 8))
        assertEquals(listOf(1, 5, 8), BookmarkStore.get(context, legacyDoc))
        assertFalse(prefs.contains(legacyKey))
        assertTrue(prefs.contains(BookmarkStore.keyFor(legacyDoc)))

        BookmarkStore.remove(context, legacyDoc)
        assertTrue(BookmarkStore.get(context, legacyDoc).isEmpty())

        BookmarkStore.clear(context)
        assertTrue(BookmarkStore.get(context, "Aa").isEmpty())
    }

    @Test
    fun recentFiles_sanitizesDelimitersCapsAndClears() {
        RecentFiles.add(context, Uri.parse("content://docs/a.pdf"), "My\tDoc\r\nName.pdf")
        val first = RecentFiles.list(context)
        assertEquals(1, first.size)
        assertFalse(first[0].name.contains('\t'))
        assertFalse(first[0].name.contains('\r'))
        assertFalse(first[0].name.contains('\n'))

        for (i in 0..15) {
            RecentFiles.add(context, Uri.parse("content://docs/$i.pdf"), "doc_$i.pdf")
        }
        assertEquals(12, RecentFiles.list(context).size)

        RecentFiles.remove(context, "content://docs/15.pdf")
        assertTrue(RecentFiles.list(context).none { it.uri == "content://docs/15.pdf" })

        RecentFiles.clear(context)
        assertTrue(RecentFiles.list(context).isEmpty())
    }

    @Test
    fun backupAndFileProviderXmls_excludeSensitiveDataAndRestrictCachePath() {
        val resXmlDir = File("src/main/res/xml")
        val commentRegex = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
        val backupXml = File(resXmlDir, "backup_rules.xml").readText().replace(commentRegex, "")
        val extractionXml = File(resXmlDir, "data_extraction_rules.xml").readText().replace(commentRegex, "")
        val filePathsXml = File(resXmlDir, "file_paths.xml").readText().replace(commentRegex, "")

        // Strict allowlist: only pdfkit_theme.xml is included; all other prefs/files/dbs are excluded by default
        assertTrue(backupXml.contains("""<include domain="sharedpref" path="pdfkit_theme.xml""""))
        assertFalse(backupXml.contains("<exclude"))
        assertFalse(backupXml.contains("""path=".""""))
        assertEquals(1, Regex("<include\\b").findAll(backupXml).count())

        assertTrue(extractionXml.contains("""disableIfNoEncryptionCapabilities="true""""))
        assertTrue(extractionXml.contains("<cloud-backup"))
        assertTrue(extractionXml.contains("<device-transfer>"))
        assertFalse(extractionXml.contains("<exclude"))
        assertFalse(extractionXml.contains("""path=".""""))
        assertEquals(2, Regex("""<include domain="sharedpref" path="pdfkit_theme\.xml"""").findAll(extractionXml).count())
        assertEquals(2, Regex("<include\\b").findAll(extractionXml).count())

        assertTrue(filePathsXml.contains("""path="pdf_toolkit/""""))
        assertFalse(filePathsXml.contains("""path=".""""))
    }
}
