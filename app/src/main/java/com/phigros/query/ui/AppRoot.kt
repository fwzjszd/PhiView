package com.phigros.query.ui

import android.animation.ValueAnimator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.phigros.query.AppViewModel
import com.phigros.query.data.SettingsStore
import com.phigros.query.glass.GlassCapabilities
import com.phigros.query.glass.GlassScene
import com.phigros.query.glass.GlassSceneState
import com.phigros.query.glass.GlassTuning
import com.phigros.query.glass.LocalGlassScene
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme

private enum class AppPage {
    SETTINGS, GLASS_LAB, BACKGROUND, STORAGE, ABOUT, RULES, SEARCH, RANDOM_DRAW, PUSH_SIMULATOR, CHART_TOOL, TERM_DICTIONARY
}

@Composable
fun AppRoot(viewModel: AppViewModel) {
    val context = LocalContext.current
    val store = viewModel.store
    val reduceMotion = remember { !ValueAnimator.areAnimatorsEnabled() }
    val rootPagerState = rememberPagerState(initialPage = RootTab.HOME.ordinal) { RootTab.entries.size }
    val scope = rememberCoroutineScope()
    val pageStack = remember { mutableStateListOf<AppPage>() }
    var navigatingBack by remember { mutableStateOf(false) }
    val backdrop = rememberLayerBackdrop()
    // Separate layer for the floating dock: it records background *and* page
    // content so the glass bar can refract the cards underneath it. Cards keep
    // sampling [backdrop] to avoid a self-referencing backdrop.
    val dockBackdrop = rememberLayerBackdrop()

    var backgroundSelection by remember { mutableStateOf(store.backgroundSelection) }
    var backgroundBlur by remember { mutableFloatStateOf(store.backgroundBlur) }
    var backgroundMask by remember { mutableFloatStateOf(store.backgroundMask) }
    val hasBackground = backgroundSelection.isNotBlank()
    val liquidGlass = viewModel.settings.glassEnabled && GlassCapabilities.canRefract

    remember(store) {
        GlassTuning.load(store)
        GlassSceneState.load(store)
        true
    }

    LaunchedEffect(Unit) {
        // Give the first frame time to settle, then silently look for updates.
        kotlinx.coroutines.delay(1_200)
        viewModel.autoCheckForUpdate()
    }

    LaunchedEffect(Unit) {
        if (!GlassCapabilities.canRefract && viewModel.settings.glassEnabled) {
            viewModel.setGlassEnabled(false)
        } else if (GlassCapabilities.isLowRam(context) && store.glassSpecOf("thumb").isBlank()) {
            GlassTuning.applyPreset(0, store)
        }
    }

    LaunchedEffect(viewModel.settings.glassEnabled) {
        if (viewModel.settings.glassEnabled && GlassCapabilities.canRefract &&
            viewModel.settings.themeMode != SettingsStore.MODE_DARK
        ) {
            viewModel.setThemeMode(SettingsStore.MODE_DARK)
        }
    }

    fun selectRootTab(tab: RootTab) {
        scope.launch {
            if (reduceMotion) {
                rootPagerState.scrollToPage(tab.ordinal)
            } else {
                rootPagerState.animateScrollToPage(
                    page = tab.ordinal,
                    animationSpec = tween(
                        durationMillis = 400,
                        easing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f),
                    ),
                )
            }
        }
    }

    fun openRootPage(page: AppPage) {
        navigatingBack = false
        pageStack.clear()
        pageStack.add(page)
    }

    fun pushPage(page: AppPage) {
        navigatingBack = false
        pageStack.add(page)
    }

    fun closePage() {
        if (pageStack.isNotEmpty()) {
            navigatingBack = true
            pageStack.removeAt(pageStack.lastIndex)
        }
    }

    BackHandler(enabled = pageStack.isNotEmpty()) { closePage() }

    val currentPage = pageStack.lastOrNull()
    val rootCover by animateFloatAsState(
        targetValue = if (currentPage != null) 1f else 0f,
        animationSpec = tween(if (currentPage != null) 200 else 260),
        label = "rootCover",
    )

    Box(Modifier.fillMaxSize()) {
        // Background and page content share the same backdrop layer, so the
        // floating glass dock refracts the cards scrolling underneath it
        // instead of only sampling the wallpaper.
        Box(
            Modifier
                .fillMaxSize()
                .layerBackdrop(dockBackdrop),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop),
            ) {
                AppBackground(
                    selection = backgroundSelection,
                    color = MiuixTheme.colorScheme.background,
                    blurDp = backgroundBlur,
                    mask = backgroundMask,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1f - 0.04f * rootCover
                        scaleY = 1f - 0.04f * rootCover
                        alpha = 1f - rootCover
                    },
            ) {
                HorizontalPager(
                    state = rootPagerState,
                    userScrollEnabled = currentPage == null,
                    modifier = Modifier.fillMaxSize(),
                ) { pageIndex ->
                    when (RootTab.entries[pageIndex]) {
                        RootTab.HOME -> CompositionLocalProvider(
                            LocalGlassScene provides GlassScene.HOME_CARDS,
                        ) {
                            HomeScreen(
                                viewModel = viewModel,
                                liquidGlass = liquidGlass,
                                hasBackground = hasBackground,
                                backdrop = backdrop,
                                onOpenSettings = { openRootPage(AppPage.SETTINGS) },
                                onOpenOverview = { selectRootTab(RootTab.OVERVIEW) },
                                onOpenRules = { openRootPage(AppPage.RULES) },
                            )
                        }
                        RootTab.OVERVIEW -> CompositionLocalProvider(
                            LocalGlassScene provides GlassScene.SUB_PAGE_CARDS,
                        ) {
                            OverviewScreen(
                                viewModel = viewModel,
                                liquidGlass = liquidGlass,
                                hasBackground = hasBackground,
                                backdrop = backdrop,
                            )
                        }
                        RootTab.ANALYSIS -> CompositionLocalProvider(
                            LocalGlassScene provides GlassScene.SUB_PAGE_CARDS,
                        ) {
                            AnalysisScreen(
                                viewModel = viewModel,
                                liquidGlass = liquidGlass,
                                hasBackground = hasBackground,
                                backdrop = backdrop,
                            )
                        }
                        RootTab.TOOLS -> CompositionLocalProvider(
                            LocalGlassScene provides GlassScene.SUB_PAGE_CARDS,
                        ) {
                            ToolsScreen(
                                viewModel = viewModel,
                                liquidGlass = liquidGlass,
                                hasBackground = hasBackground,
                                backdrop = backdrop,
                                onOpenSearch = { openRootPage(AppPage.SEARCH) },
                                onOpenRandomDraw = { openRootPage(AppPage.RANDOM_DRAW) },
                                onOpenPushSimulator = { openRootPage(AppPage.PUSH_SIMULATOR) },
                                onOpenChartTool = { openRootPage(AppPage.CHART_TOOL) },
                                onOpenTermDictionary = { openRootPage(AppPage.TERM_DICTIONARY) },
                            )
                        }
                    }
                }
            }

            if (currentPage != null) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color(0x59000000))
                        .pointerInput(currentPage) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        },
                )
            }
        }

        AnimatedContent(
            targetState = currentPage,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                if (targetState == null) {
                    fadeIn(tween(160)) togetherWith (
                        slideOutHorizontally(tween(240)) { it } + fadeOut(tween(160))
                        )
                } else if (initialState == null) {
                    (slideInHorizontally(tween(280)) { it } + fadeIn(tween(180))) togetherWith
                        fadeOut(tween(140))
                } else if (navigatingBack) {
                    (fadeIn(tween(180)) + slideInHorizontally(tween(240)) { -it / 4 }) togetherWith
                        (slideOutHorizontally(tween(240)) { it } + fadeOut(tween(160)))
                } else {
                    (slideInHorizontally(tween(260)) { it } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(tween(200)) { -it / 4 } + fadeOut(tween(160)))
                }
            },
            label = "subPage",
        ) { page ->
            if (page != null) {
                CompositionLocalProvider(
                    LocalGlassScene provides if (page == AppPage.SETTINGS) {
                        GlassScene.SETTINGS_CARDS
                    } else {
                        GlassScene.SUB_PAGE_CARDS
                    },
                    LocalSubPageGlass provides liquidGlass,
                    LocalSubPageBackdrop provides backdrop,
                ) {
                    when (page) {
                        AppPage.SETTINGS -> SettingsScreen(
                            viewModel = viewModel,
                            liquidGlass = liquidGlass,
                            backgroundSelection = backgroundSelection,
                            backgroundMask = backgroundMask,
                            backdrop = backdrop,
                            onBack = { closePage() },
                            onOpenGlassLab = { pushPage(AppPage.GLASS_LAB) },
                            onOpenBackground = { pushPage(AppPage.BACKGROUND) },
                            onOpenStorage = { pushPage(AppPage.STORAGE) },
                            onOpenAbout = { pushPage(AppPage.ABOUT) },
                        )
                        AppPage.STORAGE -> StorageScreen(
                            onBack = { closePage() },
                            liquidGlass = liquidGlass,
                            hasBackground = backgroundSelection.isNotBlank(),
                            backdrop = backdrop,
                        )
                        AppPage.GLASS_LAB -> GlassLabScreen(
                            onBack = { closePage() },
                            backgroundSelection = backgroundSelection,
                            backgroundBlur = backgroundBlur,
                            backgroundMask = backgroundMask,
                            store = store,
                        )
                        AppPage.BACKGROUND -> BackgroundScreen(
                            store = store,
                            selection = backgroundSelection,
                            onSelectionChange = {
                                backgroundSelection = it
                                store.backgroundSelection = it
                            },
                            blur = backgroundBlur,
                            onBlurChange = {
                                backgroundBlur = it
                                store.backgroundBlur = it
                            },
                            mask = backgroundMask,
                            onMaskChange = {
                                backgroundMask = it
                                store.backgroundMask = it
                            },
                            onBack = { closePage() },
                        )
                        AppPage.ABOUT -> AboutScreen(
                            viewModel = viewModel,
                            onBack = { closePage() },
                            liquidGlass = liquidGlass,
                            hasBackground = hasBackground,
                            backdrop = backdrop,
                        )
                        AppPage.RULES -> RulesScreen(
                            onBack = { closePage() },
                            liquidGlass = liquidGlass,
                            hasBackground = hasBackground,
                            backdrop = backdrop,
                        )
                        AppPage.SEARCH -> SearchScreen(
                            viewModel = viewModel,
                            liquidGlass = liquidGlass,
                            hasBackground = hasBackground,
                            backdrop = backdrop,
                            onBack = { closePage() },
                        )
                        AppPage.RANDOM_DRAW -> RandomToolScreen(
                            viewModel = viewModel,
                            liquidGlass = liquidGlass,
                            hasBackground = hasBackground,
                            backdrop = backdrop,
                            onBack = { closePage() },
                        )
                        AppPage.PUSH_SIMULATOR -> PushSimulatorScreen(
                            viewModel = viewModel,
                            liquidGlass = liquidGlass,
                            hasBackground = hasBackground,
                            backdrop = backdrop,
                            onBack = { closePage() },
                        )
                        AppPage.CHART_TOOL -> ChartToolScreen(
                            liquidGlass = liquidGlass,
                            hasBackground = hasBackground,
                            backdrop = backdrop,
                            onBack = { closePage() },
                        )
                        AppPage.TERM_DICTIONARY -> TermDictionaryScreen(
                            liquidGlass = liquidGlass,
                            hasBackground = hasBackground,
                            backdrop = backdrop,
                            onBack = { closePage() },
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = currentPage == null,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(180)) + slideInVertically(initialOffsetY = { it }),
            exit = fadeOut(tween(140)) + slideOutVertically(targetOffsetY = { it }),
        ) {
            CapsuleBottomBar(
                pagerState = rootPagerState,
                onTabSelected = ::selectRootTab,
                onOpenSettings = { openRootPage(AppPage.SETTINGS) },
                liquidGlass = liquidGlass,
                backdrop = dockBackdrop,
            )
        }

        TapTapLoginDialog(viewModel)

        // Rendered at the root so automatic startup checks can prompt on any page.
        UpdateDialog(viewModel)
    }
}
