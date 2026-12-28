package com.example.ui.quran

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.quran.TranslationLanguage
import com.example.data.quran.TranslationState
import com.example.data.quran.Translations
import com.example.ui.components.CalmSmallButton
import com.example.ui.components.rememberMotionEnabled
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The five languages, each with its state: Download, a filling ring while it downloads,
 * Use, a tick when it's the one in use, or Update when QuranEnc has a newer version.
 * Shared by the reader's first-time sheet and Settings.
 */
@Composable
fun TranslationLanguageList(
    modifier: Modifier = Modifier,
    allowRemove: Boolean = false,
    onPicked: (String) -> Unit = {}
) {
    val context = LocalContext.current
    remember { Translations.init(context) }
    val states by Translations.states.collectAsState()
    val activeKey by Translations.activeKey.collectAsState()
    val updates by Translations.updates.collectAsState()
    val colors = QuranBaantoDesignSystem.colors
    // The phone's language goes first if it's one of the five.
    val ordered = remember {
        val phone = java.util.Locale.getDefault().language
        Translations.ALL.sortedByDescending { it.isoCode == phone || (phone == "in" && it.isoCode == "id") }
    }
    Column(modifier.fillMaxWidth()) {
        ordered.forEachIndexed { i, lang ->
            TranslationLanguageRow(
                lang = lang,
                state = states[lang.key] ?: TranslationState.NotDownloaded,
                inUse = activeKey == lang.key,
                update = updates[lang.key],
                allowRemove = allowRemove,
                onDownload = { Translations.download(context, lang.key) },
                onCancel = { Translations.cancel(context, lang.key) },
                onUse = {
                    Translations.setActive(context, lang.key)
                    onPicked(lang.key)
                },
                onRemove = { Translations.delete(context, lang.key) }
            )
            if (i < ordered.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(colors.softNeutral))
        }
    }
}

@Composable
private fun TranslationLanguageRow(
    lang: TranslationLanguage,
    state: TranslationState,
    inUse: Boolean,
    update: String?,
    allowRemove: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onUse: () -> Unit,
    onRemove: () -> Unit
) {
    val colors = QuranBaantoDesignSystem.colors
    val ready = state as? TranslationState.Ready
    val latin = !lang.rtl && lang.isoCode != "hi"
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .then(if (ready != null && !inUse) Modifier.clickable(role = Role.Button, onClickLabel = "Use ${lang.language}") { onUse() } else Modifier)
            .padding(vertical = 12.dp)
            .testTag("translation_row_${lang.key}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                lang.nativeName,
                style = TextStyle(
                    fontFamily = if (latin) FrauncesFontFamily else FontFamily.Default,
                    fontSize = if (latin) 20.sp else 19.sp,
                    textDirection = TextDirection.Content
                ),
                color = colors.text
            )
            Text(
                if (latin) lang.translator else "${lang.language} · ${lang.translator}",
                fontFamily = InterFontFamily,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = colors.mutedText,
                maxLines = 2
            )
            val status: Pair<String, Color>? = when {
                state is TranslationState.Failed -> state.message to colors.wineText
                state is TranslationState.Downloading -> "Downloading…" to colors.mutedText
                ready != null && update != null -> "A newer version is out" to colors.pineText
                ready != null && inUse -> "In use · ${Translations.sizeLabel(ready.bytes)}" to colors.pineText
                ready != null -> "Downloaded · ${Translations.sizeLabel(ready.bytes)}" to colors.mutedText
                else -> null
            }
            if (status != null) {
                Text(
                    status.first,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    color = status.second,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
            if (allowRemove && ready != null) {
                Text(
                    "Remove",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    color = colors.mutedText,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .clickable(role = Role.Button, onClickLabel = "Remove ${lang.language}") { onRemove() }
                        .padding(vertical = 4.dp)
                        .testTag("translation_remove_${lang.key}")
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        val key = when {
            state is TranslationState.Downloading -> "ring"
            ready != null && update != null -> "update"
            ready != null && inUse -> "tick"
            ready != null -> "use"
            state is TranslationState.Failed -> "retry"
            else -> "download"
        }
        val motion = rememberMotionEnabled()
        AnimatedContent(
            targetState = key,
            transitionSpec = {
                if (motion) (fadeIn(tween(200)) + scaleIn(initialScale = 0.85f, animationSpec = tween(220))) togetherWith fadeOut(tween(120))
                else fadeIn(snap()) togetherWith fadeOut(snap())
            },
            contentAlignment = Alignment.CenterEnd,
            label = "translationAction"
        ) { k ->
            when (k) {
                "ring" -> DownloadRing(
                    progress = (state as? TranslationState.Downloading)?.progress ?: 0f,
                    onCancel = onCancel,
                    label = lang.language
                )
                "tick" -> InUseTick()
                "use" -> CalmSmallButton("Use", onClick = onUse, modifier = Modifier.testTag("translation_use_${lang.key}"))
                "update" -> CalmSmallButton("Update", onClick = onDownload, modifier = Modifier.testTag("translation_update_${lang.key}"))
                "retry" -> CalmSmallButton("Try again", onClick = onDownload, modifier = Modifier.testTag("translation_download_${lang.key}"))
                else -> CalmSmallButton("Download", onClick = onDownload, modifier = Modifier.testTag("translation_download_${lang.key}"))
            }
        }
    }
}

/** A ring that fills as the download goes; tap it to stop. */
@Composable
private fun DownloadRing(progress: Float, onCancel: () -> Unit, label: String) {
    val colors = QuranBaantoDesignSystem.colors
    val motion = rememberMotionEnabled()
    val shown by animateFloatAsState(progress, if (motion) tween(250) else snap(), label = "ring")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "${(progress * 100).toInt()}%",
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            color = colors.mutedText
        )
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClickLabel = "Stop downloading $label") { onCancel() }
                .semantics { contentDescription = "Downloading $label, ${(progress * 100).toInt()} percent. Tap to stop." }
                .testTag("translation_ring"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(30.dp)) {
                val sw = 3.dp.toPx()
                drawCircle(colors.softNeutral, radius = size.minDimension / 2 - sw / 2, style = Stroke(sw))
                drawArc(
                    colors.pineStrokes,
                    startAngle = -90f,
                    sweepAngle = 360f * shown,
                    useCenter = false,
                    style = Stroke(sw, cap = StrokeCap.Round)
                )
                // A small square in the middle: "stop".
                val s = 7.dp.toPx()
                drawRect(colors.pineStrokes, topLeft = Offset(center.x - s / 2, center.y - s / 2), size = androidx.compose.ui.geometry.Size(s, s))
            }
        }
    }
}

@Composable
private fun InUseTick() {
    val colors = QuranBaantoDesignSystem.colors
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(colors.pine)
            .semantics { contentDescription = "In use" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(14.dp)) {
            val s = size.width
            val c = Color.White
            val sw = 2.2.dp.toPx()
            drawLine(c, Offset(s * 0.1f, s * 0.55f), Offset(s * 0.4f, s * 0.85f), sw, StrokeCap.Round)
            drawLine(c, Offset(s * 0.4f, s * 0.85f), Offset(s * 0.92f, s * 0.2f), sw, StrokeCap.Round)
        }
    }
}

/**
 * The first time "With meaning" is tapped: pick a language. When its download finishes (or a
 * downloaded one is picked) the sheet closes by itself and the meanings unfold.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslationPickerSheet(
    onDismiss: () -> Unit,
    onReady: () -> Unit
) {
    val colors = QuranBaantoDesignSystem.colors
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val activeKey by Translations.activeKey.collectAsState()
    val startKey = remember { activeKey }
    var finished by remember { mutableStateOf(false) }
    fun finish() {
        if (finished) return
        finished = true
        scope.launch {
            delay(450)
            sheetState.hide()
            onReady()
        }
    }
    // A download finishing makes that language active; that is our cue.
    LaunchedEffect(activeKey) {
        if (activeKey != null && activeKey != startKey) finish()
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.gold)
            )
        }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
                .testTag("translation_sheet"),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                "Choose a translation",
                fontFamily = FrauncesFontFamily,
                fontSize = 28.sp,
                lineHeight = 34.sp,
                color = colors.text,
                modifier = Modifier.padding(top = 8.dp)
            )
            Text(
                "The meaning appears under each ayah. It downloads once, then works offline. You can change it any time in Settings.",
                fontFamily = InterFontFamily,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = colors.mutedText
            )
            Spacer(Modifier.height(8.dp))
            TranslationLanguageList(onPicked = { if (it == startKey) finish() })
            Spacer(Modifier.height(10.dp))
            Text(
                "Translations of the meanings from QuranEnc.com",
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                color = colors.mutedText
            )
        }
    }
    // Nothing to download if one is already in use: picking it again just closes.
    LaunchedEffect(Unit) {
        Translations.init(context)
    }
}
