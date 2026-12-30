package com.example

import android.content.ComponentCallbacks2
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import android.graphics.Color as AndroidColor
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.engine.FileUtils
import com.example.engine.PdfEngine
import com.example.engine.ThemeStore
import com.example.engine.ThumbnailPool
import com.example.engine.ToolSessionStore
import com.example.engine.ViewerLaunch
import com.example.ui.components.LocalOpenInViewer
import com.example.ui.components.ThumbCache
import com.example.ui.components.rememberReducedMotion
import com.example.model.PdfTool
import com.example.ui.screens.BatchScreen
import com.example.ui.screens.BlankPdfScreen
import com.example.ui.screens.CompressScreen
import com.example.ui.screens.CreateFromFilesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImagesToPdfScreen
import com.example.ui.screens.MergeScreen
import com.example.ui.screens.MetadataScreen
import com.example.ui.screens.MultiSearchScreen
import com.example.ui.screens.OrganizeScreen
import com.example.ui.screens.PageNumbersScreen
import com.example.ui.screens.PageOrganizerScreen
import com.example.ui.screens.PageToolsScreen
import com.example.ui.screens.PdfToImagesScreen
import com.example.ui.screens.ScanScreen
import com.example.ui.screens.SplitScreen
import com.example.ui.screens.TextPdfScreen
import com.example.ui.theme.AppBackground
import com.example.ui.theme.LocalAppPalette
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewer.ViewerScreen

class MainActivity : ComponentActivity() {

    /** A PDF another app asked us to open; consumed once by the navigation host. */
    private var pendingView by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )

        // Initialize embedded PDFBox runtime and persisted theme preferences
        ThemeStore.init(this)
        ToolSessionStore.init(this)
        PdfEngine.initialize(this)
        lifecycleScope.launch(Dispatchers.IO) {
            FileUtils.pruneCache(applicationContext, 12L * 60L * 60L * 1000L)
        }
        handleIncoming(intent)

        setContent {
            MyApplicationTheme {
                val isDark = LocalAppPalette.current.isDark
                DisposableEffect(isDark) {
                    enableEdgeToEdge(
                        statusBarStyle = if (isDark) {
                            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                        },
                        navigationBarStyle = if (isDark) {
                            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                        }
                    )
                    onDispose {}
                }
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = AppBackground
                ) {
                    val navController = rememberNavController()

                    LaunchedEffect(pendingView) {
                        if (pendingView != null) {
                            navController.popBackStack("viewer", true)
                            navController.navigate("viewer")
                            pendingView = null
                        }
                    }

                    val reducedMotion = rememberReducedMotion()
                    CompositionLocalProvider(
                        LocalOpenInViewer provides { uri ->
                            ViewerLaunch.open(uri)
                            navController.navigate("viewer")
                        }
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = "home",
                        enterTransition = {
                            if (reducedMotion) EnterTransition.None else {
                                slideIntoContainer(
                                    AnimatedContentTransitionScope.SlideDirection.Start,
                                    animationSpec = tween(260)
                                ) + fadeIn(animationSpec = tween(260))
                            }
                        },
                        exitTransition = {
                            if (reducedMotion) ExitTransition.None else {
                                slideOutOfContainer(
                                    AnimatedContentTransitionScope.SlideDirection.Start,
                                    animationSpec = tween(260)
                                ) + fadeOut(animationSpec = tween(260))
                            }
                        },
                        popEnterTransition = {
                            if (reducedMotion) EnterTransition.None else {
                                slideIntoContainer(
                                    AnimatedContentTransitionScope.SlideDirection.End,
                                    animationSpec = tween(260)
                                ) + fadeIn(animationSpec = tween(260))
                            }
                        },
                        popExitTransition = {
                            if (reducedMotion) ExitTransition.None else {
                                slideOutOfContainer(
                                    AnimatedContentTransitionScope.SlideDirection.End,
                                    animationSpec = tween(260)
                                ) + fadeOut(animationSpec = tween(260))
                            }
                        }
                    ) {
                        composable("home") {
                            HomeScreen(
                                onToolSelected = { tool ->
                                    navController.navigate(tool.id)
                                },
                                onNavigate = { route ->
                                    navController.navigate(route)
                                }
                            )
                        }

                        // Reading
                        composable("viewer") {
                            ViewerScreen(onBack = { navController.popBackStack() })
                        }
                        composable("search_pdfs") {
                            MultiSearchScreen(
                                onBack = { navController.popBackStack() },
                                onOpen = { navController.navigate("viewer") }
                            )
                        }

                        // Creating
                        composable("create_files") {
                            CreateFromFilesScreen(onBack = { navController.popBackStack() })
                        }
                        composable("scan") {
                            ScanScreen(onBack = { navController.popBackStack() })
                        }
                        composable("text_pdf") {
                            TextPdfScreen(onBack = { navController.popBackStack() })
                        }
                        composable("blank_pdf") {
                            BlankPdfScreen(onBack = { navController.popBackStack() })
                        }

                        // Page management and batch
                        composable("organizer") {
                            PageOrganizerScreen(onBack = { navController.popBackStack() })
                        }
                        composable(
                            "page_tools/{tool}",
                            arguments = listOf(navArgument("tool") { type = NavType.StringType })
                        ) { entry ->
                            PageToolsScreen(
                                initialTool = entry.arguments?.getString("tool") ?: "crop",
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("batch") {
                            BatchScreen(onBack = { navController.popBackStack() })
                        }

                        // Original tools
                        composable(PdfTool.MERGE.id) {
                            MergeScreen(onNavigateBack = { navController.popBackStack() })
                        }

                        composable(PdfTool.SPLIT.id) {
                            SplitScreen(onNavigateBack = { navController.popBackStack() })
                        }

                        composable(PdfTool.COMPRESS.id) {
                            CompressScreen(onNavigateBack = { navController.popBackStack() })
                        }

                        composable(PdfTool.EDIT_METADATA.id) {
                            MetadataScreen(onNavigateBack = { navController.popBackStack() })
                        }

                        composable(PdfTool.IMAGES_TO_PDF.id) {
                            ImagesToPdfScreen(onNavigateBack = { navController.popBackStack() })
                        }

                        composable(PdfTool.PDF_TO_IMAGES.id) {
                            PdfToImagesScreen(onNavigateBack = { navController.popBackStack() })
                        }

                        composable(PdfTool.ORGANIZE_PAGES.id) {
                            OrganizeScreen(onNavigateBack = { navController.popBackStack() })
                        }

                            composable(PdfTool.ADD_PAGE_NUMBERS.id) {
                                PageNumbersScreen(onNavigateBack = { navController.popBackStack() })
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            ThumbCache.clear()
            ThumbnailPool.closeAll()
        } else if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            ThumbCache.trim(severe = false)
        }
    }

    override fun onStop() {
        super.onStop()
        ToolSessionStore.saveNow(this)
    }

    override fun onLowMemory() {
        super.onLowMemory()
        ThumbCache.clear()
        ThumbnailPool.closeAll()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncoming(intent)
    }

    private fun handleIncoming(incoming: Intent?) {
        if (incoming != null && incoming.action == Intent.ACTION_VIEW) {
            val data = incoming.data
            if (data != null) {
                ViewerLaunch.open(data)
                pendingView = data
            }
        }
    }
}
