package com.example

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.performClick
import androidx.compose.foundation.background
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import com.example.data.StreakRepository
import com.example.data.db.AppDatabase
import com.example.data.db.DistributionEntity
import com.example.data.db.DistributionType
import com.example.data.db.ParticipantEntity
import com.example.data.db.RoomMode
import com.example.data.db.StreakCircleEntity
import com.example.data.db.StreakCircleMemberEntity
import com.example.data.firebase.FirebaseCoreManager
import com.example.data.preferences.UserPreferencesDataStore
import com.example.ui.distribution.CreateEditDistributionScreen
import com.example.ui.distribution.DistributionDetailScreen
import com.example.ui.distribution.DistributionListScreen
import com.example.ui.distribution.JoinDistributionScreen
import com.example.ui.home.HomeScreen
import com.example.ui.quran.QuranListScreen
import com.example.ui.quran.QuranReaderScreen
import com.example.ui.streak.CircleDetailScreen
import com.example.ui.streak.CirclesPage
import com.example.ui.streak.CreateCircleScreen
import com.example.ui.streak.JoinCircleScreen
import com.example.ui.streak.JourneyScreen
import com.example.ui.theme.QuranBaantoTheme
import com.example.ui.viewmodel.DistributionViewModel
import com.example.ui.viewmodel.QuranViewModel
import com.example.ui.viewmodel.StreakViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Draws every main screen as a PNG so layout problems (overlaps, clipped or badly wrapped text)
 * can be reviewed without a phone. Not an assertion test: it only fails if a screen crashes.
 *
 * Variants: a small phone with large text (the hardest case), a normal phone, dark mode, and a
 * tall view that shows a whole page at once. Output: app/build/screenshots/<variant>/<screen>.png
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class ScreenshotSweepTest(
    private val variant: String,
    private val qualifiers: String,
    private val fontScale: Float,
    private val dark: Boolean
) {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun variants(): List<Array<Any>> = listOf(
            arrayOf("small-largetext", "w360dp-h740dp-xhdpi", 1.3f, false),
            arrayOf("normal", "w412dp-h915dp-xhdpi", 1.0f, false),
            arrayOf("dark", "w412dp-h915dp-xhdpi", 1.0f, true),
            arrayOf("tall", "w412dp-h2400dp-mdpi", 1.0f, false),
        )
    }

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private val outDir by lazy { File("build/screenshots/$variant").apply { mkdirs() } }

    private var oneTimeId = 0L
    private var monthlyId = 0L
    private var amalId = 0L
    private var localId = 0L
    private var circleId = 0L

    @Before
    fun setup() {
        RuntimeEnvironment.setQualifiers(qualifiers)
        RuntimeEnvironment.setFontScale(fontScale)
        FirebaseCoreManager.setCloudDisabledForTesting(true)
        com.example.util.NetworkStatus.setForTest(true)
        app = ApplicationProvider.getApplicationContext<Context>() as Application
        com.example.data.quran.Translations.resetForTest()
        File(app.filesDir, "translations").deleteRecursively()
        app.getSharedPreferences("quran_translation_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        db = AppDatabase.getDatabase(app)
        runBlocking(Dispatchers.IO) { seed() }
    }

    @After
    fun tearDown() {
        FirebaseCoreManager.setCloudDisabledForTesting(false)
        com.example.util.NetworkStatus.setForTest(true)
        com.example.data.quran.Translations.resetForTest()
    }

    /** Made-up meanings of different lengths, only for laying out the screen. */
    private fun sampleTranslation(rtl: Boolean): List<List<com.example.data.quran.AyahTranslation>> {
        val en = listOf(
            "A short line of meaning.",
            "A longer meaning that runs over two or three lines, so the screen shows how wrapped translation text sits under the Arabic.",
            "A middle-length meaning with a note attached [1].",
            "Another meaning, shown in the chosen language under the ayah."
        )
        val ur = listOf(
            "یہ ترجمے کی ایک مختصر سطر ہے۔",
            "یہ ایک لمبا ترجمہ ہے جو دو یا تین سطروں میں جاتا ہے تاکہ معلوم ہو کہ عربی کے نیچے کیسا لگتا ہے۔",
            "درمیانی لمبائی کا ترجمہ، ایک نوٹ کے ساتھ [1]۔"
        )
        val pool = if (rtl) ur else en
        return List(114) { s -> List(if (s == 1) 286 else 300) { a ->
            val t = pool[(a + s) % pool.size]
            com.example.data.quran.AyahTranslation(t, if (t.contains("[1]")) "[1] A note from the translator about this ayah." else "")
        } }
    }

    private suspend fun seed() {
        db.clearAllTables()
        UserPreferencesDataStore.getInstance(app).setUserProfileName("Hamza")
        val dao = db.distributionDao()

        // Online One-Time Khatm: I have paras 1-2, Dad has 3, Grandma (my guest) has 5.
        oneTimeId = dao.insertFullDistribution(
            DistributionEntity(
                name = "Khatm for Nana Abbu", type = DistributionType.ONE_TIME_KHATM,
                roomMode = RoomMode.ONLINE, roomPasscode = "QBO-AB12CD34", totalTarget = 30,
                startYear = 2026, startMonth = 12, isHost = true
            ),
            listOf(
                para(1, "Hamza", mine = true, done = true),
                para(2, "Hamza", mine = true),
                para(3, "Abbas", mine = false, done = true),
                para(4, "Fatima Abdul-Rahman", mine = false),
                para(5, "Grandma", mine = true, guest = true),
            )
        )
        monthlyId = dao.insertFullDistribution(
            DistributionEntity(
                name = "Family monthly khatm", type = DistributionType.KHATM,
                roomMode = RoomMode.ONLINE, roomPasscode = "QBM-EF56GH78", totalTarget = 30,
                startYear = 2026, startMonth = 12, isHost = false
            ),
            listOf(
                ParticipantEntity(distributionId = 0, name = "Hamza", allocatedCount = 2, displayOrder = 1, specificParaNumber = 1, ownedByMe = true),
                ParticipantEntity(distributionId = 0, name = "Abbas", allocatedCount = 3, displayOrder = 3, specificParaNumber = 3, ownedByMe = false),
                ParticipantEntity(distributionId = 0, name = "Muhammad Ibrahim Siddiqui", allocatedCount = 5, displayOrder = 6, specificParaNumber = 6, ownedByMe = false),
            )
        )
        amalId = dao.insertFullDistribution(
            DistributionEntity(
                name = "100,000 Durood for Ramadan", type = DistributionType.AMAL,
                roomMode = RoomMode.ONLINE, roomPasscode = "QBA-JK90LM12", totalTarget = 100000,
                startYear = 2026, startMonth = 12, isHost = true
            ),
            listOf(
                ParticipantEntity(distributionId = 0, name = "Hamza", allocatedCount = 5000, completedCount = 1200, displayOrder = 1, ownedByMe = true),
                ParticipantEntity(distributionId = 0, name = "Abbas", allocatedCount = 20000, completedCount = 20000, isCompleted = true, displayOrder = 2, ownedByMe = false),
            )
        )
        localId = dao.insertFullDistribution(
            DistributionEntity(
                name = "Home khatm", type = DistributionType.KHATM, roomMode = RoomMode.LOCAL,
                startYear = 2026, startMonth = 12, isHost = true
            ),
            listOf(
                ParticipantEntity(distributionId = 0, name = "Hamza", allocatedCount = 10, displayOrder = 1),
                ParticipantEntity(distributionId = 0, name = "Ammi", allocatedCount = 10, displayOrder = 2),
                ParticipantEntity(distributionId = 0, name = "Abbu", allocatedCount = 10, displayOrder = 3),
            )
        )

        val streakDao = db.streakDao()
        val streakRepo = StreakRepository(streakDao)
        streakRepo.optInToStreak()
        streakRepo.createFinishQuranPlan(durationDays = 60)
        circleId = streakDao.insertCircle(
            StreakCircleEntity(name = "Cousins reading circle", roomPasscode = "QBC-ABCD2345", hostName = "Hamza", collectiveStreakDays = 12, lastEvaluatedDate = java.time.LocalDate.now().toString())
        )
        streakDao.insertMember(StreakCircleMemberEntity(circleId = circleId, memberName = "Hamza", isHost = true, isCurrentUser = true, currentStreakDays = 12, hasCompletedToday = true, pagesReadToday = 4))
        streakDao.insertMember(StreakCircleMemberEntity(circleId = circleId, memberName = "Zainab", currentStreakDays = 3))
        streakDao.insertMember(StreakCircleMemberEntity(circleId = circleId, memberName = "Abdullah Rehman Qureshi", currentStreakDays = 0))
    }

    private fun para(n: Int, name: String, mine: Boolean, done: Boolean = false, guest: Boolean = false) =
        ParticipantEntity(
            distributionId = 0, name = name, allocatedCount = 1, displayOrder = n, specificParaNumber = n,
            isCompleted = done, isGuestEntry = guest, addedByProfileName = if (guest) "Hamza" else "", ownedByMe = mine
        )

    private fun shoot(name: String, content: @Composable () -> Unit) {
        composeRule.setContent {
            QuranBaantoTheme(darkTheme = dark) {
                Box(Modifier.fillMaxSize()) { content() }
            }
        }
        composeRule.mainClock.advanceTimeBy(1500)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(File(outDir, "$name.png").absolutePath)
    }

    private val distVm by lazy { DistributionViewModel(app) }
    private val quranVm by lazy { QuranViewModel(app) }
    private val streakVm by lazy { StreakViewModel(app) }

    @Test fun home() = shoot("01-home") {
        HomeScreen(distributionViewModel = distVm, quranViewModel = quranVm, streakViewModel = streakVm, onNavigateToStreaks = {}, onOpenSettings = {})
    }

    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    @Test fun settings() {
        // The settings sheet is its own window, so capture the whole screen.
        composeRule.setContent {
            QuranBaantoTheme(darkTheme = dark) {
                com.example.ui.settings.SettingsSheet(
                    isDarkTheme = dark, onToggleDarkTheme = {}, onDismiss = {},
                    quranViewModel = quranVm, distributionViewModel = distVm
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(1500)
        composeRule.waitForIdle()
        com.github.takahirom.roborazzi.captureScreenRoboImage(File(outDir, "18-settings.png").absolutePath)
    }

    @Test fun quranList() = shoot("02-quran-list") {
        QuranListScreen(quranViewModel = quranVm, onOpenParaReader = {}, onOpenSurahReader = {})
    }

    @Test fun quranReader() {
        quranVm.selectSurah(2)
        shoot("03-quran-reader") { QuranReaderScreen(quranViewModel = quranVm, onBack = {}) }
    }

    @Test fun distributionsHome() = shoot("04-distributions-home") {
        DistributionListScreen(distributionViewModel = distVm, onCreateNewDistribution = { _, _ -> }, onOpenDistributionDetail = {}, onFullscreenOverlayChanged = {})
    }

    @Test fun distributionsEmpty() {
        runBlocking(Dispatchers.IO) { db.distributionDao().let { d -> listOf(oneTimeId, monthlyId, amalId, localId).forEach { d.deleteDistribution(it) } } }
        shoot("05-distributions-empty") {
            DistributionListScreen(distributionViewModel = distVm, onCreateNewDistribution = { _, _ -> }, onOpenDistributionDetail = {}, onFullscreenOverlayChanged = {})
        }
    }

    @Test fun joinRoom() = shoot("06-join-room") {
        JoinDistributionScreen(distributionViewModel = distVm, onJoined = {}, onBack = {}, initialCode = "QBM-EF56GH78")
    }

    @Test fun createRoom() = shoot("07-create-room") {
        CreateEditDistributionScreen(distributionId = null, distributionViewModel = distVm, onSaved = {}, onNavigateBack = {})
    }

    @Test fun oneTimeRoom() = shoot("08-room-one-time") {
        DistributionDetailScreen(distributionId = oneTimeId, distributionViewModel = distVm, onEditDistribution = {}, onBack = {})
    }

    @Test fun monthlyRoom() = shoot("09-room-monthly") {
        DistributionDetailScreen(distributionId = monthlyId, distributionViewModel = distVm, onEditDistribution = {}, onBack = {})
    }

    @Test fun amalRoom() = shoot("10-room-amal") {
        DistributionDetailScreen(distributionId = amalId, distributionViewModel = distVm, onEditDistribution = {}, onBack = {})
    }

    @Test fun localRoom() = shoot("11-room-local") {
        DistributionDetailScreen(distributionId = localId, distributionViewModel = distVm, onEditDistribution = {}, onBack = {})
    }

    @Test fun progress() = shoot("12-progress") {
        JourneyScreen(streakViewModel = streakVm, currentBookmarkPage = 1, onContinueReading = { _, _, _ -> }, onOpenSurahReader = {}, onDismissOnboarding = {}, onFullscreenOverlayChanged = {}, onCharcoalStateChanged = {})
    }

    @Test fun createPlan() = shoot("13-create-plan") {
        com.example.ui.streak.NewPlanWizard(initialKind = com.example.domain.PlanEngine.Kind.FINISH, currentPage = 120, onCreate = {}, onBack = {})
    }

    @Test fun createPlanStart() = shoot("28-new-plan-what") {
        com.example.ui.streak.NewPlanWizard(initialKind = null, currentPage = 1, onCreate = {}, onBack = {})
    }

    @Test fun createPlanRepeat() = shoot("29-new-plan-repeat") {
        com.example.ui.streak.NewPlanWizard(initialKind = com.example.domain.PlanEngine.Kind.REPEAT, currentPage = 1, onCreate = {}, onBack = {})
    }

    private fun samplePlans(): List<com.example.data.db.ReadingPlanEntity> {
        val today = java.time.LocalDate.now()
        return listOf(
            com.example.data.db.ReadingPlanEntity(id = 1, title = "Finish the Quran", dailyTargetPages = 5, startDate = today.minusDays(5).toString(), totalPagesReadInPlan = 15, targetCompletionDate = today.plusDays(110).toString()),
            com.example.data.db.ReadingPlanEntity(id = 2, title = "Memorise Al-Mulk", planType = com.example.data.db.PlanType.MEMORIZE, targetSurahNumber = 67, dailyTargetAyahs = 3, memorisedAyahs = 9, startDate = today.minusDays(4).toString(), shakyAyahsCsv = "7"),
            com.example.data.db.ReadingPlanEntity(id = 3, title = "Al-Kahf on Fridays", planType = com.example.data.db.PlanType.WEEKLY, targetSurahNumber = 18, repeatDaysMask = 1 shl 4, startDate = today.minusDays(20).toString())
        )
    }

    private fun samplePages(): Map<java.time.LocalDate, Int> {
        val today = java.time.LocalDate.now()
        return mapOf(today.minusDays(5) to 5, today.minusDays(4) to 6, today.minusDays(2) to 4, today to 3)
    }

    @Test fun plansTab() = shoot("30-plans") {
        com.example.ui.streak.PlansTab(plans = samplePlans(), pagesToday = 3, pagesByDate = samplePages(), onOpenPlan = {}, onOpenWeek = {}, onNewPlan = {})
    }

    @Test fun plansEmpty() = shoot("31-plans-empty") {
        com.example.ui.streak.PlansTab(plans = emptyList(), pagesToday = 0, pagesByDate = emptyMap(), onOpenPlan = {}, onOpenWeek = {}, onNewPlan = {})
    }

    @Test fun planDetail() = shoot("32-plan-detail") {
        val plan = samplePlans()[0]
        val ctx = androidx.compose.ui.platform.LocalContext.current
        ctx.getSharedPreferences("plan_catchup", android.content.Context.MODE_PRIVATE).edit().putString("p1", java.time.LocalDate.now().toString()).apply()
        com.example.ui.streak.PlanDetailScreen(plan = plan, pagesToday = 3, pagesByDate = samplePages(), onBack = {}, onOpenPage = {}, onOpenSurahAyah = { _, _ -> }, onCheckIn = {}, onTest = {}, onMarkRead = {}, onCatchUp = { _, _, _ -> }, onReminders = { _, _, _ -> }, onDelete = {})
    }

    @Test fun planMemorise() = shoot("33-plan-memorise") {
        com.example.ui.streak.PlanDetailScreen(plan = samplePlans()[1], pagesToday = 3, pagesByDate = samplePages(), onBack = {}, onOpenPage = {}, onOpenSurahAyah = { _, _ -> }, onCheckIn = {}, onTest = {}, onMarkRead = {}, onCatchUp = { _, _, _ -> }, onReminders = { _, _, _ -> }, onDelete = {})
    }

    @Test fun testMyself() = shoot("34-test-myself") {
        com.example.ui.streak.TestMyselfScreen(
            surahName = "Al-Mulk",
            verses = listOf(7 to "إِذَآ أُلْقُوا۟ فِيهَا سَمِعُوا۟ لَهَا شَهِيقًا وَهِىَ تَفُورُ", 8 to "تَكَادُ تَمَيَّزُ مِنَ ٱلْغَيْظِ"),
            onFinish = { _, _ -> }, onClose = {}
        )
    }

    @Test fun weeklyReview() = shoot("35-weekly-review") {
        val today = java.time.LocalDate.now()
        val plans = samplePlans()
        com.example.ui.streak.WeeklyReviewScreen(
            week = com.example.domain.PlanEngine.week(today, samplePages()),
            summaries = plans.map { it to com.example.domain.PlanEngine.summarise(it, today, 3) },
            goal = 5, onBack = {}, onOpenPlan = {}
        )
    }

    @Test fun calendar() = shoot("36-calendar") {
        val today = java.time.LocalDate.now()
        val logs = (0..12).map { i ->
            val d = today.minusDays(i.toLong())
            com.example.data.db.DailyLogEntity(dateKey = d.toString(), pagesReadCount = listOf(10, 4, 0, 12, 10, 2, 10)[i % 7], targetPagesCount = 10, hasMetGoal = i % 7 in listOf(0, 3, 4, 6), freezeShieldUsed = i == 9)
        }
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(24.dp)) { com.example.ui.streak.ProgressCalendar(logs = logs) }
    }

    @Test fun chooseParasOneTime() = shoot("37-choose-paras") {
        com.example.ui.distribution.ChooseParasScreen(roomName = "Family khatm", monthly = false, takenParas = setOf(1, 2, 3, 4, 5), initialPara = 9, allowForOthers = true, onConfirm = { _, _ -> }, onBack = {})
    }

    @Test fun amalPledge() = shoot("38-amal-pledge") {
        com.example.ui.distribution.AmalPledgeSheet(remaining = 30, myCurrentPledge = 20, onConfirm = { _, _ -> }, onDismiss = {})
    }

    @Test fun appNotes() = shoot("39-app-notes") {
        androidx.compose.foundation.layout.Column {
            com.example.ui.components.AppNoteCard(com.example.ui.components.AppNotes.Note("Nudge sent to Dadi", com.example.ui.components.AppNotes.Kind.DONE, false), onDismiss = {})
            com.example.ui.components.AppNoteCard(com.example.ui.components.AppNotes.Note("Couldn't send the nudge. They may have been nudged in the last hour, or you're offline.", com.example.ui.components.AppNotes.Kind.PROBLEM, true), onDismiss = {})
            com.example.ui.components.AppNoteCard(com.example.ui.components.AppNotes.Note("Abbas nudged you in Tester. Time to read today's pages!", com.example.ui.components.AppNotes.Kind.INFO, true), onDismiss = {})
        }
    }

    private fun finishedAmal(): Pair<com.example.data.db.DistributionEntity, List<com.example.data.db.ParticipantEntity>> {
        val d = com.example.data.db.DistributionEntity(id = 77, name = "100,000 Durood for Ramadan", type = com.example.data.db.DistributionType.AMAL, roomMode = com.example.data.db.RoomMode.ONLINE, totalTarget = 100000, startYear = 2026, startMonth = 12, isHost = true, createdTimestamp = System.currentTimeMillis() - 22L * 86_400_000L)
        val people = listOf("Amina" to 32400, "Hamza" to 21000, "Dadi" to 18000, "Abbas" to 15600, "Sana" to 8000, "Bilal" to 5000)
        return d to people.mapIndexed { k, (n, c) -> com.example.data.db.ParticipantEntity(id = k + 1L, distributionId = 77, name = n, allocatedCount = c, completedCount = c, isCompleted = true, ownedByMe = n == "Hamza") }
    }

    @Test fun roomCelebration() = shoot("40-room-celebration") {
        val (d, p) = finishedAmal()
        com.example.ui.distribution.RoomCelebrationScreen(com.example.ui.distribution.RoomCompletion.finish(d, p, "Hamza"), isHost = true, newRoundLabel = "Start a new round", onNewRound = {}, onClose = {})
    }

    @Test fun finishedRoom() = shoot("41-finished-room") {
        val (d, p) = finishedAmal()
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(com.example.ui.theme.QuranBaantoDesignSystem.colors.background)) {
            com.example.ui.distribution.FinishedRoomSection(com.example.ui.distribution.RoomCompletion.finish(d, p, "Hamza"), "recited. Finished 21 December", isHost = true, newRoundLabel = "Start a new round", onSeeCelebration = {}, onNewRound = {})
        }
    }

    @Test fun pathTrack() = shoot("42-streak-path") {
        com.example.ui.streak.StreakPage(
            streak = com.example.data.db.StreakEntity(isOptedIn = true, currentStreakDays = 30, longestStreakDays = 30),
            todayLog = null, onReadNow = {}, onGoToPlans = {}, onSelectPage = {}
        )
    }

    @Test fun pathLadder() = shoot("43-path-ladder") {
        com.example.ui.streak.PathLadderScreen(longest = 30, current = 30, onBack = {})
    }

    @Test fun milestone() = shoot("44-milestone") {
        com.example.ui.streak.MilestoneScreen(index = 3, current = 30, onSeePath = {}, onClose = {})
    }

    @Test fun tilesAll() = shoot("45-tiles") {
        androidx.compose.foundation.layout.Column(
            androidx.compose.ui.Modifier.background(androidx.compose.ui.graphics.Color(0xFF0F1E19)).padding(16.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
        ) {
            for (row in 0 until 4) {
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                    for (col in 0 until 3) {
                        val i = row * 3 + col
                        if (i < 10) com.example.ui.streak.TileArt(i, com.example.ui.streak.TileState.EARNED, 88.dp)
                    }
                }
            }
            androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                com.example.ui.streak.TileArt(4, com.example.ui.streak.TileState.NEXT, 64.dp)
                com.example.ui.streak.TileArt(6, com.example.ui.streak.TileState.LOCKED, 64.dp)
                com.example.ui.streak.TileArt(9, com.example.ui.streak.TileState.LOCKED, 64.dp)
            }
        }
    }

    @Test fun myProfile() = shoot("46-my-profile") {
        com.example.ui.profile.MyProfileScreen(onBack = {}, onOpenSettings = {}, onOpenPath = {})
    }

    private fun circleAndMembers(): Pair<StreakCircleEntity, List<StreakCircleMemberEntity>> = runBlocking(Dispatchers.IO) {
        val dao = db.streakDao()
        dao.getCircleByIdDirect(circleId)!! to dao.getMembersForCircleDirect(circleId)
    }

    @Test fun circles() {
        val (circle, members) = circleAndMembers()
        shoot("14-circles") {
            CirclesPage(circles = listOf(circle), allMembers = members, todayPagesRead = 4, onCircleClick = {}, onOpenCreateCircle = {}, onOpenJoinCircle = {}, onGoToPlans = {}, onSelectPage = {})
        }
    }

    @Test fun circleDetail() {
        val (circle, members) = circleAndMembers()
        shoot("15-circle-detail") {
            CircleDetailScreen(circle = circle, members = members, todayPagesRead = 4, onBack = {}, onReadNow = {}, onNudgeMember = {}, onDeleteCircle = {})
        }
    }

    @Test fun createCircle() = shoot("16-create-circle") {
        CreateCircleScreen(generatePasscode = { "QBC-ABCD2345" }, onCreateCircle = { _, _, _, _ -> }, onBack = {})
    }

    @Test fun joinCircle() = shoot("17-join-circle") {
        JoinCircleScreen(existingCircles = emptyList(), allMembers = emptyList(), todayPagesRead = 0, onJoinCircle = {}, onBack = {}, initialCode = "QBC-ABCD2345")
    }

    @Test fun onboarding() {
        composeRule.setContent {
            QuranBaantoTheme(darkTheme = dark) {
                com.example.ui.onboarding.OnboardingScreen(initialName = "") { _, _ -> }
            }
        }
        for (page in 1..3) {
            composeRule.mainClock.advanceTimeBy(2000)
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(File(outDir, "19-onboarding-$page.png").absolutePath)
            if (page < 3) {
                composeRule.onNode(androidx.compose.ui.test.hasTestTag("onboarding_next")).performClick()
            }
        }
    }

    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    @Test fun freezeCanSave() {
        composeRule.setContent {
            QuranBaantoTheme(darkTheme = dark) {
                com.example.ui.streak.StreakFreezeDialog(
                    streak = null, adStatus = null, onWatchAd = {}, onDismiss = {}, canSaveDays = 12, onUseFreeze = {}
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.waitForIdle()
        com.github.takahirom.roborazzi.captureScreenRoboImage(File(outDir, "20-freeze-use.png").absolutePath)
    }


    @Test fun readerWithMeaning() {
        val rtl = variant == "dark"
        com.example.data.quran.Translations.installForTest(app, if (rtl) "urdu_junagarhi" else "english_saheeh", "1.1.2", sampleTranslation(rtl))
        quranVm.selectSurah(2)
        shoot("22-reader-meaning") { QuranReaderScreen(quranViewModel = quranVm, onBack = {}) }
    }

    @Test fun quranSaved() {
        quranVm.bookmarkAyah(com.example.data.quran.ReadMode.SURAH, 2, 2, "Al-Baqarah", "البقرة", 255, "اللَّهُ لَا إِلَٰهَ إِلَّا هُوَ")
        quranVm.bookmarkAyah(com.example.data.quran.ReadMode.SURAH, 18, 18, "Al-Kahf", "الكهف", 10, "إِذْ أَوَى الْفِتْيَةُ")
        quranVm.bookmarkAyah(com.example.data.quran.ReadMode.PARA, 30, 94, "Ash-Sharh", "الشرح", 5, "فَإِنَّ مَعَ الْعُسْرِ يُسْرًا")
        if (variant != "dark") com.example.data.quran.Translations.installForTest(app, "english_saheeh", "1.1.2", sampleTranslation(false))
        composeRule.setContent {
            QuranBaantoTheme(darkTheme = dark) {
                Box(Modifier.fillMaxSize()) { QuranListScreen(quranViewModel = quranVm, onOpenParaReader = {}, onOpenSurahReader = {}) }
            }
        }
        composeRule.onNode(androidx.compose.ui.test.hasTestTag("quran_tab_saved")).performClick()
        composeRule.mainClock.advanceTimeBy(1500)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(File(outDir, "23-quran-saved.png").absolutePath)
    }

    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    @Test fun translationSheet() {
        // English in use, Urdu a third of the way through downloading.
        com.example.data.quran.Translations.installForTest(app, "english_saheeh", "1.1.2", sampleTranslation(false))
        com.example.data.quran.Translations.source = object : com.example.data.quran.TranslationSource {
            override suspend fun sura(key: String, sura: Int): List<com.example.data.quran.AyahTranslation> {
                if (sura > 40) kotlinx.coroutines.awaitCancellation()
                return listOf(com.example.data.quran.AyahTranslation("x", ""))
            }
            override suspend fun latestVersion(key: String, isoCode: String) = "1.1.3"
        }
        com.example.data.quran.Translations.download(app, "urdu_junagarhi")
        runBlocking { kotlinx.coroutines.withTimeout(5_000) { while (((com.example.data.quran.Translations.states.value["urdu_junagarhi"] as? com.example.data.quran.TranslationState.Downloading)?.progress ?: 0f) < 0.34f) kotlinx.coroutines.delay(10) } }
        composeRule.setContent {
            QuranBaantoTheme(darkTheme = dark) {
                com.example.ui.quran.TranslationPickerSheet(onDismiss = {}, onReady = {})
            }
        }
        composeRule.mainClock.advanceTimeBy(1500)
        composeRule.waitForIdle()
        com.github.takahirom.roborazzi.captureScreenRoboImage(File(outDir, "24-translation-sheet.png").absolutePath)
    }

    @Test fun roomOffline() {
        com.example.util.NetworkStatus.setForTest(false)
        shoot("25-room-offline") {
            DistributionDetailScreen(distributionId = oneTimeId, distributionViewModel = distVm, onEditDistribution = {}, onBack = {})
        }
    }

    @Test fun roomLoading() = shoot("26-room-loading") {
        Box(Modifier.fillMaxSize().background(com.example.ui.theme.QuranBaantoDesignSystem.colors.background)) {
            com.example.ui.components.RoomLoadingPlaceholder(pulse = false)
        }
    }

    @Test fun calmNote() {
        val host = androidx.compose.material3.SnackbarHostState()
        composeRule.setContent {
            QuranBaantoTheme(darkTheme = dark) {
                Box(Modifier.fillMaxSize().background(com.example.ui.theme.QuranBaantoDesignSystem.colors.background)) {
                    com.example.ui.components.CalmSnackbarHost(host, Modifier.align(androidx.compose.ui.Alignment.BottomCenter))
                }
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    host.showSnackbar("Para 2 marked read", actionLabel = "Undo", duration = androidx.compose.material3.SnackbarDuration.Indefinite)
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(800)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(File(outDir, "27-undo-note.png").absolutePath)
    }
}
