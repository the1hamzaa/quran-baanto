package com.example.ui.streak

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.quran.QuranPageMapper
import com.example.ui.viewmodel.StreakViewModel
import kotlinx.coroutines.launch

private sealed interface ProgressSubScreen {
    data object None : ProgressSubScreen
    data class CreatePlan(val kind: com.example.domain.PlanEngine.Kind? = null) : ProgressSubScreen
    data class PlanDetail(val planId: Long) : ProgressSubScreen
    data class TestMyself(val planId: Long) : ProgressSubScreen
    data object WeeklyReview : ProgressSubScreen
    data object CreateCircle : ProgressSubScreen
    data object JoinCircle : ProgressSubScreen
    data class CircleDetail(val circleId: Long) : ProgressSubScreen
}

/**
 * Progress Root Screen (Streak · Plans · Circles)
 * Hosts:
 * 1. StartStreakScreen onboarding when streak has not been started or dismissed yet.
 * 2. 3-page HorizontalPager: Page 0 = StreakPage, Page 1 = PlansPage, Page 2 = CirclesPage.
 * 3. Full-screen Create/Join/Detail sub-screens with BackHandler support.
 */
@Composable
fun JourneyScreen(
    streakViewModel: StreakViewModel,
    currentBookmarkPage: Int = 1,
    // Where the reader last was, anywhere in the Quran (null: never read yet -> Al-Fatihah).
    lastRead: com.example.data.quran.LastReadBookmark? = null,
    onContinueReading: (paraNum: Int, surahNum: Int?, ayahNum: Int?) -> Unit,
    onOpenSurahReader: (surahNum: Int) -> Unit = { onContinueReading(1, it, 1) },
    onDismissOnboarding: () -> Unit = {},
    onFullscreenOverlayChanged: (Boolean) -> Unit = {},
    onCharcoalStateChanged: (Boolean) -> Unit = {},
    onOpenPath: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val streak by streakViewModel.streakState.collectAsStateWithLifecycle()
    val todayLog by streakViewModel.todayLog.collectAsStateWithLifecycle()
    val recentLogs by streakViewModel.recentLogsState.collectAsStateWithLifecycle()
    val weekDays = remember(streak, recentLogs, todayLog) {
        com.example.ui.components.weekDayItems(streak, recentLogs, todayLog)
    }
    val activePlans by streakViewModel.activePlansState.collectAsStateWithLifecycle()
    val pagesByDate by streakViewModel.pagesByDate.collectAsStateWithLifecycle()
    val allLogs by streakViewModel.allLogs.collectAsStateWithLifecycle()
    val circles by streakViewModel.streakCirclesState.collectAsStateWithLifecycle()
    val allCircleMembers by streakViewModel.allCircleMembersState.collectAsStateWithLifecycle()
    val userProfileName by streakViewModel.userProfileName.collectAsStateWithLifecycle()

    // Streak freeze: earned by watching ads (one free a month when no ad can be shown).
    var showFreezeDialog by remember { mutableStateOf(false) }
    val adWatchStatus by streakViewModel.adWatchStatus.collectAsStateWithLifecycle()
    if (showFreezeDialog) {
        val freezeStatus by streakViewModel.streakStatus.collectAsStateWithLifecycle()
        StreakFreezeDialog(
            streak = streak,
            adStatus = adWatchStatus,
            canSaveDays = (freezeStatus as? com.example.domain.StreakRules.Status.FreezeCanSave)?.days,
            onUseFreeze = {
                streakViewModel.useStreakFreeze()
                showFreezeDialog = false
            },
            onWatchAd = {
                var c: android.content.Context = context
                while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
                streakViewModel.watchRewardedAdForFreeze(
                    activity = c as? android.app.Activity,
                    onSuccess = { },
                    onAdNotReady = { }
                )
            },
            onDismiss = {
                streakViewModel.clearAdStatus()
                showFreezeDialog = false
            }
        )
    }

    // Circles show everyone's name, so creating or joining one needs a name first.
    var pendingNameAction by remember { mutableStateOf<((String) -> Unit)?>(null) }
    val withName: ((String) -> Unit) -> Unit = { action ->
        val current = userProfileName.trim()
        if (current.isNotBlank()) action(current) else pendingNameAction = action
    }
    pendingNameAction?.let { action ->
        com.example.ui.distribution.OnlineRoomNameDialog(
            onSave = { name ->
                streakViewModel.setUserProfileName(name)
                pendingNameAction = null
                action(name)
            },
            onLeave = { pendingNameAction = null }
        )
    }

    val todayPagesRead = todayLog?.pagesReadCount ?: 0

    var subScreen by remember { mutableStateOf<ProgressSubScreen>(ProgressSubScreen.None) }

    // A tapped circle invite link opens the join screen with the code filled in.
    val pendingInvite by com.example.util.InviteLinks.pending.collectAsStateWithLifecycle()
    var joinCirclePrefill by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(pendingInvite) {
        val code = pendingInvite
        if (code != null && com.example.util.InviteLinks.isCircleCode(code)) {
            joinCirclePrefill = code
            subScreen = ProgressSubScreen.JoinCircle
            com.example.util.InviteLinks.consumePending()
        }
    }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })

    // "Read now" and "Continue": exactly where the reader stopped, or Al-Fatihah if never.
    val openReaderAtLastPosition: () -> Unit = {
        val bm = lastRead
        if (bm != null && bm.surahNumber > 0) {
            val para = if (bm.mode == com.example.data.quran.ReadMode.PARA) bm.id
                else com.example.data.quran.QuranPageMapper.getJuzForPage(currentBookmarkPage)
            onContinueReading(para.coerceIn(1, 30), bm.surahNumber, bm.ayahNumber.coerceAtLeast(1))
        } else {
            onContinueReading(1, 1, 1)
        }
    }

    // Show Start a Streak onboarding if Streak entity has loaded and user hasn't opted in or dismissed yet
    val showStartOnboarding = streak != null &&
        streak?.isOptedIn == false &&
        streak?.hasDismissedStreakOnboarding == false &&
        subScreen == ProgressSubScreen.None

    LaunchedEffect(showStartOnboarding, subScreen) {
        onFullscreenOverlayChanged(showStartOnboarding || subScreen != ProgressSubScreen.None)
    }

    LaunchedEffect(pagerState.currentPage, showStartOnboarding, subScreen) {
        onCharcoalStateChanged(false)
    }

    BackHandler(enabled = subScreen != ProgressSubScreen.None) {
        subScreen = ProgressSubScreen.None
    }

    BackHandler(enabled = showStartOnboarding) {
        streakViewModel.dismissStreakOnboarding()
        onDismissOnboarding()
    }

    if (showStartOnboarding) {
        StartStreakScreen(
            onStartToday = {
                streakViewModel.optInToStreak()
                openReaderAtLastPosition()
            },
            onMaybeLater = {
                streakViewModel.dismissStreakOnboarding()
                onDismissOnboarding()
            }
        )
        return
    }

    AnimatedContent(
        targetState = subScreen,
        transitionSpec = {
            fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing)) togetherWith
                fadeOut(animationSpec = tween(150, easing = FastOutSlowInEasing))
        },
        label = "progress_subscreen_transition"
    ) { activeSubScreen ->
        when (activeSubScreen) {
            is ProgressSubScreen.CreatePlan -> {
                NewPlanWizard(
                    initialKind = activeSubScreen.kind,
                    currentPage = currentBookmarkPage,
                    onCreate = { spec ->
                        streakViewModel.createPlan(spec) { id ->
                            subScreen = ProgressSubScreen.PlanDetail(id)
                            scope.launch { pagerState.scrollToPage(1) }
                        }
                    },
                    onBack = { subScreen = ProgressSubScreen.None }
                )
            }

            is ProgressSubScreen.PlanDetail -> {
                val plan = activePlans.firstOrNull { it.id == activeSubScreen.planId }
                if (plan == null) {
                    LaunchedEffect(activePlans) {
                        kotlinx.coroutines.delay(400)
                        if (activePlans.none { it.id == activeSubScreen.planId }) subScreen = ProgressSubScreen.None
                    }
                    Box(Modifier.fillMaxSize().background(com.example.ui.theme.QuranBaantoDesignSystem.colors.background))
                } else {
                    PlanDetailScreen(
                        plan = plan,
                        pagesToday = todayPagesRead,
                        pagesByDate = pagesByDate,
                        onBack = { subScreen = ProgressSubScreen.None },
                        onOpenPage = { page ->
                            val (s, a) = firstAyahOnPage(page)
                            onContinueReading(QuranPageMapper.getJuzForPage(page), s, a)
                        },
                        onOpenSurahAyah = { s, a ->
                            onContinueReading(QuranPageMapper.getJuzForPage(QuranPageMapper.getPageForAyah(s, a)), s, a)
                        },
                        onCheckIn = { learned -> streakViewModel.memoriseCheckIn(plan.id, learned) },
                        onTest = { subScreen = ProgressSubScreen.TestMyself(plan.id) },
                        onMarkRead = { streakViewModel.markRepeatRead(plan.id) },
                        onCatchUp = { mode, makeDefault, deficit -> streakViewModel.applyCatchUp(plan.id, mode, makeDefault, deficit) },
                        onReminders = { daily, minutes, night -> streakViewModel.updatePlanReminders(plan.id, daily, minutes, night) },
                        onDelete = {
                            streakViewModel.deletePlan(plan.id)
                            subScreen = ProgressSubScreen.None
                        }
                    )
                }
            }

            is ProgressSubScreen.TestMyself -> {
                val plan = activePlans.firstOrNull { it.id == activeSubScreen.planId }
                val surahNo = plan?.targetSurahNumber ?: 1
                val learned = plan?.memorisedAyahs ?: 0
                val verses by androidx.compose.runtime.produceState(emptyList<Pair<Int, String>>(), surahNo, learned) {
                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        val d = com.example.data.quran.QuranRepository.getSurahDetail(context, surahNo)
                        val upTo = learned.coerceAtMost(d.verses.size)
                        // The last ten learned ayahs, so a test stays short.
                        ((upTo - 9).coerceAtLeast(1)..upTo).map { it to d.verses[it - 1] }
                    }
                }
                BackHandler { subScreen = ProgressSubScreen.PlanDetail(activeSubScreen.planId) }
                TestMyselfScreen(
                    surahName = com.example.data.quran.SurahCatalog.getSurahInfo(surahNo).transliteration,
                    verses = verses,
                    onFinish = { solid, shaky ->
                        streakViewModel.recordTest(activeSubScreen.planId, solid, shaky)
                        subScreen = ProgressSubScreen.PlanDetail(activeSubScreen.planId)
                    },
                    onClose = { subScreen = ProgressSubScreen.PlanDetail(activeSubScreen.planId) }
                )
            }

            ProgressSubScreen.WeeklyReview -> {
                val today = java.time.LocalDate.now()
                val summaries = activePlans.map { it to com.example.domain.PlanEngine.summarise(it, today, todayPagesRead, com.example.domain.PlanEngine.doneDates(it).count { d -> d == today }) }
                WeeklyReviewScreen(
                    week = com.example.domain.PlanEngine.week(today, pagesByDate),
                    summaries = summaries,
                    goal = (todayLog?.targetPagesCount ?: 10).coerceAtLeast(1),
                    onBack = { subScreen = ProgressSubScreen.None },
                    onOpenPlan = { subScreen = ProgressSubScreen.PlanDetail(it) }
                )
            }

            ProgressSubScreen.CreateCircle -> {
                CreateCircleScreen(
                    generatePasscode = { name -> streakViewModel.generateCirclePasscode(name) },
                    onCreateCircle = { name, colorIndex, passcode, dailyPages -> withName { creatorName ->
                        streakViewModel.createStreakCircle(
                            name = name,
                            creatorName = creatorName,
                            colorIndex = colorIndex,
                            customPasscode = passcode,
                            dailyPages = dailyPages
                        ) { created ->
                            subScreen = ProgressSubScreen.CircleDetail(created.id)
                        }
                    }
                    },
                    onBack = { subScreen = ProgressSubScreen.None }
                )
            }

            ProgressSubScreen.JoinCircle -> {
                JoinCircleScreen(
                    existingCircles = circles,
                    allMembers = allCircleMembers,
                    todayPagesRead = todayPagesRead,
                    onJoinCircle = { passcode -> withName { memberName ->
                        streakViewModel.joinStreakCircle(
                            passcode = passcode,
                            memberName = memberName
                        ) { success, circleId, message ->
                            com.example.ui.components.AppNotes.show(message)
                            if (success && circleId != null) {
                                subScreen = ProgressSubScreen.CircleDetail(circleId)
                            }
                        }
                    } },
                    onBack = { subScreen = ProgressSubScreen.None; joinCirclePrefill = null },
                    initialCode = joinCirclePrefill
                )
            }

            is ProgressSubScreen.CircleDetail -> {
                val targetCircle = circles.firstOrNull { it.id == activeSubScreen.circleId }
                if (targetCircle == null) {
                    subScreen = ProgressSubScreen.None
                } else {
                    val circleMembers = remember(allCircleMembers, targetCircle.id) {
                        allCircleMembers.filter { it.circleId == targetCircle.id }
                    }
                    CircleDetailScreen(
                        circle = targetCircle,
                        members = circleMembers,
                        todayPagesRead = todayPagesRead,
                        onBack = { subScreen = ProgressSubScreen.None },
                        onReadNow = openReaderAtLastPosition,
                        onNudgeMember = { member -> streakViewModel.nudgeCircleMember(member.id) },
                        onDeleteCircle = {
                            streakViewModel.deleteCircle(targetCircle.id)
                            subScreen = ProgressSubScreen.None
                        },
                        onChangeGoal = { pages -> streakViewModel.setCircleDailyPages(targetCircle.id, pages) }
                    )
                }
            }

            ProgressSubScreen.None -> {
              androidx.compose.foundation.layout.Column(
                  Modifier
                      .fillMaxSize()
                      .background(com.example.ui.theme.QuranBaantoDesignSystem.colors.background)
                      .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars)
              ) {
                androidx.compose.foundation.layout.Column(Modifier.padding(start = 28.dp, end = 28.dp, top = 28.dp)) {
                  androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    androidx.compose.material3.Text(
                        "Progress",
                        fontFamily = com.example.ui.theme.FrauncesFontFamily,
                        fontSize = 40.sp,
                        lineHeight = 44.sp,
                        color = com.example.ui.theme.QuranBaantoDesignSystem.colors.text,
                        modifier = Modifier.weight(1f)
                    )
                    androidx.compose.animation.AnimatedVisibility(
                        visible = pagerState.currentPage == 1 && activePlans.isNotEmpty(),
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(120))
                    ) {
                        com.example.ui.components.CalmSmallButton(
                            text = "+ New plan",
                            onClick = { subScreen = ProgressSubScreen.CreatePlan() },
                            filled = true,
                            modifier = Modifier.testTag("plans_new_plan")
                        )
                    }
                  }
                    androidx.compose.foundation.layout.Spacer(Modifier.height(10.dp))
                    com.example.ui.components.CalmTabs(
                        tabs = listOf("Streak", "Plans", "Circles"),
                        selected = pagerState.currentPage,
                        onSelect = { scope.launch { pagerState.animateScrollToPage(it) } },
                        testTagPrefix = "progress_tab"
                    )
                }
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1
                ) { page ->
                    when (page) {
                        0 -> StreakPage(
                            streak = streak,
                            todayLog = todayLog,
                            onReadNow = openReaderAtLastPosition,
                            onStartStreak = {
                                streakViewModel.optInToStreak()
                                openReaderAtLastPosition()
                            },
                            onGoToPlans = {
                                scope.launch { pagerState.animateScrollToPage(1) }
                            },
                            onSelectPage = { targetPage ->
                                scope.launch { pagerState.animateScrollToPage(targetPage) }
                            },
                            onOpenFreeze = { showFreezeDialog = true },
                            weekDays = weekDays,
                            logs = allLogs,
                            onOpenPath = onOpenPath
                        )

                        1 -> PlansTab(
                            plans = activePlans,
                            pagesToday = todayPagesRead,
                            pagesByDate = pagesByDate,
                            onOpenPlan = { subScreen = ProgressSubScreen.PlanDetail(it) },
                            onOpenWeek = { subScreen = ProgressSubScreen.WeeklyReview },
                            onNewPlan = { subScreen = ProgressSubScreen.CreatePlan(it) }
                        )

                        else -> CirclesPage(
                            circles = circles,
                            allMembers = allCircleMembers,
                            todayPagesRead = todayPagesRead,
                            onCircleClick = { circleId ->
                                subScreen = ProgressSubScreen.CircleDetail(circleId)
                            },
                            onOpenCreateCircle = { subScreen = ProgressSubScreen.CreateCircle },
                            onOpenJoinCircle = { subScreen = ProgressSubScreen.JoinCircle },
                            onGoToPlans = {
                                scope.launch { pagerState.animateScrollToPage(1) }
                            },
                            onSelectPage = { targetPage ->
                                scope.launch { pagerState.animateScrollToPage(targetPage) }
                            }
                        )
                    }
                }
              }
            }
        }
    }
}
