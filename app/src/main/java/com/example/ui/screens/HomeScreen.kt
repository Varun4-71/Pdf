package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.automirrored.rounded.CallMerge
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.PdfEngine
import com.example.engine.RecentFile
import com.example.engine.RecentFiles
import com.example.engine.ThemeStore
import com.example.engine.ViewerLaunch
import com.example.model.PdfTool
import com.example.ui.components.ThemePickerSheet
import com.example.ui.components.ThumbCache
import kotlin.math.abs
import com.example.ui.theme.AppBackground
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.LocalAppPalette
import com.example.ui.theme.OnPrimary
import com.example.ui.theme.PdfRed
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueSoft
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessSoft
import com.example.ui.theme.SurfaceSubtle
import com.example.ui.theme.SurfaceWhite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Reusable shapes to avoid per-frame allocations during fast scrolling
private val HeroShape = RoundedCornerShape(18.dp)
private val CardShape = RoundedCornerShape(16.dp)
private val SearchShape = RoundedCornerShape(14.dp)
private val ThumbCardShape = RoundedCornerShape(14.dp)
private val ThumbInnerShape = RoundedCornerShape(9.dp)
private val IconBoxShape = RoundedCornerShape(11.dp)
private val HeroIconShape = RoundedCornerShape(13.dp)
private val ClearChipShape = RoundedCornerShape(8.dp)

private enum class HomeCategory(
    val label: String,
    val sectionTitle: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    ALL("All", "All tools", Icons.Rounded.GridView, Icons.Outlined.GridView),
    CREATE("Create", "Create", Icons.Rounded.AddCircle, Icons.Outlined.AddCircleOutline),
    ORGANIZE("Edit", "Edit pages", Icons.Rounded.Edit, Icons.Outlined.Edit),
    CONVERT("Convert", "Convert & optimize", Icons.Rounded.SwapHoriz, Icons.Outlined.SwapHoriz),
    WORKFLOW("Batch", "Batch & search", Icons.Rounded.Layers, Icons.Outlined.Layers)
}

private enum class TileTone {
    PRIMARY, SUCCESS, INDIGO, WARNING, PDF_RED, TEAL, VIOLET
}

@Composable
private fun tileToneColors(tone: TileTone): Pair<Color, Color> {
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
private data class HomeTile(
    val route: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val tone: TileTone,
    val category: HomeCategory,
    val legacyTool: PdfTool? = null
)

@Immutable
private data class TilePair(
    val key: String,
    val first: HomeTile,
    val second: HomeTile?
)

private val allHomeTiles: List<HomeTile> = listOf(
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

private val orderedCategories = listOf(
    HomeCategory.CREATE,
    HomeCategory.ORGANIZE,
    HomeCategory.CONVERT,
    HomeCategory.WORKFLOW
)

// Pre-chunked once at class init so zero list allocations happen during scrolling
private val pairsByCategory: Map<HomeCategory, List<TilePair>> = orderedCategories.associateWith { cat ->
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

@Composable
fun HomeScreen(
    onToolSelected: (PdfTool) -> Unit = {},
    onNavigate: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf(HomeCategory.ALL) }
    var showThemeSheet by remember { mutableStateOf(false) }
    val themeSettings by ThemeStore.settings.collectAsState()

    // Load recent files off the main composition pass
    val recents by produceState<List<RecentFile>>(initialValue = emptyList()) {
        value = withContext(Dispatchers.IO) { RecentFiles.list(context) }
    }

    val openPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            ViewerLaunch.open(uri)
            onNavigate("viewer")
        }
    }

    val openTile = remember(onToolSelected, onNavigate) {
        { tile: HomeTile ->
            val legacy = tile.legacyTool
            if (legacy != null) onToolSelected(legacy) else onNavigate(tile.route)
        }
    }

    // Jump cleanly to the top when switching bottom tabs
    LaunchedEffect(selectedCategory) {
        listState.scrollToItem(0)
    }

    val trimmedQuery by remember {
        derivedStateOf { searchQuery.trim() }
    }
    val isSearching by remember {
        derivedStateOf { trimmedQuery.isNotEmpty() }
    }
    val searchResults by remember {
        derivedStateOf {
            val q = trimmedQuery
            if (q.isEmpty()) emptyList()
            else allHomeTiles.filter { tile ->
                tile.title.contains(q, ignoreCase = true) ||
                    tile.description.contains(q, ignoreCase = true)
            }
        }
    }

    Scaffold(
        containerColor = AppBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            HomeBottomBar(
                selected = selectedCategory,
                onSelect = { category ->
                    if (searchQuery.isNotEmpty()) searchQuery = ""
                    selectedCategory = category
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Clean typographic header with theme switcher button
                item(key = "home_header", contentType = "header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (selectedCategory == HomeCategory.ALL || isSearching) {
                                "PDF Toolkit"
                            } else {
                                selectedCategory.sectionTitle
                            },
                            style = MaterialTheme.typography.headlineMedium.copy(
                                color = InkPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 26.sp,
                                letterSpacing = (-0.5).sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 2.dp, vertical = 2.dp)
                        )
                                IconButton(
                                    onClick = { showThemeSheet = true },
                                    modifier = Modifier.testTag("theme_picker_button")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(SurfaceWhite)
                                            .border(1.dp, BorderSubtle, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Palette,
                                            contentDescription = "Choose theme",
                                            tint = PrimaryBlue,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                    }
                }

                // Clean instant tool search
                item(key = "search_bar", contentType = "search") {
                    ToolSearchBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        onClear = { searchQuery = "" }
                    )
                }

                if (isSearching) {
                    item(key = "search_header", contentType = "section_header") {
                        SectionHeader(
                            title = "Results",
                            count = "${searchResults.size}"
                        )
                    }
                    if (searchResults.isEmpty()) {
                        item(key = "search_empty", contentType = "empty") {
                            EmptySearchState(
                                query = trimmedQuery,
                                onClear = { searchQuery = "" }
                            )
                        }
                    } else {
                        items(
                            items = searchResults,
                            key = { "search_${it.route}" },
                            contentType = { "search_row" }
                        ) { tile ->
                            SearchResultCard(
                                tile = tile,
                                onClick = { openTile(tile) }
                            )
                        }
                    }
                } else if (selectedCategory == HomeCategory.ALL) {
                    // Primary document action right at the top
                    item(key = "open_hero", contentType = "hero") {
                        OpenPdfHeroCard(
                            onClick = { openPdf.launch(arrayOf("application/pdf")) }
                        )
                    }

                    // Balanced quick shortcuts
                    item(key = "quick_actions", contentType = "quick_row") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            QuickActionButton(
                                title = "Scan",
                                subtitle = "Camera to PDF",
                                icon = Icons.Rounded.DocumentScanner,
                                iconTint = SuccessGreen,
                                iconBg = SuccessSoft,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_scan_button"),
                                onClick = { onNavigate("scan") }
                            )
                            QuickActionButton(
                                title = "Merge",
                                subtitle = "Combine PDFs",
                                icon = Icons.AutoMirrored.Rounded.CallMerge,
                                iconTint = PrimaryBlue,
                                iconBg = PrimaryBlueSoft,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_merge_button"),
                                onClick = { onToolSelected(PdfTool.MERGE) }
                            )
                        }
                    }

                    // Recent files shelf with cached off-thread thumbnails
                    if (recents.isNotEmpty()) {
                        item(key = "recents_header", contentType = "section_header") {
                            SectionHeader(title = "Recent", count = "${recents.size}")
                        }
                        item(key = "recents_row", contentType = "recents_carousel") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(end = 2.dp)
                            ) {
                                items(
                                    items = recents,
                                    key = { it.uri },
                                    contentType = { "recent_card" }
                                ) { recent ->
                                    RecentDocumentCard(
                                        recent = recent,
                                        onClick = {
                                            ViewerLaunch.open(Uri.parse(recent.uri))
                                            onNavigate("viewer")
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Categorized tool rows emitted directly into LazyColumn for genuine virtualization
                    orderedCategories.forEach { category ->
                        val pairs = pairsByCategory[category].orEmpty()
                        item(
                            key = "header_${category.name}",
                            contentType = "section_header"
                        ) {
                            SectionHeader(
                                title = category.sectionTitle,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        items(
                            items = pairs,
                            key = { it.key },
                            contentType = { "tool_pair" }
                        ) { pair ->
                            ToolPairRow(pair = pair, onClick = openTile)
                        }
                    }
                } else {
                    // Focused category tab view
                    val pairs = pairsByCategory[selectedCategory].orEmpty()
                    items(
                        items = pairs,
                        key = { "tab_${it.key}" },
                        contentType = { "tool_pair" }
                    ) { pair ->
                        ToolPairRow(pair = pair, onClick = openTile)
                    }
                }
            }
        }
    }

    if (showThemeSheet) {
        ThemePickerSheet(
            selectedPreset = themeSettings.preset,
            selectedMode = themeSettings.mode,
            onSelectPreset = { preset -> ThemeStore.setPreset(context, preset) },
            onSelectMode = { mode -> ThemeStore.setMode(context, mode) },
            onDismiss = { showThemeSheet = false }
        )
    }
}

private val NavPillWidth = 64.dp
private val NavPillHeight = 32.dp
private val NavBarHeight = 80.dp
private val NavIconTopPadding = 14.dp

@Composable
private fun HomeBottomBar(
    selected: HomeCategory,
    onSelect: (HomeCategory) -> Unit
) {
    val items = HomeCategory.entries
    val selectedIndex = remember(selected) { items.indexOf(selected).coerceAtLeast(0) }
    val indicatorPos = remember { Animatable(selectedIndex.toFloat()) }
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    LaunchedEffect(selectedIndex) {
        indicatorPos.animateTo(
            targetValue = selectedIndex.toFloat(),
            animationSpec = spring(
                dampingRatio = 0.80f,
                stiffness = 380f
            )
        )
    }

    Surface(
        color = SurfaceWhite,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            HorizontalDivider(thickness = 1.dp, color = BorderSubtle)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .height(NavBarHeight)
            ) {
                val tabCount = items.size.coerceAtLeast(1)
                val slotWidthPx = constraints.maxWidth.toFloat() / tabCount
                val pillWidthPx = with(density) { NavPillWidth.toPx() }

                // Sliding active indicator pill driven on GPU layer with subtle velocity stretch
                Box(
                    modifier = Modifier
                        .padding(top = NavIconTopPadding)
                        .size(width = NavPillWidth, height = NavPillHeight)
                        .graphicsLayer {
                            val current = indicatorPos.value
                            val speed = abs(indicatorPos.velocity)
                            val stretch = (speed * 0.055f).coerceIn(0f, 0.36f)
                            val visualPos = if (isRtl) (tabCount - 1) - current else current
                            val centerPx = slotWidthPx * (visualPos + 0.5f)
                            translationX = centerPx - pillWidthPx / 2f
                            scaleX = 1f + stretch
                            scaleY = 1f - stretch * 0.16f
                        }
                        .background(PrimaryBlueSoft, CircleShape)
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    items.forEach { category ->
                        val isSelected = category == selected
                        HomeBottomBarItem(
                            category = category,
                            isSelected = isSelected,
                            onClick = { onSelect(category) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeBottomBarItem(
    category: HomeCategory,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = remember { Animatable(if (isSelected) 1f else 0f) }
    val tapPulse = remember { Animatable(0f) }
    var hasInitialized by remember { mutableStateOf(false) }

    LaunchedEffect(isSelected) {
        if (!hasInitialized) {
            hasInitialized = true
            return@LaunchedEffect
        }
        coroutineScope {
            launch {
                progress.animateTo(
                    targetValue = if (isSelected) 1f else 0f,
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = 420f
                    )
                )
            }
            launch {
                if (isSelected) {
                    tapPulse.snapTo(0f)
                    tapPulse.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = 0.82f,
                            stiffness = 700f
                        )
                    )
                    tapPulse.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = 0.78f,
                            stiffness = 360f
                        )
                    )
                } else {
                    tapPulse.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = 0.90f,
                            stiffness = 500f
                        )
                    )
                }
            }
        }
    }

    val itemColor by animateColorAsState(
        targetValue = if (isSelected) PrimaryBlue else InkMuted,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "nav_item_color"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val rippleIndication = ripple(
        bounded = false,
        radius = 32.dp,
        color = PrimaryBlue
    )

    Column(
        modifier = modifier
            .fillMaxHeight()
            .selectable(
                selected = isSelected,
                onClick = onClick,
                role = Role.Tab,
                interactionSource = interactionSource,
                indication = rippleIndication
            )
            .padding(top = NavIconTopPadding)
            .testTag("nav_tab_${category.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(width = NavPillWidth, height = NavPillHeight),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = category.unselectedIcon,
                contentDescription = null,
                tint = itemColor,
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer {
                        val p = progress.value.coerceIn(0f, 1f)
                        val inv = 1f - p
                        alpha = inv
                        val s = 0.92f + inv * 0.08f
                        scaleX = s
                        scaleY = s
                        translationY = p * 1.5.dp.toPx()
                    }
            )
            Icon(
                imageVector = category.selectedIcon,
                contentDescription = null,
                tint = itemColor,
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer {
                        val p = progress.value.coerceIn(0f, 1f)
                        val pulse = tapPulse.value
                        alpha = p
                        val s = (0.84f + p * 0.16f) + pulse * 0.07f
                        scaleX = s
                        scaleY = s
                        translationY = (1f - p) * 2.dp.toPx() - p * 0.5.dp.toPx() - pulse * 1.2.dp.toPx()
                    }
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = category.label,
            color = itemColor,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 11.sp
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.graphicsLayer {
                val p = progress.value.coerceIn(0f, 1f)
                val ls = 0.97f + p * 0.03f
                scaleX = ls
                scaleY = ls
                translationY = (1f - p) * 0.8.dp.toPx()
            }
        )
    }
}

@Composable
private fun ToolSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(SearchShape)
            .background(SurfaceWhite)
            .border(1.dp, BorderSubtle, SearchShape)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = "Search tools",
            tint = InkMuted,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = "Search tools...",
                    style = MaterialTheme.typography.bodyMedium.copy(color = InkMuted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = InkPrimary,
                    fontWeight = FontWeight.Normal
                ),
                cursorBrush = SolidColor(PrimaryBlue),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_search_input")
            )
        }
        if (query.isNotEmpty()) {
            IconButton(onClick = onClear) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear search",
                    tint = InkSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun OpenPdfHeroCard(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HeroShape)
            .background(PrimaryBlue)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 18.dp)
            .testTag("open_pdf_hero_card"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(HeroIconShape)
                .background(OnPrimary.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PictureAsPdf,
                contentDescription = null,
                tint = OnPrimary,
                modifier = Modifier.size(24.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Open a PDF",
                style = MaterialTheme.typography.titleMedium.copy(
                    color = OnPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )
            Text(
                text = "Read, search, and print",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = OnPrimary.copy(alpha = 0.85f),
                    fontSize = 13.sp
                )
            )
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(OnPrimary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                contentDescription = null,
                tint = OnPrimary,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
private fun QuickActionButton(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(CardShape)
            .background(SurfaceWhite)
            .border(1.dp, BorderSubtle, CardShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(IconBoxShape)
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(19.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    color = InkPrimary,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = InkMuted,
                    fontSize = 11.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    count: String? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 2.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(
                color = InkPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        )
        if (count != null) {
            Text(
                text = count,
                style = MaterialTheme.typography.labelMedium.copy(color = InkMuted)
            )
        }
    }
}

@Composable
private fun RecentDocumentCard(recent: RecentFile, onClick: () -> Unit) {
    val context = LocalContext.current
    val cacheKey = remember(recent.uri) { "recent:${recent.uri}@240" }
    val thumb by produceState<Bitmap?>(initialValue = ThumbCache.get(cacheKey), cacheKey) {
        if (value == null) {
            val rendered = withContext(Dispatchers.IO) {
                try {
                    PdfEngine.renderPageThumbnail(context, Uri.parse(recent.uri), 0, 240)
                } catch (e: Exception) {
                    null
                }
            }
            if (rendered != null) {
                ThumbCache.put(cacheKey, rendered)
                value = rendered
            }
        }
    }
    Column(
        modifier = Modifier
            .width(116.dp)
            .clip(ThumbCardShape)
            .background(SurfaceWhite)
            .border(1.dp, BorderSubtle, ThumbCardShape)
            .clickable(onClick = onClick)
            .padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp)
                .clip(ThumbInnerShape)
                .background(SurfaceSubtle),
            contentAlignment = Alignment.Center
        ) {
            val shown = thumb
            if (shown != null) {
                val imageBitmap = remember(shown) { shown.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = recent.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.PictureAsPdf,
                    contentDescription = null,
                    tint = PdfRed.copy(alpha = 0.55f),
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Text(
            text = recent.name,
            style = MaterialTheme.typography.labelMedium.copy(
                color = InkPrimary,
                fontWeight = FontWeight.Medium,
                lineHeight = 14.sp
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ToolPairRow(pair: TilePair, onClick: (HomeTile) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        CleanToolCard(
            tile = pair.first,
            modifier = Modifier.weight(1f),
            onClick = { onClick(pair.first) }
        )
        if (pair.second != null) {
            CleanToolCard(
                tile = pair.second,
                modifier = Modifier.weight(1f),
                onClick = { onClick(pair.second) }
            )
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun CleanToolCard(
    tile: HomeTile,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .height(112.dp)
            .clip(CardShape)
            .background(SurfaceWhite)
            .border(1.dp, BorderSubtle, CardShape)
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag("tool_card_${tile.route.replace('/', '_')}"),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        val (iconTint, iconBg) = tileToneColors(tile.tone)
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(IconBoxShape)
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = tile.icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(19.dp)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = tile.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    color = InkPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = tile.description,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = InkMuted,
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SearchResultCard(tile: HomeTile, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(SurfaceWhite)
            .border(1.dp, BorderSubtle, CardShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val (iconTint, iconBg) = tileToneColors(tile.tone)
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(IconBoxShape)
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = tile.icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(19.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = tile.title,
                style = MaterialTheme.typography.titleSmall.copy(color = InkPrimary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = tile.description,
                style = MaterialTheme.typography.bodySmall.copy(color = InkMuted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
            contentDescription = null,
            tint = InkMuted,
            modifier = Modifier.size(13.dp)
        )
    }
}

@Composable
private fun EmptySearchState(query: String, onClear: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(SurfaceWhite)
            .border(1.dp, BorderSubtle, CardShape)
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(SurfaceSubtle),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = InkMuted,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = "No tools match \"$query\"",
            style = MaterialTheme.typography.titleSmall.copy(color = InkPrimary)
        )
        Text(
            text = "Try merge, split, compress, or scan",
            style = MaterialTheme.typography.bodySmall.copy(color = InkMuted)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "Clear search",
            style = MaterialTheme.typography.labelLarge.copy(color = PrimaryBlue),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(ClearChipShape)
                .clickable(onClick = onClear)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}
