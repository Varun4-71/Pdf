package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.automirrored.rounded.CallMerge
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.engine.PdfEngine
import com.example.engine.RecentFile
import com.example.engine.RecentFiles
import com.example.engine.RecentToolsStore
import com.example.engine.ThemeStore
import com.example.engine.ViewerLaunch
import com.example.model.PdfTool
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.AppBackground
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.DangerRed
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassNestedRowSurface
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.LocalAppPalette
import com.example.ui.theme.MeshBackground
import com.example.ui.theme.NexusRadii
import com.example.ui.theme.NexusSpacing
import com.example.ui.theme.OnPrimary
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueSoft
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessSoft
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceSubtle
import com.example.ui.theme.SurfaceWhite
import com.example.ui.theme.frostedGlassSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

private val CardShape = RoundedCornerShape(NexusRadii.Card)
private val IconBoxShape = RoundedCornerShape(NexusRadii.Small)
private val HeroIconShape = RoundedCornerShape(NexusRadii.Field)
private val ClearChipShape = RoundedCornerShape(NexusRadii.Chip)

private val NavPillWidth = 64.dp
private val NavPillHeight = 32.dp
private val NavBarMinHeight = 76.dp
private val NavIconTopPadding = 12.dp

@Composable
fun HomeScreen(
    onToolSelected: (PdfTool) -> Unit = {},
    onNavigate: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf(HomeCategory.ALL) }
    var infoTarget by remember { mutableStateOf<RecentFile?>(null) }
    var removeTarget by remember { mutableStateOf<RecentFile?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }
    // Seed synchronously from SharedPreferences so the LazyColumn has its real item layout on frame 1 when returning
    var recents by remember { mutableStateOf(RecentFiles.list(context)) }
    var recentToolRoutes by remember { mutableStateOf(RecentToolsStore.list(context)) }
    var savedAnchorKey by rememberSaveable { mutableStateOf<String?>(null) }
    var savedAnchorOffset by rememberSaveable { mutableIntStateOf(0) }
    var restorePending by rememberSaveable { mutableStateOf(false) }

    val saveScrollAnchor: () -> Unit = {
        val firstKey = listState.layoutInfo.visibleItemsInfo.firstOrNull()?.key as? String
        if (firstKey != null) {
            savedAnchorKey = firstKey
            savedAnchorOffset = listState.firstVisibleItemScrollOffset
            restorePending = true
        }
    }

    // Refresh recent files & recently used tools whenever returning to HomeScreen
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(context, refreshTick) {
        val loadedRecents = withContext(Dispatchers.IO) { RecentFiles.list(context) }
        val loadedTools = withContext(Dispatchers.IO) { RecentToolsStore.list(context) }
        recents = loadedRecents
        recentToolRoutes = loadedTools

        // Lazily enrich any recent entry missing file size or page count off the main thread
        val needsMeta = loadedRecents.filter { it.sizeBytes <= 0L || it.pageCount <= 0 }
        if (needsMeta.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                var updatedAny = false
                for (item in needsMeta) {
                    try {
                        val uri = Uri.parse(item.uri)
                        val size = if (item.sizeBytes > 0L) item.sizeBytes else PdfEngine.getFileSize(context, uri)
                        val pages = if (item.pageCount > 0) item.pageCount else PdfEngine.getPageCount(context, uri)
                        if (size > 0L || pages > 0) {
                            RecentFiles.updateMeta(
                                context = context,
                                uri = item.uri,
                                sizeBytes = size.takeIf { it > 0L },
                                pageCount = pages.takeIf { it > 0 }
                            )
                            updatedAny = true
                        }
                    } catch (_: Exception) {
                        // Document permission may have expired; keep existing entry intact.
                    }
                }
                if (updatedAny) {
                    val refreshed = RecentFiles.list(context)
                    withContext(Dispatchers.Main) { recents = refreshed }
                }
            }
        }
    }

    val recentTools by remember(recentToolRoutes) {
        derivedStateOf { recentToolRoutes.mapNotNull { homeTilesByRoute[it] } }
    }

    val openPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            ViewerLaunch.open(uri)
            onNavigate("viewer")
        }
    }

    val openTile = remember(context, onToolSelected, onNavigate) {
        { tile: HomeTile ->
            saveScrollAnchor()
            RecentToolsStore.record(context, tile.route)
            recentToolRoutes = RecentToolsStore.list(context)
            val legacy = tile.legacyTool
            if (legacy != null) onToolSelected(legacy) else onNavigate(tile.route)
        }
    }

    val openRecent = remember(onNavigate) {
        { recent: RecentFile ->
            saveScrollAnchor()
            ViewerLaunch.open(Uri.parse(recent.uri))
            onNavigate("viewer")
        }
    }

    val shareRecent = remember(context) {
        { recent: RecentFile ->
            try {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, Uri.parse(recent.uri))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Share PDF"))
            } catch (_: Exception) {
                // Gracefully ignore when URI permission is no longer available.
            }
        }
    }

    val trimmedQuery by remember { derivedStateOf { searchQuery.trim() } }
    val isSearching by remember { derivedStateOf { searchExpanded && trimmedQuery.isNotEmpty() } }
    val searchResults by remember(recents) {
        derivedStateOf { matchHomeSearch(trimmedQuery, allHomeTiles, recents) }
    }

    // Restore exact scroll anchor after returning from a tool (handles new recent tool/file rows above)
    LaunchedEffect(restorePending, selectedCategory, isSearching, recentTools.isNotEmpty(), recents.isNotEmpty()) {
        if (!restorePending || isSearching) return@LaunchedEffect
        val key = savedAnchorKey
        if (key != null) {
            val keys = buildHomeItemKeys(
                selectedCategory = selectedCategory,
                hasRecentTools = recentTools.isNotEmpty(),
                hasRecents = recents.isNotEmpty()
            )
            val targetIndex = keys.indexOf(key)
            if (targetIndex >= 0) {
                listState.scrollToItem(targetIndex, savedAnchorOffset)
            }
        }
        restorePending = false
    }

    MeshBackground {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpanded = maxWidth >= 840.dp
            val selectCategory: (HomeCategory) -> Unit = { category ->
                if (searchQuery.isNotEmpty()) searchQuery = ""
                searchExpanded = false
                if (category != selectedCategory) {
                    savedAnchorKey = null
                    savedAnchorOffset = 0
                    restorePending = false
                    selectedCategory = category
                    coroutineScope.launch { listState.scrollToItem(0) }
                }
            }

            Row(modifier = Modifier.fillMaxSize()) {
                if (isExpanded) {
                    HomeNavigationRail(
                        selected = selectedCategory,
                        onSelect = selectCategory
                    )
                    VerticalDivider(thickness = 1.dp, color = BorderSubtle)
                }
                Scaffold(
                    modifier = Modifier.weight(1f),
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0)
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .statusBarsPadding(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                        val listBottomFadeModifier = if (!isExpanded) {
                            Modifier
                                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                .drawWithContent {
                                    drawContent()
                                    val barClearancePx = (84.dp + navBottomPadding).toPx()
                                    val fadeBandPx = 68.dp.toPx()
                                    val fadeEnd = (size.height - barClearancePx).coerceAtLeast(0f)
                                    val fadeStart = (fadeEnd - fadeBandPx).coerceAtLeast(0f)
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            colorStops = arrayOf(
                                                0.0f to Color.Black,
                                                0.35f to Color.Black.copy(alpha = 0.62f),
                                                0.68f to Color.Black.copy(alpha = 0.20f),
                                                0.90f to Color.Black.copy(alpha = 0.04f),
                                                1.0f to Color.Transparent
                                            ),
                                            startY = fadeStart,
                                            endY = fadeEnd.coerceAtLeast(fadeStart + 1f)
                                        ),
                                        blendMode = BlendMode.DstIn
                                    )
                                }
                        } else {
                            Modifier
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = if (isExpanded) 820.dp else 720.dp)
                                .then(listBottomFadeModifier),
                            contentPadding = PaddingValues(
                                start = NexusSpacing.Md,
                                end = NexusSpacing.Md,
                                top = NexusSpacing.Sm,
                                bottom = if (isExpanded) NexusSpacing.Xl else 148.dp + navBottomPadding
                            ),
                            verticalArrangement = Arrangement.spacedBy(NexusSpacing.Sm)
                        ) {
                item(key = "home_header", contentType = "header") {
                    val headerTitle = if (selectedCategory == HomeCategory.ALL || searchExpanded) {
                        stringResource(R.string.nexus_brand_name)
                    } else {
                        selectedCategory.sectionTitle
                    }
                    HomeTopHeader(
                        title = headerTitle,
                        searchExpanded = searchExpanded,
                        onToggleSearch = {
                            if (searchExpanded) {
                                searchQuery = ""
                                searchExpanded = false
                            } else {
                                searchExpanded = true
                            }
                        }
                    )
                }

                item(key = "expandable_search", contentType = "search") {
                    ExpandableHomeSearch(
                        expanded = searchExpanded,
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        onClearOrClose = { searchQuery = "" }
                    )
                }

                if (isSearching) {
                    if (searchResults.isEmpty) {
                        item(key = "search_empty", contentType = "empty") {
                            EmptySearchState(
                                query = trimmedQuery,
                                onClear = { searchQuery = "" }
                            )
                        }
                    } else {
                        if (searchResults.tools.isNotEmpty()) {
                            item(key = "search_tools_header", contentType = "section_header") {
                                SectionHeader(
                                    title = stringResource(R.string.home_search_tools_header),
                                    count = "${searchResults.tools.size}"
                                )
                            }
                            items(
                                items = searchResults.tools,
                                key = { "search_tool_${it.route}" },
                                contentType = { "search_tool_row" }
                            ) { tile ->
                                SearchResultCard(
                                    tile = tile,
                                    onClick = { openTile(tile) }
                                )
                            }
                        }
                        if (searchResults.documents.isNotEmpty()) {
                            item(key = "search_docs_header", contentType = "section_header") {
                                SectionHeader(
                                    title = stringResource(R.string.home_search_docs_header),
                                    count = "${searchResults.documents.size}",
                                    modifier = Modifier.padding(top = if (searchResults.tools.isNotEmpty()) NexusSpacing.Xxs else 0.dp)
                                )
                            }
                            items(
                                items = searchResults.documents,
                                key = { "search_doc_${it.uri}" },
                                contentType = { "search_doc_row" }
                            ) { doc ->
                                SearchResultDocumentRow(
                                    recent = doc,
                                    onClick = { openRecent(doc) }
                                )
                            }
                        }
                    }
                } else if (selectedCategory == HomeCategory.ALL) {
                    item(key = "open_hero", contentType = "hero") {
                        OpenPdfHeroCard(
                            onClick = { openPdf.launch(arrayOf("application/pdf")) }
                        )
                    }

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
                                onClick = {
                                    saveScrollAnchor()
                                    RecentToolsStore.record(context, "scan")
                                    recentToolRoutes = RecentToolsStore.list(context)
                                    onNavigate("scan")
                                }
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
                                onClick = {
                                    saveScrollAnchor()
                                    RecentToolsStore.record(context, PdfTool.MERGE.id)
                                    recentToolRoutes = RecentToolsStore.list(context)
                                    onToolSelected(PdfTool.MERGE)
                                }
                            )
                        }
                    }

                    if (recentTools.isNotEmpty()) {
                        item(key = "recent_tools_strip", contentType = "recent_tools") {
                            RecentlyUsedToolsStrip(
                                tools = recentTools,
                                onToolClick = openTile
                            )
                        }
                    }

                    if (recents.isNotEmpty()) {
                        item(key = "recents_header", contentType = "section_header") {
                            SectionHeader(
                                title = stringResource(R.string.home_recent_files),
                                count = "${recents.size}"
                            )
                        }
                        item(key = "recents_list", contentType = "recents_list") {
                            CompactRecentFilesList(
                                recents = recents.take(5),
                                onOpen = openRecent,
                                onShare = shareRecent,
                                onInfo = { infoTarget = it },
                                onRemove = { target -> removeTarget = target }
                            )
                        }
                    }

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
            if (!isExpanded) {
                HomeBottomBar(
                    selected = selectedCategory,
                    onSelect = selectCategory,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
                }
            }
        }
    }
    }

    val selectedInfo = infoTarget
    if (selectedInfo != null) {
        RecentFileInfoDialog(
            recent = selectedInfo,
            onOpen = {
                infoTarget = null
                openRecent(selectedInfo)
            },
            onDismiss = { infoTarget = null }
        )
    }

    val pendingRemove = removeTarget
    if (pendingRemove != null) {
        AlertDialog(
            onDismissRequest = { removeTarget = null },
            containerColor = SurfaceElevated,
            title = {
                Text(
                    text = stringResource(R.string.confirm_remove_recent_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = InkPrimary
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.confirm_remove_recent_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkMuted
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        removeTarget = null
                        RecentFiles.remove(context, pendingRemove.uri)
                        recents = RecentFiles.list(context)
                    }
                ) {
                    Text(stringResource(R.string.action_remove), color = DangerRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { removeTarget = null }) {
                    Text(stringResource(R.string.action_cancel), color = InkMuted)
                }
            }
        )
    }
}

@Composable
private fun HomeNavigationRail(
    selected: HomeCategory,
    onSelect: (HomeCategory) -> Unit
) {
    val railColor = if (LocalAppPalette.current.isDark) GlassNestedRowSurface else SurfaceWhite
    NavigationRail(
        containerColor = railColor,
        modifier = Modifier
            .fillMaxHeight()
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        Spacer(modifier = Modifier.weight(1f))
        HomeCategory.entries.forEach { category ->
            val isSelected = category == selected
            NavigationRailItem(
                selected = isSelected,
                onClick = { onSelect(category) },
                icon = {
                    Icon(
                        imageVector = if (isSelected) category.selectedIcon else category.unselectedIcon,
                        contentDescription = null
                    )
                },
                label = {
                    Text(
                        text = category.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = PrimaryBlue,
                    selectedTextColor = PrimaryBlue,
                    unselectedIconColor = InkMuted,
                    unselectedTextColor = InkMuted,
                    indicatorColor = PrimaryBlueSoft
                ),
                modifier = Modifier.testTag("nav_tab_${category.name.lowercase()}")
            )
        }
        Spacer(modifier = Modifier.weight(1f))
    }
}

@Composable
private fun HomeBottomBar(
    selected: HomeCategory,
    onSelect: (HomeCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    val items = HomeCategory.entries
    val selectedIndex = remember(selected) { items.indexOf(selected).coerceAtLeast(0) }
    val indicatorPos = remember { Animatable(selectedIndex.toFloat()) }
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reducedMotion = rememberReducedMotion()
    val isDark = LocalAppPalette.current.isDark

    LaunchedEffect(selectedIndex, reducedMotion) {
        if (reducedMotion) {
            indicatorPos.snapTo(selectedIndex.toFloat())
        } else {
            indicatorPos.animateTo(
                targetValue = selectedIndex.toFloat(),
                animationSpec = spring(
                    dampingRatio = 0.80f,
                    stiffness = 380f
                )
            )
        }
    }

    val barContent: @Composable () -> Unit = {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (isDark) 68.dp else NavBarMinHeight)
        ) {
            val tabCount = items.size.coerceAtLeast(1)
            val slotWidthPx = constraints.maxWidth.toFloat() / tabCount
            val pillWidthPx = with(density) { NavPillWidth.toPx() }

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
                    .background(
                        color = if (isDark) PrimaryBlue.copy(alpha = 0.22f) else PrimaryBlueSoft,
                        shape = CircleShape
                    )
            )

            Row(modifier = Modifier.fillMaxWidth()) {
                items.forEach { category ->
                    HomeBottomBarItem(
                        category = category,
                        isSelected = category == selected,
                        onClick = { onSelect(category) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    if (isDark) {
        // Stronger bottom fade scrim so only content above the bar remains visible
        Box(
            modifier = modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.28f to AppBackground.copy(alpha = 0.65f),
                            0.50f to AppBackground.copy(alpha = 0.90f),
                            1.0f to AppBackground.copy(alpha = 0.96f)
                        )
                    )
                )
                .padding(top = 32.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = NexusSpacing.Md, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .frostedGlassSurface(
                        shape = RoundedCornerShape(28.dp),
                        elevation = GlassTokens.AmbientShadowElevation
                    )
            ) {
                barContent()
            }
        }
    } else {
        Surface(
            color = SurfaceWhite,
            modifier = modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
                HorizontalDivider(thickness = 1.dp, color = BorderSubtle)
                barContent()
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
    val reducedMotion = rememberReducedMotion()

    LaunchedEffect(isSelected, reducedMotion) {
        if (!hasInitialized) {
            hasInitialized = true
            return@LaunchedEffect
        }
        if (reducedMotion) {
            progress.snapTo(if (isSelected) 1f else 0f)
            tapPulse.snapTo(0f)
            return@LaunchedEffect
        }
        coroutineScope {
            launch {
                progress.animateTo(
                    targetValue = if (isSelected) 1f else 0f,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f)
                )
            }
            launch {
                if (isSelected) {
                    tapPulse.snapTo(0f)
                    tapPulse.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 700f))
                    tapPulse.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 360f))
                } else {
                    tapPulse.animateTo(0f, spring(dampingRatio = 0.90f, stiffness = 500f))
                }
            }
        }
    }

    val itemColor by animateColorAsState(
        targetValue = if (isSelected) PrimaryBlue else InkMuted,
        animationSpec = if (reducedMotion) {
            spring(stiffness = Spring.StiffnessHigh)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        },
        label = "nav_item_color"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val rippleIndication = ripple(bounded = false, radius = 32.dp, color = PrimaryBlue)

    Column(
        modifier = modifier
            .heightIn(min = NavBarMinHeight)
            .selectable(
                selected = isSelected,
                onClick = onClick,
                role = Role.Tab,
                interactionSource = interactionSource,
                indication = rippleIndication
            )
            .padding(top = NavIconTopPadding, bottom = 10.dp)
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
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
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
private fun OpenPdfHeroCard(onClick: () -> Unit) {
    val isDark = LocalAppPalette.current.isDark
    if (isDark) {
        // Primary frosted hero card refracting the ambient Indigo/Cyan glow orbs
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("open_pdf_hero_card"),
            shape = RoundedCornerShape(NexusRadii.Sheet),
            frosted = true,
            onClick = onClick
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(HeroIconShape)
                        .background(PrimaryBlue),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PictureAsPdf,
                        contentDescription = null,
                        tint = OnPrimary,
                        modifier = Modifier.size(23.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Open a PDF",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = InkPrimary
                    )
                    Text(
                        text = "Read, search, and print",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                        contentDescription = null,
                        tint = InkPrimary,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(NexusRadii.Card))
                .background(PrimaryBlue)
                .clickable(onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 16.dp)
                .testTag("open_pdf_hero_card"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(HeroIconShape)
                    .background(OnPrimary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PictureAsPdf,
                    contentDescription = null,
                    tint = OnPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Open a PDF",
                    style = MaterialTheme.typography.titleMedium,
                    color = OnPrimary
                )
                Text(
                    text = "Read, search, and print",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnPrimary.copy(alpha = 0.84f)
                )
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(OnPrimary.copy(alpha = 0.14f)),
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
            .background(GlassNestedRowSurface)
            .border(1.dp, BorderSubtle, CardShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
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
                style = MaterialTheme.typography.titleSmall,
                color = InkPrimary,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted,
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
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = InkPrimary
        )
        if (count != null) {
            Text(
                text = count,
                style = MaterialTheme.typography.labelMedium,
                color = InkMuted
            )
        }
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
            .heightIn(min = 108.dp)
            .clip(CardShape)
            .background(GlassNestedRowSurface)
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
        Spacer(modifier = Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = tile.title,
                style = MaterialTheme.typography.titleSmall,
                color = InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = tile.description,
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted,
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
            .background(GlassNestedRowSurface)
            .border(1.dp, BorderSubtle, CardShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NexusSpacing.Sm)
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
                style = MaterialTheme.typography.titleSmall,
                color = InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${tile.category.label} • ${tile.description}",
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted,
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
            .background(GlassNestedRowSurface)
            .border(1.dp, BorderSubtle, CardShape)
            .padding(NexusSpacing.Xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(NexusSpacing.Xs)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(SurfaceSubtle),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = InkMuted,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = stringResource(R.string.home_search_empty_title),
            style = MaterialTheme.typography.titleSmall,
            color = InkPrimary
        )
        Text(
            text = "\"$query\" • ${stringResource(R.string.home_search_empty_body)}",
            style = MaterialTheme.typography.bodySmall,
            color = InkMuted
        )
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .minimumInteractiveComponentSize()
                .clip(ClearChipShape)
                .background(PrimaryBlueSoft)
                .clickable(onClick = onClear)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.action_clear),
                style = MaterialTheme.typography.labelLarge,
                color = PrimaryBlue
            )
        }
    }
}

private fun buildHomeItemKeys(
    selectedCategory: HomeCategory,
    hasRecentTools: Boolean,
    hasRecents: Boolean
): List<String> {
    val keys = ArrayList<String>()
    keys.add("home_header")
    keys.add("expandable_search")
    if (selectedCategory == HomeCategory.ALL) {
        keys.add("open_hero")
        keys.add("quick_actions")
        if (hasRecentTools) keys.add("recent_tools_strip")
        if (hasRecents) {
            keys.add("recents_header")
            keys.add("recents_list")
        }
        orderedCategories.forEach { category ->
            keys.add("header_${category.name}")
            pairsByCategory[category].orEmpty().forEach { pair ->
                keys.add(pair.key)
            }
        }
    } else {
        pairsByCategory[selectedCategory].orEmpty().forEach { pair ->
            keys.add("tab_${pair.key}")
        }
    }
    return keys
}
