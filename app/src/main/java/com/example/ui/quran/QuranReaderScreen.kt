package com.example.ui.quran

import android.app.Activity
import android.content.ContextWrapper
import android.content.Intent
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.quran.AyahTranslation
import com.example.data.quran.LastReadBookmark
import com.example.data.quran.QuranPageMapper
import com.example.data.quran.ReadMode
import com.example.data.quran.RevelationType
import com.example.data.quran.SurahSearch
import com.example.data.quran.TranslationState
import com.example.data.quran.Translations
import com.example.ui.components.CalmOutlineButton
import com.example.ui.components.CalmPrimaryButton
import com.example.ui.components.CalmSnackbarHost
import com.example.ui.components.parseAyah
import com.example.ui.components.rememberMotionEnabled
import com.example.ui.components.showUndo
import com.example.ui.components.toArabicNumerals
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.IndoPakFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.data.quran.ArabicFontStyle
import com.example.ui.viewmodel.QuranViewModel
import com.example.ui.viewmodel.ReadingTheme
import kotlinx.coroutines.launch

/*
 * The reader (4.2 redesign).
 *  - Arabic: the ayahs flow one after another like a mushaf page, with numbered markers and a
 *    thin "Page n" line where each page starts.
 *  - With meaning: one ayah per block, its translation under it.
 *  - Tap any ayah: a short sheet with its meaning and Save, Copy, Share.
 *  - Top bar: back, the title (tap: Go to), Aa (reading settings), ribbon (saved here).
 *  - Bottom bar: page, today's pages against the goal, previous/next.
 *  - Light, Sepia and Night page colours; full screen hides both bars.
 */

// ─────────────────────────────────────────────────────────────────────────────
// Model
// ─────────────────────────────────────────────────────────────────────────────

internal data class ReaderVerse(
    val key: String,
    val bookmarkKey: String,
    val surahNumber: Int,
    val surahNameEnglish: String,
    val surahNameArabic: String,
    val ayahNumber: Int,
    val arabicText: String,
    val page: Int
)

private sealed interface ReaderItem {
    val key: String
    val type: String

    data class Opening(
        override val key: String,
        val surahNumber: Int,
        val nameEnglish: String,
        val nameArabic: String,
        val meaning: String,
        val info: String,
        val bismillah: String?,
        val compact: Boolean,
        val endOfPrevious: String?
    ) : ReaderItem { override val type = "opening" }

    data class Verse(val verse: ReaderVerse) : ReaderItem {
        override val key get() = verse.key
        override val type = "verse"
    }

    /** Arabic mode: every ayah of one page (within one surah), as one flowing paragraph. */
    data class PageFlow(override val key: String, val page: Int, val verses: List<ReaderVerse>) : ReaderItem {
        override val type = "flow"
    }

    data class PageBreak(override val key: String, val page: Int) : ReaderItem { override val type = "break" }

    data class End(override val key: String) : ReaderItem { override val type = "end" }

    data class Credit(override val key: String) : ReaderItem { override val type = "credit" }
}

/** The reading page's own colours: Light, Sepia, Night (the app's evening sky). */
internal data class ReaderPalette(
    val bg: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
    val gold: Color,
    val soft: Color,
    val card: Color,
    val rule: Color,
    val meaning: Color,
    val isNight: Boolean
)

internal fun readerPalette(theme: ReadingTheme): ReaderPalette = when (theme) {
    ReadingTheme.DEFAULT -> ReaderPalette(
        bg = Color(0xFFF6F0E4), text = Color(0xFF1B1B19), muted = Color(0xFF6A6558),
        accent = Color(0xFF1F3D36), onAccent = Color.White, gold = Color(0xFFC5A77D),
        soft = Color(0x121F3D36), card = Color(0xFFEDE5D5), rule = Color(0xFFE9E1D1),
        meaning = Color(0xFF3A3833), isNight = false
    )
    ReadingTheme.SEPIA -> ReaderPalette(
        bg = Color(0xFFF3E6CC), text = Color(0xFF3A2E1F), muted = Color(0xFF7A6A52),
        accent = Color(0xFF5E4527), onAccent = Color(0xFFF8EEDB), gold = Color(0xFFB08A56),
        soft = Color(0x175E4527), card = Color(0xFFEAD9B6), rule = Color(0xFFE2D0AE),
        meaning = Color(0xFF4A3D2A), isNight = false
    )
    ReadingTheme.DARK -> ReaderPalette(
        bg = Color(0xFF0F1E19), text = Color(0xFFEFE6D2), muted = Color(0xFFA6A493),
        accent = Color(0xFFE2C891), onAccent = Color(0xFF0F1E19), gold = Color(0xFFC9A86F),
        soft = Color(0x1FE2C891), card = Color(0xFF17302A), rule = Color(0xFF2B3B33),
        meaning = Color(0xFFDCD3BF), isNight = true
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// Screen
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun QuranReaderScreen(
    quranViewModel: QuranViewModel,
    onBack: () -> Unit,
    onAyahRead: ((surahNum: Int, ayahNum: Int, paraNum: Int, surahName: String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    pagesToday: Int = 0,
    dailyGoal: Int = 10,
    onOpenAllSaved: () -> Unit = {}
) {
    val context = LocalContext.current
    val activeMode by quranViewModel.activeReadMode.collectAsState()
    val selectedParaNumber by quranViewModel.selectedParaNumber.collectAsState()
    val paraDetail by quranViewModel.paraDetail.collectAsState()
    val selectedSurahNumber by quranViewModel.selectedSurahNumber.collectAsState()
    val surahDetail by quranViewModel.surahDetail.collectAsState()
    val allBookmarks by quranViewModel.allBookmarks.collectAsState()
    val lastReadBookmark by quranViewModel.lastReadBookmark.collectAsState()
    val isLoading by quranViewModel.isLoading.collectAsState()
    val fontSizeSp by quranViewModel.fontSizeSp.collectAsState()
    val readingTheme by quranViewModel.readingTheme.collectAsState()
    val arabicFontStyle by quranViewModel.arabicFontStyle.collectAsState()
    val keepScreenOn by quranViewModel.keepScreenOn.collectAsState()
    val targetScrollAyah by quranViewModel.targetScrollAyah.collectAsState()
    val targetScrollSurah by quranViewModel.targetScrollSurah.collectAsState()

    val p = readerPalette(readingTheme)
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val motion = rememberMotionEnabled()
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    fun note(message: String, onUndo: (() -> Unit)? = null) {
        scope.launch { snackbar.showUndo(message, onUndo) }
    }

    // Full screen is remembered between visits.
    val readerPrefs = remember { context.getSharedPreferences("reader_prefs", android.content.Context.MODE_PRIVATE) }
    var fullScreen by remember { mutableStateOf(readerPrefs.getBoolean("full_screen", false)) }
    fun setFullScreen(on: Boolean) {
        fullScreen = on
        readerPrefs.edit().putBoolean("full_screen", on).apply()
    }

    // Translation: "Arabic | With meaning", one language at a time.
    remember { Translations.init(context) }
    val showMeaning by Translations.showMeaning.collectAsState()
    val translationKey by Translations.activeKey.collectAsState()
    val translationStates by Translations.states.collectAsState()
    val translationLang = Translations.language(translationKey)
    val loadedTranslation by produceState<List<List<AyahTranslation>>?>(null, translationKey) {
        value = translationKey?.let { Translations.load(context, it) }
    }
    val meaningOn = showMeaning && loadedTranslation != null

    var showTranslationSheet by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showSavedHere by remember { mutableStateOf(false) }
    var showGoTo by remember { mutableStateOf(false) }
    var peek by remember { mutableStateOf<ReaderVerse?>(null) }

    // Keep the screen awake while reading, if asked.
    DisposableEffect(keepScreenOn) {
        var c = context
        var activity: Activity? = null
        while (c is ContextWrapper) {
            if (c is Activity) { activity = c; break }
            c = c.baseContext
        }
        val window = activity?.window
        if (keepScreenOn) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    val isParaMode = activeMode == ReadMode.PARA
    val chapterId = if (isParaMode) (selectedParaNumber ?: 1) else (selectedSurahNumber ?: 1)
    val paraHint = if (isParaMode) (selectedParaNumber ?: 1) else (surahDetail?.info?.startingPara ?: 1)

    // The chapter as openings and verses, in order (computed once per chapter).
    val structure: List<ReaderItem> = remember(isParaMode, paraDetail, surahDetail) {
        val out = ArrayList<ReaderItem>(700)
        if (isParaMode) {
            val d = paraDetail ?: return@remember emptyList()
            var previousName: String? = null
            d.surahSections.forEachIndexed { sIdx, sec ->
                val info = com.example.data.quran.SurahCatalog.getSurahInfo(sec.surahNumber)
                // A surah that starts inside this juz gets its opening; one carried over from the
                // juz before just continues.
                val startsHere = sec.fromAyah == 1
                if (startsHere || sIdx == 0) {
                    out.add(
                        ReaderItem.Opening(
                            key = "para_${d.info.number}_open_${sec.surahNumber}",
                            surahNumber = sec.surahNumber,
                            nameEnglish = sec.surahNameEnglish,
                            nameArabic = sec.surahNameArabic,
                            meaning = info.englishMeaning,
                            info = if (startsHere) "${info.versesCount} ayahs. ${if (info.revelationType == RevelationType.MAKKI) "Makki" else "Madani"}"
                            else "Continues from ayah ${sec.fromAyah}",
                            bismillah = if (startsHere) sec.bismillah else null,
                            compact = true,
                            endOfPrevious = previousName
                        )
                    )
                }
                sec.verses.forEachIndexed { vIdx, raw ->
                    val parsed = parseAyah(raw, fallbackNumber = sec.fromAyah + vIdx)
                    out.add(
                        ReaderItem.Verse(
                            ReaderVerse(
                                key = "para_${d.info.number}_s_${sec.surahNumber}_v_$vIdx",
                                bookmarkKey = "para_${d.info.number}_s_${sec.surahNumber}_a_${parsed.ayahNumber}",
                                surahNumber = sec.surahNumber,
                                surahNameEnglish = sec.surahNameEnglish,
                                surahNameArabic = sec.surahNameArabic,
                                ayahNumber = parsed.ayahNumber,
                                arabicText = parsed.arabicText,
                                page = QuranPageMapper.getPageForAyah(sec.surahNumber, parsed.ayahNumber, d.info.number)
                            )
                        )
                    )
                }
                previousName = sec.surahNameEnglish
            }
        } else {
            val d = surahDetail ?: return@remember emptyList()
            val rev = if (d.info.revelationType == RevelationType.MAKKI) "Makki" else "Madani"
            out.add(
                ReaderItem.Opening(
                    key = "surah_open_${d.info.number}",
                    surahNumber = d.info.number,
                    nameEnglish = d.info.transliteration,
                    nameArabic = d.info.arabicName,
                    meaning = d.info.englishMeaning,
                    info = "${d.info.versesCount} ayahs. $rev. Juz ${d.info.startingPara}",
                    bismillah = d.bismillah,
                    compact = false,
                    endOfPrevious = null
                )
            )
            d.verses.forEachIndexed { vIdx, raw ->
                val parsed = parseAyah(raw, fallbackNumber = vIdx + 1)
                out.add(
                    ReaderItem.Verse(
                        ReaderVerse(
                            key = "surah_${d.info.number}_v_$vIdx",
                            bookmarkKey = "surah_${d.info.number}_a_${parsed.ayahNumber}",
                            surahNumber = d.info.number,
                            surahNameEnglish = d.info.transliteration,
                            surahNameArabic = d.info.arabicName,
                            ayahNumber = parsed.ayahNumber,
                            arabicText = parsed.arabicText,
                            page = QuranPageMapper.getPageForAyah(d.info.number, parsed.ayahNumber, d.info.startingPara)
                        )
                    )
                )
            }
        }
        out
    }

    // Arabic mode: verses grouped into flowing page paragraphs, with a page line between pages.
    val arabicItems: List<ReaderItem> = remember(structure) {
        val out = ArrayList<ReaderItem>()
        var bucket = ArrayList<ReaderVerse>()
        var lastPage = -1
        fun flush() {
            if (bucket.isNotEmpty()) {
                out.add(ReaderItem.PageFlow("flow_${bucket.first().key}", bucket.first().page, bucket))
                bucket = ArrayList()
            }
        }
        for (item in structure) {
            when (item) {
                is ReaderItem.Opening -> { flush(); out.add(item) }
                is ReaderItem.Verse -> {
                    val v = item.verse
                    if (bucket.isNotEmpty() && v.page != bucket.last().page) {
                        flush()
                        out.add(ReaderItem.PageBreak("break_${v.key}", v.page))
                    } else if (bucket.isEmpty() && lastPage != -1 && v.page != lastPage && out.lastOrNull() !is ReaderItem.Opening) {
                        out.add(ReaderItem.PageBreak("break_${v.key}", v.page))
                    }
                    bucket.add(v)
                    lastPage = v.page
                }
                else -> Unit
            }
        }
        flush()
        if (out.isNotEmpty()) out.add(ReaderItem.End("end"))
        out
    }
    val meaningItems: List<ReaderItem> = remember(structure) {
        if (structure.isEmpty()) emptyList() else structure + ReaderItem.Credit("credit") + ReaderItem.End("end")
    }
    val items = if (meaningOn) meaningItems else arabicItems

    fun indexOfAyah(list: List<ReaderItem>, surah: Int, ayah: Int): Int = list.indexOfFirst { item ->
        when (item) {
            is ReaderItem.Verse -> item.verse.surahNumber == surah && item.verse.ayahNumber == ayah
            is ReaderItem.PageFlow -> item.verses.any { it.surahNumber == surah && it.ayahNumber == ayah }
            else -> false
        }
    }

    // Where each flowing page was laid out, to tell which ayah is at the top or under a tap.
    val flowLayouts = remember(structure) { HashMap<String, Pair<TextLayoutResult, List<IntRange>>>() }

    fun topVerse(): ReaderVerse? {
        val idx = listState.firstVisibleItemIndex
        val item = items.getOrNull(idx)
        return when (item) {
            is ReaderItem.Verse -> item.verse
            is ReaderItem.PageFlow -> {
                val layout = flowLayouts[item.key]
                if (layout == null) item.verses.first() else {
                    val offset = layout.first.getOffsetForPosition(Offset(layout.first.size.width / 2f, listState.firstVisibleItemScrollOffset.toFloat()))
                    val i = layout.second.indexOfFirst { offset in it }
                    item.verses.getOrNull(i.coerceAtLeast(0)) ?: item.verses.first()
                }
            }
            else -> items.drop(idx).firstNotNullOfOrNull {
                when (it) { is ReaderItem.Verse -> it.verse; is ReaderItem.PageFlow -> it.verses.first(); else -> null }
            }
        }
    }

    // Open at a saved ayah, or at the top when the chapter changes.
    var lastChapter by remember { mutableStateOf<Pair<Boolean, Int>?>(null) }
    LaunchedEffect(targetScrollAyah, targetScrollSurah, items) {
        if (items.isEmpty()) return@LaunchedEffect
        val target = targetScrollAyah
        val chapter = isParaMode to chapterId
        if (target != null) {
            val surah = if (isParaMode) (targetScrollSurah ?: lastReadBookmark?.surahNumber ?: paraDetail?.surahSections?.firstOrNull()?.surahNumber ?: 1)
            else (surahDetail?.info?.number ?: 1)
            val idx = indexOfAyah(items, surah, target)
            if (idx >= 0) {
                kotlinx.coroutines.delay(80)
                listState.scrollToItem(idx)
            }
            quranViewModel.clearTargetScrollAyah()
        } else if (lastChapter != null && lastChapter != chapter) {
            listState.scrollToItem(0)
        }
        lastChapter = chapter
    }

    // Switching Arabic / With meaning keeps you on the same ayah; the page fades across.
    val listAlpha = remember { Animatable(1f) }
    var anchor by remember { mutableStateOf<ReaderVerse?>(null) }
    var firstMeaningPass by remember { mutableStateOf(true) }
    LaunchedEffect(meaningOn) {
        if (firstMeaningPass) { firstMeaningPass = false; return@LaunchedEffect }
        val a = anchor
        if (motion) listAlpha.snapTo(0f)
        if (a != null) {
            val idx = indexOfAyah(items, a.surahNumber, a.ayahNumber)
            if (idx >= 0) listState.scrollToItem(idx)
        }
        if (motion) listAlpha.animateTo(1f, tween(320)) else listAlpha.snapTo(1f)
    }
    fun setMeaning(on: Boolean) {
        anchor = topVerse()
        if (on && translationKey == null) showTranslationSheet = true
        else Translations.setShowMeaning(context, on)
    }

    // Where you are, for Continue reading.
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset / 200, items) {
        val v = topVerse() ?: return@LaunchedEffect
        kotlinx.coroutines.delay(400)
        quranViewModel.updateLastRead(
            surahNumber = v.surahNumber, ayahNumber = v.ayahNumber, paraNumber = paraHint,
            surahName = v.surahNameEnglish, arabicName = v.surahNameArabic
        )
    }

    // A page counts when you stay on it 30 s, or move past it after 12 s (see ReaderPageTracker).
    val pageTracker = remember(isParaMode, selectedParaNumber, selectedSurahNumber) { ReaderPageTracker() }
    // Only changes when a different ayah reaches the top, not on every scroll frame.
    val topState = remember(items) { derivedStateOf { topVerse() } }
    val top = topState.value
    val topPage = top?.page
    LaunchedEffect(topPage) {
        val page = topPage ?: return@LaunchedEffect
        val v = top ?: return@LaunchedEffect
        pageTracker.onPageShown(page, v, System.currentTimeMillis())?.let { left ->
            onAyahRead?.invoke(left.surahNumber, left.ayahNumber, paraHint, left.surahNameEnglish)
        }
        kotlinx.coroutines.delay(ReaderPageTracker.STAY_MS)
        if (pageTracker.markStayed(page)) onAyahRead?.invoke(v.surahNumber, v.ayahNumber, paraHint, v.surahNameEnglish)
    }

    val savedKeys = remember(allBookmarks) {
        allBookmarks.mapTo(HashSet()) { b ->
            if (b.mode == ReadMode.PARA) "para_${b.id}_s_${b.surahNumber}_a_${b.ayahNumber}" else "surah_${b.id}_a_${b.ayahNumber}"
        }
    }
    val savedHere = remember(allBookmarks, isParaMode, chapterId) {
        allBookmarks.filter { it.mode == activeMode && it.id == chapterId }.sortedWith(compareBy({ it.surahNumber }, { it.ayahNumber }))
    }

    fun save(v: ReaderVerse) = quranViewModel.bookmarkAyah(
        mode = activeMode, id = chapterId, surahNumber = v.surahNumber, surahNameEn = v.surahNameEnglish,
        surahNameAr = v.surahNameArabic, ayahNumber = v.ayahNumber, ayahText = v.arabicText
    )
    fun unsave(v: ReaderVerse) = quranViewModel.removeBookmark(activeMode, chapterId, v.surahNumber, v.ayahNumber)
    fun toggleSave(v: ReaderVerse) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (v.bookmarkKey in savedKeys) { unsave(v); note("Removed from Saved") { save(v) } }
        else { save(v); note("Ayah ${v.ayahNumber} saved") { unsave(v) } }
    }

    val titleText = if (isParaMode) "Juz ${paraDetail?.info?.number ?: chapterId}" else (surahDetail?.info?.transliteration ?: "Quran")
    val subtitleText = buildString {
        if (isParaMode) append(paraDetail?.info?.transliteration ?: "")
        else append("Juz ${topPage?.let { QuranPageMapper.getJuzForPage(it) } ?: surahDetail?.info?.startingPara ?: 1}")
        if (topPage != null) append(if (isEmpty()) "Page $topPage" else ", page $topPage")
    }
    val canPrev = chapterId > 1
    val canNext = if (isParaMode) chapterId < 30 else chapterId < 114
    fun goPrev() { if (canPrev) { if (isParaMode) quranViewModel.selectPara(chapterId - 1) else quranViewModel.selectSurah(chapterId - 1) } }
    fun goNext() { if (canNext) { if (isParaMode) quranViewModel.selectPara(chapterId + 1) else quranViewModel.selectSurah(chapterId + 1) } }

    val density = LocalDensity.current
    val statusTop = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    val navBottom = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val topPad = if (fullScreen) statusTop + 28.dp else statusTop + 118.dp
    val bottomPad = if (fullScreen) navBottom + 84.dp else navBottom + 96.dp

    CompositionLocalProvider(LocalReaderTint provides p.text) {
    Box(
        modifier
            .fillMaxSize()
            .background(p.bg)
            .drawBehind {
                if (p.isNight) {
                    drawRect(
                        Brush.radialGradient(
                            listOf(Color(0xE624453D), Color(0x0024453D)),
                            center = Offset(size.width / 2f, size.height * 0.2f),
                            radius = size.width * 0.95f
                        )
                    )
                }
            }
    ) {
        if (isLoading) {
            CircularProgressIndicator(color = p.accent, strokeWidth = 3.dp, modifier = Modifier.size(40.dp).align(Alignment.Center))
        } else if (items.isEmpty()) {
            Text(
                if (isParaMode) "Choose a juz to read." else "Choose a surah to read.",
                color = p.text, fontFamily = InterFontFamily, modifier = Modifier.align(Alignment.Center)
            )
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = topPad, bottom = bottomPad),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = listAlpha.value }
                    .testTag("reader_list")
            ) {
                itemsIndexed(items, key = { _, it -> it.key }, contentType = { _, it -> it.type }) { _, item ->
                    when (item) {
                        is ReaderItem.Opening -> SurahOpening(item, p, fontSizeSp, arabicFontStyle)
                        is ReaderItem.PageFlow -> PageFlowText(
                            flow = item,
                            p = p,
                            fontSizeSp = fontSizeSp,
                            style = arabicFontStyle,
                            savedKeys = savedKeys,
                            selectedKey = peek?.key,
                            onLayout = { layout, ranges -> flowLayouts[item.key] = layout to ranges },
                            onTap = { peek = it },
                            onLongPress = { toggleSave(it) }
                        )
                        is ReaderItem.PageBreak -> PageLine(item.page, p)
                        is ReaderItem.Verse -> MeaningAyah(
                            v = item.verse,
                            translation = if (translationLang != null) Translations.ayah(loadedTranslation, item.verse.surahNumber, item.verse.ayahNumber) else null,
                            rtl = translationLang?.rtl == true,
                            latin = translationLang != null && !translationLang.rtl && translationLang.isoCode != "hi",
                            saved = item.verse.bookmarkKey in savedKeys,
                            selected = peek?.key == item.verse.key,
                            p = p,
                            fontSizeSp = fontSizeSp,
                            style = arabicFontStyle,
                            onTap = { peek = item.verse },
                            onLongPress = { toggleSave(item.verse) }
                        )
                        is ReaderItem.Credit -> if (translationLang != null) {
                            val version = (translationStates[translationLang.key] as? TranslationState.Ready)?.version.orEmpty()
                            Text(
                                "Translation of the meanings: ${translationLang.translator} (${translationLang.language})\nFrom QuranEnc.com" +
                                    if (version.isNotBlank()) ", version $version" else "",
                                fontFamily = InterFontFamily, fontSize = 12.sp, lineHeight = 18.sp, color = p.muted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp).testTag("translation_credit")
                            )
                        }
                        is ReaderItem.End -> EndCard(
                            title = if (isParaMode) "Juz $chapterId done" else "${surahDetail?.info?.transliteration ?: "Surah"} done",
                            today = when {
                                pagesToday >= dailyGoal -> "Today: $pagesToday pages. Your goal is done."
                                pagesToday * 2 >= dailyGoal -> "Today: $pagesToday of $dailyGoal pages. Over halfway."
                                else -> "Today: $pagesToday of $dailyGoal pages."
                            },
                            nextLabel = if (!canNext) null else if (isParaMode) "Continue to Juz ${chapterId + 1}"
                            else "Continue to ${com.example.data.quran.SurahCatalog.getSurahInfo(chapterId + 1).transliteration}",
                            p = p,
                            onNext = { goNext() },
                            onBackToQuran = onBack
                        )
                    }
                }
            }
        }

        // Top bar
        AnimatedVisibility(
            visible = !fullScreen,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(p.bg.copy(alpha = 0.96f))
                    .windowInsetsPadding(WindowInsets.statusBars)
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    ReaderIconButton("Back", onBack) { c -> drawBackArrow(c) }
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClickLabel = "Go to") { showGoTo = true }
                            .padding(vertical = 4.dp)
                            .testTag("reader_title"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(titleText, fontFamily = FrauncesFontFamily, fontSize = 20.sp, color = p.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.width(4.dp))
                            Chevron(p.muted)
                        }
                        Text(subtitleText, fontFamily = InterFontFamily, fontSize = 12.sp, color = p.muted, maxLines = 1)
                    }
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClickLabel = "Reading settings") { showSettings = true }
                            .semantics { contentDescription = "Reading settings" }
                            .testTag("reader_settings"),
                        contentAlignment = Alignment.Center
                    ) { Text("Aa", fontFamily = FrauncesFontFamily, fontSize = 19.sp, color = p.text) }
                    ReaderIconButton("Saved in this ${if (isParaMode) "juz" else "surah"}", { showSavedHere = true }, Modifier.testTag("reader_saved_here")) { c ->
                        drawRibbon(c, filled = savedHere.isNotEmpty(), fill = p.gold)
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, bottom = 10.dp, top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    MeaningSwitch(
                        withMeaning = meaningOn,
                        onChange = { setMeaning(it) },
                        track = p.soft,
                        thumb = p.accent,
                        onThumb = p.onAccent,
                        offThumb = p.muted,
                        modifier = Modifier.weight(1f, fill = false).widthIn(max = 280.dp)
                    )
                    if (meaningOn && translationLang != null) {
                        Spacer(Modifier.width(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(role = Role.Button, onClickLabel = "Change translation") { showTranslationSheet = true }
                                .padding(horizontal = 8.dp, vertical = 10.dp)
                                .testTag("reader_translation_language")
                        ) {
                            Text(translationLang.language, fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = p.muted, maxLines = 1)
                            Spacer(Modifier.width(4.dp))
                            Chevron(p.muted)
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(p.rule))
            }
        }

        // Bottom bar: where you are, and today's pages
        val goalFraction by animateFloatAsState((pagesToday.toFloat() / dailyGoal.coerceAtLeast(1)).coerceIn(0f, 1f), tween(500), label = "goal")
        AnimatedVisibility(
            visible = !fullScreen,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(Modifier.fillMaxWidth().background(p.bg.copy(alpha = 0.97f))) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(p.rule))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ReaderIconButton(if (isParaMode) "Previous juz" else "Previous surah", { goPrev() }, enabled = canPrev) { c -> drawChevronLR(c, left = true) }
                    Column(Modifier.weight(1f).padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(topPage?.let { "Page $it of 604" } ?: "", fontFamily = InterFontFamily, fontSize = 12.sp, color = p.muted)
                            Text(
                                buildAnnotatedString {
                                    withStyle(SpanStyle(color = p.text, fontWeight = FontWeight.SemiBold)) { append("$pagesToday of $dailyGoal") }
                                    append(" today")
                                },
                                fontFamily = InterFontFamily, fontSize = 12.sp, color = p.muted,
                                modifier = Modifier.testTag("reader_today")
                            )
                        }
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.rule)) {
                            Box(Modifier.fillMaxWidth(goalFraction).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(p.accent))
                        }
                    }
                    ReaderIconButton(if (isParaMode) "Next juz" else "Next surah", { goNext() }, enabled = canNext) { c -> drawChevronLR(c, left = false) }
                }
            }
        }

        // Full screen: a thin line of today's progress, and a way out.
        if (fullScreen) {
            // Page-coloured bands so the text fades out under the clock and under the exit pill instead of colliding.
            val bgSolid = if (p.isNight) Color(0xFF0F1E19) else p.bg
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(statusTop + 22.dp)
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to bgSolid, 0.7f to bgSolid, 1f to bgSolid.copy(alpha = 0f)))
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(navBottom + 72.dp)
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to bgSolid.copy(alpha = 0f), 0.4f to bgSolid, 1f to bgSolid))
            )
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(p.rule)
            ) { Box(Modifier.fillMaxWidth(goalFraction).fillMaxHeight().background(p.accent)) }
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 14.dp)
                    .clip(RoundedCornerShape(50))
                    .background(p.card)
                    .border(1.dp, p.rule, RoundedCornerShape(50))
                    .clickable(role = Role.Button, onClickLabel = "Exit full screen") { setFullScreen(false) }
                    .padding(horizontal = 16.dp, vertical = 9.dp)
                    .testTag("reader_exit_full_screen"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Canvas(Modifier.size(14.dp)) {
                    val s = size.width; val w = 1.5.dp.toPx(); val c = p.muted
                    drawLine(c, Offset(0f, s * .35f), Offset(0f, 0f), w); drawLine(c, Offset(0f, 0f), Offset(s * .35f, 0f), w)
                    drawLine(c, Offset(s, s * .65f), Offset(s, s), w); drawLine(c, Offset(s, s), Offset(s * .65f, s), w)
                }
                Spacer(Modifier.width(8.dp))
                Text("${topPage?.let { "Page $it. " } ?: ""}Tap to exit", fontFamily = InterFontFamily, fontSize = 13.sp, color = p.muted)
            }
        }

        CalmSnackbarHost(
            snackbar,
            Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = if (fullScreen) 56.dp else 84.dp)
        )
    }
    }

    // ── Sheets ──
    if (showTranslationSheet) {
        TranslationPickerSheet(
            onDismiss = { showTranslationSheet = false },
            onReady = {
                showTranslationSheet = false
                anchor = topVerse()
                Translations.setShowMeaning(context, true)
            }
        )
    }
    peek?.let { v ->
        AyahPeekSheet(
            v = v,
            translation = if (translationLang != null) Translations.ayah(loadedTranslation, v.surahNumber, v.ayahNumber) else null,
            languageLine = translationLang?.let { "${it.language}, ${it.translator}" },
            rtl = translationLang?.rtl == true,
            saved = v.bookmarkKey in savedKeys,
            onSave = { toggleSave(v) },
            onChooseTranslation = { peek = null; showTranslationSheet = true },
            onDismiss = { peek = null }
        )
    }
    if (showSettings) {
        ReadingSettingsSheet(
            theme = readingTheme,
            style = arabicFontStyle,
            fontSizeSp = fontSizeSp,
            fullScreen = fullScreen,
            keepScreenOn = keepScreenOn,
            translationLine = translationLang?.let { "${it.language}, ${it.translator}" } ?: "None yet",
            onTheme = { quranViewModel.setReadingTheme(it) },
            onStyle = { quranViewModel.setArabicFontStyle(it) },
            onFontSize = { quranViewModel.setFontSize(it) },
            onFullScreen = { setFullScreen(it) },
            onKeepScreenOn = { quranViewModel.toggleKeepScreenOn() },
            onChangeTranslation = { showSettings = false; showTranslationSheet = true },
            onDismiss = { showSettings = false }
        )
    }
    if (showSavedHere) {
        SavedHereSheet(
            title = if (isParaMode) "Saved in Juz $chapterId" else "Saved in ${surahDetail?.info?.transliteration ?: "this surah"}",
            stopped = lastReadBookmark?.takeIf { lr ->
                if (isParaMode) lr.mode == ReadMode.PARA && lr.id == chapterId else lr.surahNumber == chapterId
            },
            saved = savedHere,
            pageOf = { b -> QuranPageMapper.getPageForAyah(b.surahNumber, b.ayahNumber, paraHint) },
            onGo = { surah, ayah ->
                showSavedHere = false
                val idx = indexOfAyah(items, surah, ayah)
                if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
            },
            onAll = { showSavedHere = false; onOpenAllSaved() },
            onDismiss = { showSavedHere = false }
        )
    }
    if (showGoTo) {
        GoToSheet(
            isParaMode = isParaMode,
            maxAyah = if (isParaMode) null else surahDetail?.info?.versesCount,
            currentSurah = if (isParaMode) null else chapterId,
            onAyah = { ayah ->
                val surah = if (isParaMode) (top?.surahNumber ?: 1) else chapterId
                val idx = indexOfAyah(items, surah, ayah)
                if (idx >= 0) { showGoTo = false; scope.launch { listState.animateScrollToItem(idx) } }
                else note("There's no ayah $ayah here")
            },
            onPage = { page ->
                val idx = items.indexOfFirst {
                    when (it) {
                        is ReaderItem.Verse -> it.verse.page >= page
                        is ReaderItem.PageFlow -> it.page >= page
                        else -> false
                    }
                }
                val first = structure.firstNotNullOfOrNull { (it as? ReaderItem.Verse)?.verse?.page }
                val last = structure.lastOrNull { it is ReaderItem.Verse }?.let { (it as ReaderItem.Verse).verse.page }
                if (idx >= 0 && first != null && last != null && page in first..last) {
                    showGoTo = false; scope.launch { listState.animateScrollToItem(idx) }
                } else note("Page $page isn't in this ${if (isParaMode) "juz" else "surah"}")
            },
            onSurah = { n -> showGoTo = false; quranViewModel.selectSurah(n) },
            onDismiss = { showGoTo = false }
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Pieces of the page
// ─────────────────────────────────────────────────────────────────────────────

private fun arabicFamily(style: ArabicFontStyle) = if (style == ArabicFontStyle.INDO_PAK) IndoPakFontFamily else FontFamily.Serif
private fun arabicLine(style: ArabicFontStyle, size: Int) = if (style == ArabicFontStyle.INDO_PAK) (size * 2.2f).sp else (size * 2.0f).sp

/** A surah's opening: a small arch (a crescent in it at night) with its Arabic name, then the bismillah. */
@Composable
private fun SurahOpening(o: ReaderItem.Opening, p: ReaderPalette, fontSizeSp: Int, style: ArabicFontStyle) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = if (o.endOfPrevious != null) 6.dp else 10.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (o.endOfPrevious != null) {
            Text("End of ${o.endOfPrevious}", fontFamily = InterFontFamily, fontSize = 12.sp, color = p.muted, modifier = Modifier.padding(bottom = 14.dp))
        }
        val w = if (o.compact) 150.dp else 190.dp
        val h = if (o.compact) 92.dp else 118.dp
        Box(Modifier.size(w + 60.dp, h), contentAlignment = Alignment.BottomCenter) {
            Canvas(Modifier.matchParentSize()) {
                val aw = w.toPx(); val left = (size.width - aw) / 2f; val r = aw / 2f
                val stroke = 1.5.dp.toPx()
                val path = Path().apply {
                    moveTo(left, size.height)
                    lineTo(left, r)
                    arcTo(androidx.compose.ui.geometry.Rect(left, 0f, left + aw, aw), 180f, 180f, false)
                    lineTo(left + aw, size.height)
                }
                drawPath(path, p.gold, style = Stroke(stroke))
                drawLine(p.gold, Offset(0f, size.height - stroke / 2), Offset(size.width, size.height - stroke / 2), stroke)
                if (p.isNight) {
                    val cx = left + aw * 0.68f; val cy = 22.dp.toPx(); val cr = 8.dp.toPx()
                    drawCircle(p.accent, cr, Offset(cx, cy))
                    drawCircle(Color(0xFF17302A).copy(alpha = 1f), cr, Offset(cx + cr * 0.55f, cy - cr * 0.35f))
                } else {
                    val d = 3.dp.toPx(); val cy = 18.dp.toPx(); val cx = size.width / 2f
                    drawPath(Path().apply { moveTo(cx, cy - d); lineTo(cx + d, cy); lineTo(cx, cy + d); lineTo(cx - d, cy); close() }, p.gold)
                }
            }
            Text(
                o.nameArabic,
                style = TextStyle(fontFamily = FontFamily.Serif, fontSize = if (o.compact) 26.sp else 32.sp, textDirection = TextDirection.Rtl),
                color = p.accent,
                modifier = Modifier.padding(bottom = 10.dp)
            )
        }
        Text("${o.nameEnglish}, ${o.meaning}", fontFamily = FrauncesFontFamily, fontSize = if (o.compact) 18.sp else 21.sp, color = p.text, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
        Text(o.info, fontFamily = InterFontFamily, fontSize = 13.sp, color = p.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 2.dp))
        if (!o.bismillah.isNullOrBlank()) {
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Diamond(p.gold)
                Text(
                    o.bismillah,
                    style = TextStyle(fontFamily = arabicFamily(style), fontSize = (fontSizeSp - 1).coerceAtLeast(18).sp, textDirection = TextDirection.Rtl, textAlign = TextAlign.Center),
                    color = p.text,
                    modifier = Modifier.padding(horizontal = 12.dp).weight(1f, fill = false)
                )
                Diamond(p.gold)
            }
        }
    }
}

@Composable
private fun Diamond(c: Color) {
    Canvas(Modifier.size(7.dp)) {
        val s = size.width
        drawPath(Path().apply { moveTo(s / 2, 0f); lineTo(s, s / 2); lineTo(s / 2, s); lineTo(0f, s / 2); close() }, c)
    }
}

/** One mushaf page of flowing Arabic. Tap an ayah to open it; long-press to save it. */
@Composable
private fun PageFlowText(
    flow: ReaderItem.PageFlow,
    p: ReaderPalette,
    fontSizeSp: Int,
    style: ArabicFontStyle,
    savedKeys: Set<String>,
    selectedKey: String?,
    onLayout: (TextLayoutResult, List<IntRange>) -> Unit,
    onTap: (ReaderVerse) -> Unit,
    onLongPress: (ReaderVerse) -> Unit
) {
    val selectedInHere = selectedKey?.takeIf { k -> flow.verses.any { it.key == k } }
    val savedInHere = flow.verses.filter { it.bookmarkKey in savedKeys }.map { it.key }.toSet()
    // Ayah numbers are real text (not inline boxes), so justified lines can't push words over them.
    // The gold circle is painted behind the digits from where they actually land.
    data class Marker(val digits: IntRange, val saved: Boolean)
    val built = remember(flow, selectedInHere, savedInHere, p, fontSizeSp) {
        val ranges = ArrayList<IntRange>(flow.verses.size)
        val markers = ArrayList<Marker>(flow.verses.size)
        val digitStyle = SpanStyle(fontSize = (fontSizeSp * 0.52f).sp, fontFamily = FontFamily.Serif)
        val text = buildAnnotatedString {
            flow.verses.forEachIndexed { i, v ->
                val start = length
                val saved = v.key in savedInHere
                fun body() {
                    append(v.arabicText); append(" \u00A0")
                    val d0 = length
                    withStyle(digitStyle.copy(color = if (saved) Color.White else p.accent)) { append(v.ayahNumber.toArabicNumerals()) }
                    markers.add(Marker(d0 until length, saved))
                    append("\u00A0")
                }
                if (v.key == selectedInHere) withStyle(SpanStyle(background = p.soft)) { body() } else body()
                ranges.add(start until length)
                if (i < flow.verses.lastIndex) append(" ")
            }
        }
        Triple(text, ranges, markers)
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    fun verseAt(pos: Offset): ReaderVerse? {
        val l = layout ?: return null
        val off = l.getOffsetForPosition(pos)
        val i = built.second.indexOfFirst { off in it }
        return flow.verses.getOrNull(i)
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val markerRadius = with(density) { (fontSizeSp * 0.5f).sp.toPx() }
    val digitPx = with(density) { (fontSizeSp * 0.52f).sp.toPx() }
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val digitWidths = remember(fontSizeSp) { HashMap<String, Float>() }
    Text(
        text = built.first,
        style = TextStyle(
            fontFamily = arabicFamily(style),
            fontSize = fontSizeSp.sp,
            lineHeight = arabicLine(style, fontSizeSp),
            // Not justified: Android reports positions in justified text as if unstretched, which put ayah circles over words.
            textAlign = TextAlign.Start,
            textDirection = TextDirection.Rtl
        ),
        color = p.text,
        onTextLayout = { layout = it; onLayout(it, built.second) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 6.dp)
            .drawBehind {
                val l = layout ?: return@drawBehind
                val n = l.layoutInput.text.length
                built.third.forEach { m ->
                    if (m.digits.last >= n) return@forEach
                    // Arabic numbers inside right-to-left text report shifted boxes, so centre the circle
                    // between the two no-break spaces that wrap the number (those report true positions).
                    // Justified lines also stretch the space after the number, so anchor on the space before it:
                    // in right-to-left text its left edge is exactly where the digits begin.
                    if (m.digits.first < 1) return@forEach
                    val a = l.getBoundingBox(m.digits.first - 1)
                    val digitsText = l.layoutInput.text.text.substring(m.digits.first, m.digits.last + 1)
                    val w = digitWidths.getOrPut(digitsText) {
                        measurer.measure(androidx.compose.ui.text.AnnotatedString(digitsText), TextStyle(fontSize = (fontSizeSp * 0.52f).sp, fontFamily = FontFamily.Serif)).size.width.toFloat()
                    }
                    val right = a.left; val left = right - w
                    // Digits sit on the baseline; their middle is about a third of their size above it.
                    val line = l.getLineForOffset(m.digits.first)
                    val c = Offset((left + right) / 2f, l.getLineBaseline(line) - digitPx * 0.36f)
                    if (m.saved) drawCircle(p.gold, markerRadius, c)
                    drawCircle(p.gold, markerRadius, c, style = Stroke(1.2.dp.toPx()))
                }
            }
            .pointerInput(flow.key, built) {
                detectTapGestures(
                    onTap = { pos -> verseAt(pos)?.let(onTap) },
                    onLongPress = { pos -> verseAt(pos)?.let(onLongPress) }
                )
            }
            .semantics { contentDescription = "Page ${flow.page}, ayahs ${flow.verses.first().ayahNumber} to ${flow.verses.last().ayahNumber}. Tap an ayah to open it." }
            .testTag("reader_flow_${flow.page}")
    )
}

/** The round ayah number. Filled gold when saved. */
@Composable
private fun AyahMarker(n: Int, saved: Boolean, p: ReaderPalette) {
    Box(Modifier.fillMaxSize().padding(1.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f - 1.dp.toPx()
            if (saved) drawCircle(p.gold, r, center)
            drawCircle(p.gold, r, center, style = Stroke(1.2.dp.toPx()))
        }
        val digits = n.toArabicNumerals()
        Text(
            digits,
            fontSize = when { digits.length >= 3 -> 9.sp; digits.length == 2 -> 11.sp; else -> 13.sp },
            fontFamily = FontFamily.Serif,
            color = if (saved) Color.White else p.accent,
            maxLines = 1
        )
    }
}

@Composable
private fun PageLine(page: Int, p: ReaderPalette) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(1.dp).background(p.rule))
        Text("Page $page", fontFamily = InterFontFamily, fontSize = 12.sp, color = p.muted, modifier = Modifier.padding(horizontal = 12.dp))
        Box(Modifier.weight(1f).height(1.dp).background(p.rule))
    }
}

/** With meaning: one ayah, its meaning under it; a gold ribbon when saved. */
@Composable
private fun MeaningAyah(
    v: ReaderVerse,
    translation: AyahTranslation?,
    rtl: Boolean,
    latin: Boolean,
    saved: Boolean,
    selected: Boolean,
    p: ReaderPalette,
    fontSizeSp: Int,
    style: ArabicFontStyle,
    onTap: () -> Unit,
    onLongPress: () -> Unit
) {
    var notesOpen by remember { mutableStateOf(false) }
    val meaningSize = (fontSizeSp * if (rtl) 0.72f else 0.64f).coerceIn(15f, 26f)
    Column(
        Modifier
            .fillMaxWidth()
            .background(if (selected) p.soft else Color.Transparent)
            .drawBehind {
                drawLine(p.rule, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
                if (saved) {
                    val x = size.width - 22.dp.toPx() - 14.dp.toPx(); val w = 14.dp.toPx(); val h = 22.dp.toPx()
                    drawPath(Path().apply { moveTo(x, 0f); lineTo(x + w, 0f); lineTo(x + w, h); lineTo(x + w / 2, h * 0.72f); lineTo(x, h); close() }, p.gold)
                }
            }
            .pointerInput(v.key) { detectTapGestures(onTap = { onTap() }, onLongPress = { onLongPress() }) }
            .padding(horizontal = 24.dp, vertical = 18.dp)
            .semantics(mergeDescendants = true) { contentDescription = "Ayah ${v.surahNumber}:${v.ayahNumber}${if (saved) ", saved" else ""}" },
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp)) { AyahMarker(v.ayahNumber, saved, p) }
            Spacer(Modifier.width(10.dp))
            Text("${v.surahNumber}:${v.ayahNumber}", fontFamily = InterFontFamily, fontSize = 12.sp, color = p.muted)
        }
        Text(
            v.arabicText,
            style = TextStyle(
                fontFamily = arabicFamily(style), fontSize = fontSizeSp.sp, lineHeight = arabicLine(style, fontSizeSp),
                textDirection = TextDirection.Rtl, textAlign = TextAlign.Right
            ),
            color = p.text,
            modifier = Modifier.fillMaxWidth()
        )
        if (translation != null) {
            Column(Modifier.fillMaxWidth().testTag("ayah_meaning"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.align(if (rtl) Alignment.End else Alignment.Start).width(28.dp).height(1.5.dp).background(p.gold))
                Text(
                    translation.text,
                    style = TextStyle(
                        fontFamily = if (latin) InterFontFamily else FontFamily.Default,
                        fontSize = meaningSize.sp,
                        lineHeight = (meaningSize * if (rtl) 1.95f else 1.6f).sp,
                        textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr
                    ),
                    color = p.meaning,
                    modifier = Modifier.fillMaxWidth()
                )
                if (translation.footnotes.isNotBlank()) {
                    Text(
                        if (notesOpen) "Hide notes" else "Notes",
                        fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = p.accent,
                        modifier = Modifier
                            .align(if (rtl) Alignment.End else Alignment.Start)
                            .clip(RoundedCornerShape(50))
                            .clickable(role = Role.Button) { notesOpen = !notesOpen }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                    )
                    AnimatedVisibility(notesOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                        Text(
                            translation.footnotes,
                            style = TextStyle(
                                fontFamily = if (latin) InterFontFamily else FontFamily.Default,
                                fontSize = (meaningSize - 2f).sp,
                                lineHeight = ((meaningSize - 2f) * 1.55f).sp,
                                textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr
                            ),
                            color = p.muted,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EndCard(title: String, today: String, nextLabel: String?, p: ReaderPalette, onNext: () -> Unit, onBackToQuran: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 20.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(p.card)
            .padding(horizontal = 20.dp, vertical = 24.dp)
            .testTag("reader_end"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Canvas(Modifier.size(40.dp)) {
            val s = size.width; val st = 1.6.dp.toPx()
            val path = Path().apply {
                moveTo(s * 0.23f, s * 0.9f); lineTo(s * 0.23f, s * 0.42f)
                arcTo(androidx.compose.ui.geometry.Rect(s * 0.23f, s * 0.15f, s * 0.77f, s * 0.69f), 180f, 180f, false)
                lineTo(s * 0.77f, s * 0.9f); close()
            }
            drawPath(path, p.gold, style = Stroke(st))
            drawRect(p.accent, Offset(s * 0.23f, s * 0.73f), Size(s * 0.54f, s * 0.17f))
        }
        Text(title, fontFamily = FrauncesFontFamily, fontSize = 26.sp, color = p.text, textAlign = TextAlign.Center)
        Text(today, fontFamily = InterFontFamily, fontSize = 14.sp, color = p.muted, textAlign = TextAlign.Center)
        if (nextLabel != null) {
            ReaderButton(nextLabel, p, primary = true, onClick = onNext, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).testTag("reader_next_chapter"))
        }
        ReaderButton("Back to Quran", p, primary = false, onClick = onBackToQuran, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun ReaderButton(text: String, p: ReaderPalette, primary: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(50))
            .then(if (primary) Modifier.background(p.accent) else Modifier.border(1.5.dp, p.accent, RoundedCornerShape(50)))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = if (primary) p.onAccent else p.accent, textAlign = TextAlign.Center)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Icons (drawn, so they take the page colour)
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun ReaderIconButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    draw: androidx.compose.ui.graphics.drawscope.DrawScope.(Color) -> Unit
) {
    val c = LocalReaderTint.current.let { if (enabled) it else it.copy(alpha = 0.3f) }
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) { Canvas(Modifier.size(22.dp)) { draw(c) } }
}

private val LocalReaderTint = compositionLocalOf { Color(0xFF1B1B19) }

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBackArrow(c: Color) {
    val s = size.width; val w = 1.7.dp.toPx()
    drawLine(c, Offset(s * 0.82f, s / 2), Offset(s * 0.18f, s / 2), w, StrokeCap.Round)
    drawLine(c, Offset(s * 0.45f, s * 0.24f), Offset(s * 0.18f, s / 2), w, StrokeCap.Round)
    drawLine(c, Offset(s * 0.45f, s * 0.76f), Offset(s * 0.18f, s / 2), w, StrokeCap.Round)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawChevronLR(c: Color, left: Boolean) {
    val s = size.width; val w = 1.7.dp.toPx()
    val x0 = if (left) s * 0.62f else s * 0.38f; val x1 = if (left) s * 0.36f else s * 0.64f
    drawLine(c, Offset(x0, s * 0.24f), Offset(x1, s / 2), w, StrokeCap.Round)
    drawLine(c, Offset(x1, s / 2), Offset(x0, s * 0.76f), w, StrokeCap.Round)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRibbon(c: Color, filled: Boolean, fill: Color) {
    val s = size.width
    val path = Path().apply { moveTo(s * 0.27f, s * 0.12f); lineTo(s * 0.73f, s * 0.12f); lineTo(s * 0.73f, s * 0.88f); lineTo(s / 2, s * 0.7f); lineTo(s * 0.27f, s * 0.88f); close() }
    if (filled) drawPath(path, fill)
    drawPath(path, if (filled) fill else c, style = Stroke(1.6.dp.toPx(), join = StrokeJoin.Round))
}

@Composable
private fun Chevron(c: Color) {
    Canvas(Modifier.size(10.dp)) {
        val w = size.width
        drawLine(c, Offset(w * 0.1f, w * 0.35f), Offset(w * 0.5f, w * 0.72f), 1.6.dp.toPx(), StrokeCap.Round)
        drawLine(c, Offset(w * 0.5f, w * 0.72f), Offset(w * 0.9f, w * 0.35f), 1.6.dp.toPx(), StrokeCap.Round)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Sheets (app colours)
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalmSheet(onDismiss: () -> Unit, tag: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = com.example.ui.theme.QuranBaantoDesignSystem.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(Modifier.padding(top = 12.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(colors.gold))
        }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 26.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
                .testTag(tag),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content
        )
    }
}

@Composable
private fun SheetTitle(text: String) {
    val colors = com.example.ui.theme.QuranBaantoDesignSystem.colors
    Text(text, fontFamily = FrauncesFontFamily, fontSize = 26.sp, lineHeight = 32.sp, color = colors.text)
}

@Composable
private fun SheetLabel(text: String) {
    val colors = com.example.ui.theme.QuranBaantoDesignSystem.colors
    Text(text, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.text)
}

@Composable
internal fun CalmSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, tags: List<String>? = null) {
    val colors = com.example.ui.theme.QuranBaantoDesignSystem.colors
    Row(
        modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(50))
            .border(1.5.dp, colors.gold, RoundedCornerShape(50))
    ) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(if (on) colors.pine else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(i) }
                    .then(if (tags != null) Modifier.testTag(tags[i]) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                Text(o, fontFamily = InterFontFamily, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, fontSize = 14.sp, color = if (on) colors.onPine else colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Tap an ayah: its meaning and Save, Copy, Share. */
@Composable
private fun AyahPeekSheet(
    v: ReaderVerse,
    translation: AyahTranslation?,
    languageLine: String?,
    rtl: Boolean,
    saved: Boolean,
    onSave: () -> Unit,
    onChooseTranslation: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = com.example.ui.theme.QuranBaantoDesignSystem.colors
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var notes by remember { mutableStateOf(false) }
    val shareText = buildString {
        append(v.arabicText)
        if (translation != null) { append("\n\n"); append(translation.text) }
        append("\n\n${v.surahNameEnglish} ${v.surahNumber}:${v.ayahNumber}")
    }
    CalmSheet(onDismiss, "ayah_peek") {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${v.surahNameEnglish} ${v.surahNumber}:${v.ayahNumber}", fontFamily = FrauncesFontFamily, fontSize = 22.sp, color = colors.text, modifier = Modifier.weight(1f))
            Text("Page ${v.page}", fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText)
        }
        if (translation != null) {
            Text(
                translation.text,
                style = TextStyle(fontFamily = if (rtl) FontFamily.Default else InterFontFamily, fontSize = 16.sp, lineHeight = if (rtl) 30.sp else 25.sp, textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr),
                color = colors.text
            )
            if (languageLine != null) Text(languageLine, fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText)
            if (translation.footnotes.isNotBlank()) {
                Text(
                    if (notes) "Hide notes" else "Notes",
                    fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.pineText,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button) { notes = !notes }.padding(vertical = 4.dp)
                )
                AnimatedVisibility(notes) { Text(translation.footnotes, fontFamily = InterFontFamily, fontSize = 14.sp, lineHeight = 21.sp, color = colors.mutedText) }
            }
        } else {
            Text("Choose a translation to see the meaning of each ayah here.", fontFamily = InterFontFamily, fontSize = 14.sp, lineHeight = 20.sp, color = colors.mutedText)
            Text(
                "Choose a translation",
                fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.pineText,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button) { onChooseTranslation() }.padding(vertical = 4.dp).testTag("peek_choose_translation")
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CalmPrimaryButton(if (saved) "Saved" else "Save", onClick = { onSave() }, height = 46.dp, modifier = Modifier.weight(1f).testTag("peek_save"))
            CalmOutlineButton("Copy", onClick = {
                clipboard.setText(AnnotatedString(shareText))
                onDismiss()
            }, modifier = Modifier.weight(1f).testTag("peek_copy"))
            CalmOutlineButton("Share", onClick = {
                val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, shareText) }
                try { context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
            }, modifier = Modifier.weight(1f).testTag("peek_share"))
        }
    }
}

/** Aa: script, size, page colour, full screen, screen on, translation. */
@Composable
private fun ReadingSettingsSheet(
    theme: ReadingTheme,
    style: ArabicFontStyle,
    fontSizeSp: Int,
    fullScreen: Boolean,
    keepScreenOn: Boolean,
    translationLine: String,
    onTheme: (ReadingTheme) -> Unit,
    onStyle: (ArabicFontStyle) -> Unit,
    onFontSize: (Int) -> Unit,
    onFullScreen: (Boolean) -> Unit,
    onKeepScreenOn: () -> Unit,
    onChangeTranslation: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = com.example.ui.theme.QuranBaantoDesignSystem.colors
    CalmSheet(onDismiss, "reading_settings") {
        SheetTitle("Reading")
        SheetLabel("Script")
        CalmSegmented(listOf("Uthmani", "Indo-Pak"), if (style == ArabicFontStyle.INDO_PAK) 1 else 0, { onStyle(if (it == 1) ArabicFontStyle.INDO_PAK else ArabicFontStyle.UTHMANI) })
        Row(verticalAlignment = Alignment.CenterVertically) {
            SheetLabel("Text size"); Spacer(Modifier.weight(1f))
            Text("$fontSizeSp", fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("A", fontFamily = FrauncesFontFamily, fontSize = 15.sp, color = colors.text)
            Slider(
                value = fontSizeSp.toFloat(),
                onValueChange = { onFontSize(it.toInt()) },
                valueRange = 18f..42f,
                steps = 11,
                colors = SliderDefaults.colors(thumbColor = colors.pine, activeTrackColor = colors.pine, inactiveTrackColor = colors.rules, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp).testTag("reading_text_size")
            )
            Text("A", fontFamily = FrauncesFontFamily, fontSize = 24.sp, color = colors.text)
        }
        SheetLabel("Page colour")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(ReadingTheme.DEFAULT to "Light", ReadingTheme.SEPIA to "Sepia", ReadingTheme.DARK to "Night").forEach { (t, name) ->
                val rp = readerPalette(t)
                val on = t == theme
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (t == ReadingTheme.DEFAULT) Color(0xFFFBF7EE) else rp.bg)
                            .border(if (on) 2.dp else 1.dp, if (on) colors.pineStrokes else colors.rules, RoundedCornerShape(14.dp))
                            .clickable(role = Role.RadioButton, onClickLabel = "$name page") { onTheme(t) }
                            .testTag("page_colour_$name"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("بِسْمِ", fontFamily = FontFamily.Serif, fontSize = 20.sp, color = rp.text)
                        if (t == ReadingTheme.DARK) {
                            Canvas(Modifier.align(Alignment.TopEnd).padding(9.dp).size(10.dp)) {
                                drawCircle(Color(0xFFE2C891), size.width / 2)
                                drawCircle(rp.bg, size.width / 2, Offset(size.width * 0.78f, size.height * 0.3f))
                            }
                        }
                    }
                    Text(name, fontFamily = InterFontFamily, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, fontSize = 13.sp, color = if (on) colors.text else colors.mutedText)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.rules))
        SettingSwitch("Full screen", "Hide the bars; tap the line at the bottom to bring them back", fullScreen, onFullScreen, "reading_full_screen")
        SettingSwitch("Keep screen on while reading", null, keepScreenOn, { onKeepScreenOn() }, "reading_keep_on")
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { onChangeTranslation() }.padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                SheetLabel("Translation")
                Text(translationLine, fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText)
            }
            Text("Change", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.pineText)
        }
    }
}

@Composable
private fun SettingSwitch(title: String, sub: String?, on: Boolean, onChange: (Boolean) -> Unit, tag: String) {
    val colors = com.example.ui.theme.QuranBaantoDesignSystem.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Switch) { onChange(!on) }.padding(vertical = 4.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            SheetLabel(title)
            if (sub != null) Text(sub, fontFamily = InterFontFamily, fontSize = 13.sp, lineHeight = 18.sp, color = colors.mutedText)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = on, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = colors.pine, checkedThumbColor = colors.onPine, uncheckedTrackColor = colors.rules, uncheckedBorderColor = colors.rules, uncheckedThumbColor = colors.background)
        )
    }
}

/** The ribbon: where you stopped, and what's saved in this surah or juz. */
@Composable
private fun SavedHereSheet(
    title: String,
    stopped: LastReadBookmark?,
    saved: List<LastReadBookmark>,
    pageOf: (LastReadBookmark) -> Int,
    onGo: (surah: Int, ayah: Int) -> Unit,
    onAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = com.example.ui.theme.QuranBaantoDesignSystem.colors
    CalmSheet(onDismiss, "saved_here") {
        SheetTitle(title)
        if (stopped != null) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.card).clickable { onGo(stopped.surahNumber, stopped.ayahNumber) }.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Where you stopped", fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText)
                    Text("Ayah ${stopped.surahNumber}:${stopped.ayahNumber}, page ${pageOf(stopped)}", fontFamily = FrauncesFontFamily, fontSize = 18.sp, color = colors.text)
                }
                com.example.ui.components.CalmSmallButton("Go", onClick = { onGo(stopped.surahNumber, stopped.ayahNumber) }, filled = true)
            }
        }
        if (saved.isEmpty()) {
            Text("Nothing saved here yet. Tap an ayah while reading and choose Save to keep it here.", fontFamily = InterFontFamily, fontSize = 14.sp, lineHeight = 20.sp, color = colors.mutedText)
        } else {
            Column {
                saved.forEach { b ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onGo(b.surahNumber, b.ayahNumber) }.padding(vertical = 14.dp).testTag("saved_here_${b.surahNumber}_${b.ayahNumber}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Canvas(Modifier.size(12.dp, 18.dp)) {
                            val w = size.width; val h = size.height
                            drawPath(Path().apply { moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, h); lineTo(w / 2, h * 0.72f); lineTo(0f, h); close() }, colors.gold)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Ayah ${b.surahNumber}:${b.ayahNumber}", fontFamily = FrauncesFontFamily, fontSize = 18.sp, color = colors.text)
                            Text("Page ${pageOf(b)}", fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText)
                        }
                        Text(
                            b.ayahText.split(' ').take(3).joinToString(" "),
                            style = TextStyle(fontFamily = FontFamily.Serif, fontSize = 18.sp, textDirection = TextDirection.Rtl),
                            color = colors.pineText, maxLines = 1
                        )
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.rules))
                }
            }
        }
        Text(
            "All saved ayahs",
            fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.pineText,
            modifier = Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button) { onAll() }.padding(vertical = 4.dp)
        )
    }
}

/** Tap the title: an ayah or page here, or another surah (two letters find it). */
@Composable
private fun GoToSheet(
    isParaMode: Boolean,
    maxAyah: Int?,
    currentSurah: Int?,
    onAyah: (Int) -> Unit,
    onPage: (Int) -> Unit,
    onSurah: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = com.example.ui.theme.QuranBaantoDesignSystem.colors
    var mode by remember { mutableIntStateOf(0) }
    var number by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    fun go() { number.toIntOrNull()?.let { if (mode == 0) onAyah(it) else onPage(it) } }
    CalmSheet(onDismiss, "go_to") {
        SheetTitle("Go to")
        CalmSegmented(listOf("Ayah", "Page"), mode, { mode = it; number = "" }, tags = listOf("go_to_ayah", "go_to_page"))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CalmField(
                value = number,
                onValue = { number = it.filter { c -> c.isDigit() }.take(3) },
                placeholder = if (mode == 1) "Page 1 to 604" else if (maxAyah != null) "Ayah 1 to $maxAyah" else "Ayah number",
                keyboard = KeyboardType.Number,
                ime = ImeAction.Go,
                onIme = { go() },
                modifier = Modifier.weight(1f).testTag("go_to_number")
            )
            CalmPrimaryButton("Go", onClick = { go() }, enabled = number.isNotEmpty(), height = 52.dp, modifier = Modifier.width(88.dp))
        }
        SheetLabel(if (isParaMode) "A surah" else "Another surah")
        CalmField(value = query, onValue = { query = it }, placeholder = "Search, e.g. ka or 18", keyboard = KeyboardType.Text, ime = ImeAction.Search, onIme = {}, modifier = Modifier.fillMaxWidth().testTag("go_to_search"))
        val results = remember(query, currentSurah) {
            if (query.isBlank()) {
                val c = currentSurah ?: 1
                com.example.data.quran.SurahCatalog.ALL_SURAHS.filter { it.number in (c - 1)..(c + 1) }
            } else SurahSearch.search(query).take(6)
        }
        Column {
            results.forEach { s ->
                val cur = s.number == currentSurah
                Row(
                    Modifier.fillMaxWidth().clickable { onSurah(s.number) }.padding(vertical = 11.dp).testTag("go_to_surah_${s.number}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).then(if (cur) Modifier.background(colors.pine) else Modifier.border(1.dp, colors.gold, CircleShape)),
                        contentAlignment = Alignment.Center
                    ) { Text("${s.number}", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = if (cur) colors.onPine else colors.text) }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.transliteration, fontFamily = FrauncesFontFamily, fontSize = 18.sp, color = colors.text)
                        Text(if (cur) "${s.versesCount} ayahs. Reading now" else "${s.versesCount} ayahs", fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText)
                    }
                    Text(s.arabicName, style = TextStyle(fontFamily = FontFamily.Serif, fontSize = 20.sp, textDirection = TextDirection.Rtl), color = colors.pineText)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(colors.rules))
            }
        }
    }
}

@Composable
internal fun CalmField(
    value: String,
    onValue: (String) -> Unit,
    placeholder: String,
    keyboard: KeyboardType,
    ime: ImeAction,
    onIme: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = com.example.ui.theme.QuranBaantoDesignSystem.colors
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    BasicTextField(
        value = value,
        onValueChange = onValue,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ime),
        keyboardActions = KeyboardActions(onAny = { onIme(); focus.clearFocus() }),
        textStyle = TextStyle(fontFamily = InterFontFamily, fontSize = 17.sp, color = colors.text),
        cursorBrush = SolidColor(colors.pineStrokes),
        modifier = modifier
            .border(1.dp, colors.mutedText.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 15.dp),
        decorationBox = { inner ->
            if (value.isEmpty()) Text(placeholder, fontFamily = InterFontFamily, fontSize = 17.sp, color = colors.mutedText, maxLines = 1)
            inner()
        }
    )
}

/**
 * Decides when a page counts as read. Pure logic (no Compose), so it can be tested.
 */
internal class ReaderPageTracker {
    private var currentPage: Int? = null
    private var currentVerse: Any? = null
    private var shownSince = 0L
    private val counted = mutableSetOf<Int>()

    /**
     * A new page is at the top. Returns the previous page's verse if that page should now count
     * (you moved forward past it after reading it for long enough).
     */
    fun <V> onPageShown(page: Int, verse: V, now: Long): V? {
        val previous = currentPage
        @Suppress("UNCHECKED_CAST")
        val previousVerse = currentVerse as V?
        val readFor = now - shownSince
        currentPage = page
        currentVerse = verse
        shownSince = now
        if (previous != null && page > previous && readFor >= PASS_MS && counted.add(previous)) {
            return previousVerse
        }
        return null
    }

    /** Called after [STAY_MS] on [page]: true if it still is the page and hasn't counted yet. */
    fun markStayed(page: Int): Boolean = currentPage == page && counted.add(page)

    companion object {
        const val STAY_MS = 30_000L
        const val PASS_MS = 12_000L
    }
}
