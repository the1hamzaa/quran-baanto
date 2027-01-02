package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.db.DistributionType
import com.example.data.db.RoomMode
import com.example.data.quran.QuranPageMapper
import com.example.data.quran.ReadMode
import com.example.ui.components.BottomNav
import com.example.ui.distribution.CreateEditDistributionScreen
import com.example.ui.distribution.DistributionDetailScreen
import com.example.ui.distribution.DistributionListScreen
import com.example.ui.home.HomeScreen
import com.example.ui.navigation.BottomNavItem
import com.example.ui.quran.QuranListScreen
import com.example.ui.quran.QuranReaderScreen
import com.example.ui.settings.SettingsSheet
import com.example.ui.streak.JourneyScreen
import com.example.ui.theme.QuranBaantoDesignSystem
import com.example.ui.theme.QuranBaantoTheme
import com.example.ui.viewmodel.DistributionViewModel
import com.example.ui.viewmodel.QuranViewModel
import com.example.ui.viewmodel.StreakViewModel

private val TopLevelTabRoutes = setOf(
    BottomNavItem.Home.route,
    BottomNavItem.Quran.route,
    BottomNavItem.Distributions.route,
    BottomNavItem.Streaks.route
)

@Composable
fun MainScreen() {
    val quranViewModel: QuranViewModel = viewModel()
    val distributionViewModel: DistributionViewModel = viewModel()
    val streakViewModel: StreakViewModel = viewModel()
    val isDarkTheme by quranViewModel.isDarkTheme.collectAsState()
    var showSettingsSheet by remember { mutableStateOf(false) }

    var isDistributionFullscreen by remember { mutableStateOf(false) }
    var isProgressFullscreen by remember { mutableStateOf(false) }
    var isProgressOnCharcoal by remember { mutableStateOf(true) }

    val onboardingContext = androidx.compose.ui.platform.LocalContext.current
    var showOnboarding by remember {
        mutableStateOf(com.example.ui.onboarding.OnboardingState.shouldShow(onboardingContext))
    }

    val keyboardFocus = androidx.compose.ui.platform.LocalFocusManager.current
    QuranBaantoTheme(darkTheme = isDarkTheme) {
        if (showOnboarding) {
            val savedName by distributionViewModel.userProfileName.collectAsState()
            com.example.ui.onboarding.OnboardingScreen(initialName = savedName) { name, wantsStreak ->
                if (name.isNotBlank()) distributionViewModel.setUserProfileName(name)
                if (wantsStreak) streakViewModel.optInToStreak()
                com.example.ui.onboarding.OnboardingState.markDone(onboardingContext)
                showOnboarding = false
            }
            return@QuranBaantoTheme
        }
        val colors = QuranBaantoDesignSystem.colors
        val navController = rememberNavController()

        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route

        val isTopLevelRoute = currentRoute in TopLevelTabRoutes
        val shouldShowBottomBar = isTopLevelRoute &&
            !(currentRoute == BottomNavItem.Distributions.route && isDistributionFullscreen) &&
            !(currentRoute == BottomNavItem.Streaks.route && isProgressFullscreen)

        val onCharcoalBottomBar = when (currentRoute) {
            BottomNavItem.Home.route -> false
            BottomNavItem.Streaks.route -> isProgressOnCharcoal
            else -> false
        }
        val streakCharcoalBg = if (colors.isDark) colors.background else Color(0xFF181611)
        val bottomBarContainerColor by animateColorAsState(
            targetValue = when (currentRoute) {
                BottomNavItem.Home.route -> colors.background
                BottomNavItem.Streaks.route -> if (isProgressOnCharcoal) streakCharcoalBg else colors.background
                else -> colors.background
            },
            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
            label = "persistent_bottom_bar_bg"
        )

        val navigateTopLevelTab: (String) -> Unit = { route ->
            if (currentRoute != route) {
                navController.navigate(route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }

        // A tapped invite link: go to the tab whose join screen will open with the code filled in.
        val pendingInvite by com.example.util.InviteLinks.pending.collectAsState()
        LaunchedEffect(pendingInvite) {
            val code = pendingInvite ?: return@LaunchedEffect
            navigateTopLevelTab(
                if (com.example.util.InviteLinks.isCircleCode(code)) BottomNavItem.Streaks.route
                else BottomNavItem.Distributions.route
            )
        }

        // A tapped notification: open the room, the reader at the last place, or Progress.
        val pendingOpen by com.example.util.NotificationLinks.pending.collectAsState()
        LaunchedEffect(pendingOpen) {
            val where = pendingOpen ?: return@LaunchedEffect
            com.example.util.NotificationLinks.consume()
            when {
                where.startsWith("room:") -> where.removePrefix("room:").toLongOrNull()?.let { navController.navigate("distribution_detail/$it") }
                where == "progress" -> navigateTopLevelTab(BottomNavItem.Streaks.route)
                where == "read" -> {
                    val b = quranViewModel.lastReadBookmark.value
                    if (b == null) {
                        quranViewModel.selectSurah(1)
                        navController.navigate("quran_reader_surah/1")
                    } else if (b.mode == com.example.data.quran.ReadMode.PARA) {
                        quranViewModel.selectPara(b.id, b.ayahNumber, b.surahNumber)
                        navController.navigate("quran_reader_para/${b.id}")
                    } else {
                        quranViewModel.selectSurah(b.id, b.ayahNumber)
                        navController.navigate("quran_reader_surah/${b.id}")
                    }
                }
            }
        }

        // New-version prompt, or a blocking screen when this version is too old.
        com.example.ui.components.UpdateGate()
        // Optional server-support ad offered after creating or joining an online room.
        com.example.ui.components.ServerSupportDialogs()
        // Back in the app: pick up a new day, re-check the streak, offer the freeze if it can help.
        androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
            streakViewModel.onAppResumed()
            onPauseOrDispose { }
        }
        com.example.ui.streak.StreakFreezePrompt(streakViewModel)
        // Your path and new tiles (4.2): full screen, above everything.
        var showPath by remember { mutableStateOf(false) }
        run {
            val streakNow by streakViewModel.streakState.collectAsState()
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val current = streakNow?.currentStreakDays ?: 0
            val longest = maxOf(streakNow?.longestStreakDays ?: 0, current)
            val earned = com.example.ui.streak.Tiles.earned(longest)
            var milestone by remember { mutableStateOf<Int?>(null) }
            LaunchedEffect(streakNow?.isOptedIn, earned) {
                if (streakNow == null || streakNow?.isOptedIn != true) return@LaunchedEffect
                val seen = com.example.ui.streak.Tiles.seenCount(ctx)
                // First look after updating: tiles already earned arrive quietly, without a pop-up each.
                if (seen < 0) com.example.ui.streak.Tiles.markSeen(ctx, earned)
                else if (earned > seen) milestone = earned - 1
            }
            val fullScreen = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
            milestone?.let { idx ->
                androidx.compose.ui.window.Dialog(onDismissRequest = { com.example.ui.streak.Tiles.markSeen(ctx, earned); milestone = null }, properties = fullScreen) {
                    com.example.ui.streak.MilestoneScreen(
                        index = idx, current = current,
                        onSeePath = { com.example.ui.streak.Tiles.markSeen(ctx, earned); milestone = null; showPath = true },
                        onClose = { com.example.ui.streak.Tiles.markSeen(ctx, earned); milestone = null }
                    )
                }
            }
            if (showPath) {
                androidx.compose.ui.window.Dialog(onDismissRequest = { showPath = false }, properties = fullScreen) {
                    com.example.ui.streak.PathLadderScreen(longest = longest, current = current, onBack = { showPath = false })
                }
            }
        }
        run {
            val streakNow by streakViewModel.streakState.collectAsState()
            val roomsNow by distributionViewModel.distributions.collectAsState()
            val circlesNow by streakViewModel.streakCirclesState.collectAsState()
            com.example.ui.components.NotificationAsk(
                needed = (streakNow?.isOptedIn == true && (streakNow?.currentStreakDays ?: 0) >= 1) ||
                    roomsNow.any { it.isOnline } || circlesNow.any { it.isOnline }
            )
        }

        androidx.compose.runtime.CompositionLocalProvider(
            com.example.ui.profile.LocalOpenProfile provides { other ->
                com.example.ui.profile.ProfileLinks.other = other
                navController.navigate("profile_other")
            }
        ) {
        Scaffold(
            bottomBar = {
                AnimatedVisibility(
                    visible = shouldShowBottomBar,
                    enter = fadeIn(animationSpec = tween(180)),
                    exit = fadeOut(animationSpec = tween(130))
                ) {
                    Surface(color = bottomBarContainerColor) {
                        BottomNav(
                            currentRoute = currentRoute ?: BottomNavItem.Home.route,
                            onCharcoal = onCharcoalBottomBar,
                            onNavigate = navigateTopLevelTab
                        )
                    }
                }
            },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxSize()
                // Tapping anywhere that isn't a button or field closes the keyboard.
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { keyboardFocus.clearFocus() })
                }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = BottomNavItem.Home.route,
                enterTransition = {
                    val targetIsTab = targetState.destination.route in TopLevelTabRoutes
                    val initialIsTab = initialState.destination.route in TopLevelTabRoutes
                    if (targetState.destination.route?.startsWith("distribution_detail") == true &&
                        com.example.ui.components.RoomOpenOrigin.isFresh()
                    ) {
                        // The room itself animates (it grows from the tapped row).
                        fadeIn(animationSpec = tween(1))
                    } else if (targetIsTab && initialIsTab) {
                        fadeIn(animationSpec = tween(220, easing = FastOutSlowInEasing)) +
                            scaleIn(
                                initialScale = 0.985f,
                                animationSpec = tween(220, easing = FastOutSlowInEasing)
                            )
                    } else {
                        slideInHorizontally(
                            initialOffsetX = { it / 6 },
                            animationSpec = tween(260, easing = FastOutSlowInEasing)
                        ) + fadeIn(animationSpec = tween(220))
                    }
                },
                exitTransition = {
                    val targetIsTab = targetState.destination.route in TopLevelTabRoutes
                    val initialIsTab = initialState.destination.route in TopLevelTabRoutes
                    if (targetState.destination.route?.startsWith("distribution_detail") == true &&
                        com.example.ui.components.RoomOpenOrigin.isFresh()
                    ) {
                        // The room grows over the list; the list stays put underneath.
                        fadeOut(animationSpec = tween(420, delayMillis = 300))
                    } else if (targetIsTab && initialIsTab) {
                        fadeOut(animationSpec = tween(140, easing = FastOutLinearInEasing))
                    } else {
                        slideOutHorizontally(
                            targetOffsetX = { -it / 8 },
                            animationSpec = tween(220, easing = FastOutSlowInEasing)
                        ) + fadeOut(animationSpec = tween(160))
                    }
                },
                popEnterTransition = {
                    val targetIsTab = targetState.destination.route in TopLevelTabRoutes
                    val initialIsTab = initialState.destination.route in TopLevelTabRoutes
                    if (targetIsTab && initialIsTab) {
                        fadeIn(animationSpec = tween(220, easing = FastOutSlowInEasing)) +
                            scaleIn(
                                initialScale = 0.985f,
                                animationSpec = tween(220, easing = FastOutSlowInEasing)
                            )
                    } else {
                        slideInHorizontally(
                            initialOffsetX = { -it / 8 },
                            animationSpec = tween(240, easing = FastOutSlowInEasing)
                        ) + fadeIn(animationSpec = tween(200))
                    }
                },
                popExitTransition = {
                    val targetIsTab = targetState.destination.route in TopLevelTabRoutes
                    val initialIsTab = initialState.destination.route in TopLevelTabRoutes
                    if (targetIsTab && initialIsTab) {
                        fadeOut(animationSpec = tween(140, easing = FastOutLinearInEasing))
                    } else {
                        slideOutHorizontally(
                            targetOffsetX = { it / 6 },
                            animationSpec = tween(240, easing = FastOutSlowInEasing)
                        ) + fadeOut(animationSpec = tween(180))
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding())
            ) {
                // Home Screen
                composable(BottomNavItem.Home.route) {
                    HomeScreen(
                        distributionViewModel = distributionViewModel,
                        quranViewModel = quranViewModel,
                        streakViewModel = streakViewModel,
                        onNavigateToStreaks = { navigateTopLevelTab(BottomNavItem.Streaks.route) },
                        onSeeAllRooms = { navigateTopLevelTab(BottomNavItem.Distributions.route) },
                        onCreateNewDistribution = { type ->
                            navController.navigate("create_edit_distribution?type=${type.name}")
                        },
                        onOpenDistributionDetail = { distId ->
                            navController.navigate("distribution_detail/$distId")
                        },
                        onOpenParaReader = { paraNum, targetAyah, targetSurah ->
                            quranViewModel.selectPara(paraNum, targetAyah, targetSurah)
                            navController.navigate("quran_reader_para/$paraNum")
                        },
                        onOpenSurahReader = { surahNum, targetAyah ->
                            quranViewModel.selectSurah(surahNum, targetAyah)
                            navController.navigate("quran_reader_surah/$surahNum")
                        },
                        onOpenSettings = { showSettingsSheet = true },
                        onOpenProfile = { navController.navigate("profile") }
                    )
                }

                composable("profile") {
                    com.example.ui.profile.MyProfileScreen(
                        onBack = { navController.popBackStack() },
                        onOpenSettings = { showSettingsSheet = true },
                        onOpenPath = { showPath = true }
                    )
                }
                composable("profile_other") {
                    com.example.ui.profile.OtherProfileScreen(onBack = { navController.popBackStack() })
                }

                // Qur'an List Screen
                composable(BottomNavItem.Quran.route) {
                    QuranListScreen(
                        quranViewModel = quranViewModel,
                        onOpenParaReader = { paraNum ->
                            if (quranViewModel.selectedParaNumber.value != paraNum || quranViewModel.targetScrollAyah.value == null) {
                                quranViewModel.selectPara(paraNum)
                            }
                            navController.navigate("quran_reader_para/$paraNum")
                        },
                        onOpenSurahReader = { surahNum ->
                            if (quranViewModel.selectedSurahNumber.value != surahNum || quranViewModel.targetScrollAyah.value == null) {
                                quranViewModel.selectSurah(surahNum)
                            }
                            navController.navigate("quran_reader_surah/$surahNum")
                        },
                        onOpenBookmark = { b ->
                            if (b.mode == com.example.data.quran.ReadMode.PARA) {
                                quranViewModel.selectPara(b.id, b.ayahNumber, b.surahNumber)
                                navController.navigate("quran_reader_para/${b.id}")
                            } else {
                                quranViewModel.selectSurah(b.id, b.ayahNumber)
                                navController.navigate("quran_reader_surah/${b.id}")
                            }
                        }
                    )
                }

                // Qur'an Reader Screens (Para and Surah)
                composable(
                    route = "quran_reader_para/{paraNum}",
                    arguments = listOf(navArgument("paraNum") { type = NavType.IntType })
                ) { backStackEntry ->
                    val paraNum = backStackEntry.arguments?.getInt("paraNum") ?: 1
                    LaunchedEffect(paraNum) {
                        if (quranViewModel.selectedParaNumber.value != paraNum) {
                            quranViewModel.selectPara(paraNum)
                        }
                    }
                    val readerTodayLog by streakViewModel.todayLog.collectAsState()
                    QuranReaderScreen(
                        quranViewModel = quranViewModel,
                        onBack = { navController.popBackStack() },
                        pagesToday = readerTodayLog?.pagesReadCount ?: 0,
                        dailyGoal = (readerTodayLog?.targetPagesCount ?: 10).coerceAtLeast(1),
                        onOpenAllSaved = {
                            navController.popBackStack()
                            navController.navigate(BottomNavItem.Quran.route) { launchSingleTop = true }
                        },
                        onAyahRead = { sNum, aNum, pNum, sName ->
                            streakViewModel.recordAyahRecitation(1, sNum, aNum, pNum, sName)
                        }
                    )
                }

                composable(
                    route = "quran_reader_surah/{surahNum}",
                    arguments = listOf(navArgument("surahNum") { type = NavType.IntType })
                ) { backStackEntry ->
                    val surahNum = backStackEntry.arguments?.getInt("surahNum") ?: 1
                    LaunchedEffect(surahNum) {
                        if (quranViewModel.selectedSurahNumber.value != surahNum) {
                            quranViewModel.selectSurah(surahNum)
                        }
                    }
                    val readerTodayLog by streakViewModel.todayLog.collectAsState()
                    QuranReaderScreen(
                        quranViewModel = quranViewModel,
                        onBack = { navController.popBackStack() },
                        pagesToday = readerTodayLog?.pagesReadCount ?: 0,
                        dailyGoal = (readerTodayLog?.targetPagesCount ?: 10).coerceAtLeast(1),
                        onOpenAllSaved = {
                            navController.popBackStack()
                            navController.navigate(BottomNavItem.Quran.route) { launchSingleTop = true }
                        },
                        onAyahRead = { sNum, aNum, pNum, sName ->
                            streakViewModel.recordAyahRecitation(1, sNum, aNum, pNum, sName)
                        }
                    )
                }

                // Distributions List Screen
                composable(BottomNavItem.Distributions.route) {
                    DistributionListScreen(
                        distributionViewModel = distributionViewModel,
                        onCreateNewDistribution = { type, mode ->
                            navController.navigate("create_edit_distribution?type=${type.name}&mode=${mode.name}")
                        },
                        onOpenDistributionDetail = { distId ->
                            navController.navigate("distribution_detail/$distId")
                        },
                        onFullscreenOverlayChanged = { isOpen ->
                            isDistributionFullscreen = isOpen
                        }
                    )
                }

                // Streaks & Plans Journey Screen
                composable(BottomNavItem.Streaks.route) {
                    val lastBookmark by quranViewModel.lastReadBookmark.collectAsState()
                    val bookmarkPage = remember(lastBookmark) {
                        val bm = lastBookmark
                        if (bm != null && bm.surahNumber > 0) {
                            QuranPageMapper.getPageForAyah(
                                surahNumber = bm.surahNumber,
                                ayahNumber = bm.ayahNumber.coerceAtLeast(1),
                                paraNumberHint = if (bm.mode == ReadMode.PARA) bm.id else 1
                            )
                        } else {
                            1
                        }
                    }
                    JourneyScreen(
                        streakViewModel = streakViewModel,
                        onOpenPath = { showPath = true },
                        currentBookmarkPage = bookmarkPage,
                        lastRead = lastBookmark,
                        onContinueReading = { paraNum, surahNum, ayahNum ->
                            quranViewModel.selectPara(
                                paraNumber = paraNum,
                                targetAyah = ayahNum,
                                targetSurah = surahNum
                            )
                            navController.navigate("quran_reader_para/$paraNum")
                        },
                        onOpenSurahReader = { surahNum ->
                            quranViewModel.selectSurah(surahNum)
                            navController.navigate("quran_reader_surah/$surahNum")
                        },
                        onDismissOnboarding = {
                            navigateTopLevelTab(BottomNavItem.Home.route)
                        },
                        onFullscreenOverlayChanged = { isOpen ->
                            isProgressFullscreen = isOpen
                        },
                        onCharcoalStateChanged = { isCharcoal ->
                            isProgressOnCharcoal = isCharcoal
                        }
                    )
                }

                // Distribution Detail Screen
                composable(
                    route = "distribution_detail/{distId}",
                    arguments = listOf(navArgument("distId") { type = NavType.LongType })
                ) { backStackEntry ->
                    val distId = backStackEntry.arguments?.getLong("distId") ?: 0L
                    DistributionDetailScreen(
                        distributionId = distId,
                        distributionViewModel = distributionViewModel,
                        onOpenRoom = { newId ->
                            navController.popBackStack()
                            navController.navigate("distribution_detail/$newId") { launchSingleTop = true }
                        },
                        onEditDistribution = { idToEdit ->
                            navController.navigate("create_edit_distribution?distId=$idToEdit")
                        },
                        onOpenParaReader = { paraNum ->
                            quranViewModel.selectPara(paraNum)
                            navController.navigate("quran_reader_para/$paraNum")
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                // Create or Edit Distribution Screen
                composable(
                    route = "create_edit_distribution?distId={distId}&type={type}&mode={mode}",
                    arguments = listOf(
                        navArgument("distId") {
                            type = NavType.LongType
                            defaultValue = -1L
                        },
                        navArgument("type") {
                            type = NavType.StringType
                            defaultValue = "KHATM"
                        },
                        navArgument("mode") {
                            type = NavType.StringType
                            defaultValue = "LOCAL"
                        }
                    )
                ) { backStackEntry ->
                    val rawDistId = backStackEntry.arguments?.getLong("distId") ?: -1L
                    val distId = if (rawDistId == -1L) null else rawDistId
                    val typeString = backStackEntry.arguments?.getString("type") ?: "KHATM"
                    val modeString = backStackEntry.arguments?.getString("mode") ?: "LOCAL"
                    val initialType = try {
                        DistributionType.valueOf(typeString)
                    } catch (e: Exception) {
                        DistributionType.KHATM
                    }
                    val initialMode = try {
                        RoomMode.valueOf(modeString)
                    } catch (e: Exception) {
                        RoomMode.LOCAL
                    }

                    CreateEditDistributionScreen(
                        distributionId = distId,
                        initialType = initialType,
                        initialRoomMode = initialMode,
                        distributionViewModel = distributionViewModel,
                        onSaved = { savedId ->
                            navController.popBackStack()
                            navController.navigate("distribution_detail/$savedId") {
                                launchSingleTop = true
                            }
                        },
                        onNavigateBack = { navController.popBackStack() }
                    )
                }
            }

            if (showSettingsSheet) {
                SettingsSheet(
                    isDarkTheme = isDarkTheme,
                    onToggleDarkTheme = { quranViewModel.setDarkTheme(it) },
                    onDismiss = { showSettingsSheet = false },
                    quranViewModel = quranViewModel,
                    distributionViewModel = distributionViewModel
                )
            }

            // The app's own alerts (replaces grey toasts), sliding in from the top.
            com.example.ui.components.AppNoteHost()
        }
        }
    }
}
