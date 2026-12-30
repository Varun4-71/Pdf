package com.example.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMerge
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.engine.RecentFile
import com.example.model.PdfTool
import com.example.ui.theme.LocalAppPalette

/**
 * Bottom navigation categories in Nexus order: Create → Edit → All → Convert → Batch.
 * Enum names preserve existing nav_tab_<name> test tags.
 */
internal enum class HomeCategory(
    val label: String,
    val sectionTitle: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    CREATE("Create", "Create", Icons.Rounded.AddCircle, Icons.Outlined.AddCircleOutline),
    ORGANIZE("Edit", "Edit pages", Icons.Rounded.Edit, Icons.Outlined.Edit),
    ALL("All", "All tools", Icons.Rounded.GridView, Icons.Outlined.GridView),
    CONVERT("Convert", "Convert & optimize", Icons.Rounded.SwapHoriz, Icons.Outlined.SwapHoriz),
    WORKFLOW("Batch", "Batch & search", Icons.Rounded.Layers, Icons.Outlined.Layers)
}

internal enum class TileTone {
    PRIMARY, SUCCESS, INDIGO, WARNING, PDF_RED, TEAL, VIOLET
}

@Composable
internal fun tileToneColors(tone: TileTone): Pair<Color, Color> {
    val p = LocalAppPalette.current
    return when (tone) {
        TileTone.PRIMARY -> p.primaryBlue to p.primaryBlueSoft
        TileTone.SUCCESS -> p.successGreen to p.successSoft
        TileTone.INDIGO -> p.indigoAccent to p.indigoSoft
        TileTone.WARNING -> p.warningAmber to p.warningSoft
        TileTone.PDF_RED -> p.pdfRed to p.pdfRedSoft
        TileTone.TEAL -> p.tealAccent to p.tealSoft
        TileTone.VIOLET -> p.violetAccent to p.violetSoft
    }
}

@Immutable
internal data class HomeTile(
    val route: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val tone: TileTone,
    val category: HomeCategory,
    val legacyTool: PdfTool? = null
)

@Immutable
internal data class TilePair(
    val key: String,
    val first: HomeTile,
    val second: HomeTile?
)

@Immutable
internal data class HomeSearchResults(
    val tools: List<HomeTile>,
    val documents: List<RecentFile>
) {
    val totalCount: Int get() = tools.size + documents.size
    val isEmpty: Boolean get() = tools.isEmpty() && documents.isEmpty()
}

internal val allHomeTiles: List<HomeTile> = listOf(
    // Create
    HomeTile("create_files", "Create from files", "Word, Excel, PowerPoint, text", Icons.Rounded.Description, TileTone.PRIMARY, HomeCategory.CREATE),
    HomeTile("scan", "Scan to PDF", "Camera or gallery pages", Icons.Rounded.DocumentScanner, TileTone.SUCCESS, HomeCategory.CREATE),
    HomeTile("text_pdf", "Text to PDF", "Write, paste, or import text", Icons.Rounded.TextFields, TileTone.INDIGO, HomeCategory.CREATE),
    HomeTile("blank_pdf", "Blank PDF", "Notes, tables & graphs", Icons.Rounded.NoteAdd, TileTone.WARNING, HomeCategory.CREATE),

    // Edit pages
    HomeTile("organizer", "Organize pages", "Reorder, rotate, delete, insert", Icons.Rounded.GridView, TileTone.INDIGO, HomeCategory.ORGANIZE),
    HomeTile("page_tools/crop", "Crop & resize", "Trim margins or paper size", Icons.Rounded.Crop, TileTone.PRIMARY, HomeCategory.ORGANIZE),
    HomeTile("page_tools/split", "Split & extract", "Separate into parts or pages", Icons.AutoMirrored.Rounded.CallSplit, TileTone.TEAL, HomeCategory.ORGANIZE),
    HomeTile("page_tools/replace", "Replace pages", "Swap pages from another PDF", Icons.Rounded.SwapVert, TileTone.WARNING, HomeCategory.ORGANIZE),
    HomeTile("page_tools/watermark", "Watermark", "Text or logo on every page", Icons.Rounded.Layers, TileTone.VIOLET, HomeCategory.ORGANIZE),
    HomeTile("page_tools/headerfooter", "Headers & footers", "Numbers, dates, and titles", Icons.Rounded.FormatListNumbered, TileTone.INDIGO, HomeCategory.ORGANIZE),
    HomeTile("page_tools/transitions", "Slide transitions", "For presentation PDFs", Icons.Rounded.Slideshow, TileTone.TEAL, HomeCategory.ORGANIZE),
    HomeTile("page_tools/background", "Page background", "Color or photo behind pages", Icons.Rounded.Wallpaper, TileTone.WARNING, HomeCategory.ORGANIZE),

    // Convert & Optimize
    HomeTile(PdfTool.MERGE.id, "Merge PDFs", "Combine multiple documents", Icons.AutoMirrored.Rounded.CallMerge, TileTone.PRIMARY, HomeCategory.CONVERT, PdfTool.MERGE),
    HomeTile(PdfTool.COMPRESS.id, "Compress PDF", "Reduce file size", Icons.Rounded.Compress, TileTone.SUCCESS, HomeCategory.CONVERT, PdfTool.COMPRESS),
    HomeTile(PdfTool.IMAGES_TO_PDF.id, "Images to PDF", "Turn JPG & PNG into PDF", Icons.Rounded.PhotoLibrary, TileTone.PDF_RED, HomeCategory.CONVERT, PdfTool.IMAGES_TO_PDF),
    HomeTile(PdfTool.PDF_TO_IMAGES.id, "PDF to Images", "Export pages as images", Icons.Rounded.Image, TileTone.TEAL, HomeCategory.CONVERT, PdfTool.PDF_TO_IMAGES),
    HomeTile(PdfTool.EDIT_METADATA.id, "Edit metadata", "Title, author, keywords", Icons.Rounded.EditNote, TileTone.WARNING, HomeCategory.CONVERT, PdfTool.EDIT_METADATA),
    HomeTile(PdfTool.ADD_PAGE_NUMBERS.id, "Page numbers", "Stamp page numbers", Icons.Rounded.AutoAwesomeMosaic, TileTone.VIOLET, HomeCategory.CONVERT, PdfTool.ADD_PAGE_NUMBERS),

    // Batch & Search
    HomeTile("batch", "Batch tasks", "Process many files at once", Icons.Rounded.Speed, TileTone.VIOLET, HomeCategory.WORKFLOW),
    HomeTile("search_pdfs", "Search PDFs", "Find text across documents", Icons.Rounded.Search, TileTone.PRIMARY, HomeCategory.WORKFLOW)
)

internal val homeTilesByRoute: Map<String, HomeTile> = allHomeTiles.associateBy { it.route }

internal val orderedCategories = listOf(
    HomeCategory.CREATE,
    HomeCategory.ORGANIZE,
    HomeCategory.CONVERT,
    HomeCategory.WORKFLOW
)

internal val pairsByCategory: Map<HomeCategory, List<TilePair>> = orderedCategories.associateWith { cat ->
    allHomeTiles
        .filter { it.category == cat }
        .chunked(2)
        .map { pair ->
            TilePair(
                key = "${cat.name}_${pair[0].route}",
                first = pair[0],
                second = pair.getOrNull(1)
            )
        }
}

/**
 * Matches both Nexus tools (title, description, category) and recent documents (filename).
 */
internal fun matchHomeSearch(
    query: String,
    tiles: List<HomeTile> = allHomeTiles,
    recents: List<RecentFile> = emptyList()
): HomeSearchResults {
    val q = query.trim()
    if (q.isEmpty()) return HomeSearchResults(emptyList(), emptyList())
    val matchedTools = tiles.filter { tile ->
        tile.title.contains(q, ignoreCase = true) ||
            tile.description.contains(q, ignoreCase = true) ||
            tile.category.label.contains(q, ignoreCase = true) ||
            tile.category.sectionTitle.contains(q, ignoreCase = true)
    }
    val matchedDocs = recents.filter { doc ->
        doc.name.contains(q, ignoreCase = true)
    }
    return HomeSearchResults(tools = matchedTools, documents = matchedDocs)
}
