package com.example.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.firebase.ProfileCard
import com.example.ui.components.CalmIconButton
import com.example.ui.distribution.InitialAvatar
import com.example.ui.streak.TileArt
import com.example.ui.streak.Tiles
import com.example.ui.streak.tileState
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Who wants to see whose profile, set before opening the "profile_other" screen. */
object ProfileLinks {
    data class Other(val name: String, val isCircle: Boolean, val code: String, val ownerHash: String?, val sharedLine: String)
    var other by mutableStateOf<Other?>(null)
}

private fun sinceText(since: String): String {
    val parts = since.split("-")
    val month = parts.getOrNull(1)?.toIntOrNull() ?: return ""
    val name = java.time.Month.of(month.coerceIn(1, 12)).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)
    return "Reading with Quran Baanto since $name ${parts[0]}"
}

/** Your own profile: the cog opens Settings. */
@Composable
fun MyProfileScreen(onBack: () -> Unit, onOpenSettings: () -> Unit, onOpenPath: () -> Unit) {
    val context = LocalContext.current
    var card by remember { mutableStateOf<ProfileCard?>(null) }
    LaunchedEffect(Unit) { card = withContext(Dispatchers.IO) { runCatching { com.example.data.firebase.ProfileSync.mine(context) }.getOrNull() } }
    ProfileBody(
        card = card, subtitle = card?.since?.let { sinceText(it) } ?: "", onBack = onBack, onOpenSettings = onOpenSettings, onOpenPath = onOpenPath,
        footer = "Only people in your rooms and circles can see this page. No public rankings.", own = true
    )
}

/** Someone in one of your rooms or circles. */
@Composable
fun OtherProfileScreen(onBack: () -> Unit) {
    val other = ProfileLinks.other
    var card by remember { mutableStateOf<ProfileCard?>(null) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(other) {
        val o = other
        card = if (o?.ownerHash == null) null else withContext(Dispatchers.IO) { com.example.data.firebase.ProfileSync.fetch(o.isCircle, o.code, o.ownerHash) }
        loaded = true
    }
    val name = card?.name ?: other?.name ?: "Someone"
    ProfileBody(
        card = card, subtitle = other?.sharedLine ?: "", onBack = onBack, onOpenSettings = null, onOpenPath = null,
        footer = null, own = false, fallbackName = name,
        empty = if (loaded && card == null) "$name hasn't shared a profile yet. It appears once they open the latest Quran Baanto." else null
    )
}

@Composable
private fun ProfileBody(
    card: ProfileCard?,
    subtitle: String,
    onBack: () -> Unit,
    onOpenSettings: (() -> Unit)?,
    onOpenPath: (() -> Unit)?,
    footer: String?,
    own: Boolean,
    fallbackName: String = "",
    empty: String? = null
) {
    val colors = QuranBaantoDesignSystem.colors
    val name = card?.name ?: fallbackName
    val longest = card?.longestStreakDays ?: 0
    val latest = (Tiles.earned(longest) - 1).takeIf { it >= 0 }
    Column(
        Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState()).padding(bottom = 28.dp)
            .testTag(if (own) "my_profile" else "other_profile")
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            CalmIconButton(description = "Back", onClick = onBack, draw = { c ->
                val w = size.width; val sw = 1.7.dp.toPx()
                drawLine(c, Offset(w * .82f, w / 2), Offset(w * .18f, w / 2), sw, StrokeCap.Round)
                drawLine(c, Offset(w * .45f, w * .24f), Offset(w * .18f, w / 2), sw, StrokeCap.Round)
                drawLine(c, Offset(w * .45f, w * .76f), Offset(w * .18f, w / 2), sw, StrokeCap.Round)
            })
            if (onOpenSettings != null) {
                CalmIconButton(description = "Settings", onClick = onOpenSettings, modifier = Modifier.testTag("profile_settings"), draw = { c ->
                    val s = size.width; val r = s * .16f; val w = 1.6.dp.toPx()
                    drawCircle(c, r, Offset(s / 2, s / 2), style = androidx.compose.ui.graphics.drawscope.Stroke(w))
                    for (k in 0 until 8) {
                        val a = Math.toRadians(45.0 * k)
                        drawLine(c, Offset(s / 2 + (s * .26f) * kotlin.math.cos(a).toFloat(), s / 2 + (s * .26f) * kotlin.math.sin(a).toFloat()),
                            Offset(s / 2 + (s * .36f) * kotlin.math.cos(a).toFloat(), s / 2 + (s * .36f) * kotlin.math.sin(a).toFloat()), w * 1.6f, StrokeCap.Round)
                    }
                    drawCircle(c, s * .28f, Offset(s / 2, s / 2), style = androidx.compose.ui.graphics.drawscope.Stroke(w))
                })
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            InitialAvatar(name, 88.dp, filled = true)
            Text(name, fontFamily = FrauncesFontFamily, fontSize = 28.sp, color = colors.text, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp).testTag("profile_name"))
            if (subtitle.isNotBlank()) Text(subtitle, fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText, textAlign = TextAlign.Center)
            if (latest != null) {
                Row(
                    Modifier.clip(RoundedCornerShape(18.dp)).background(colors.card).padding(start = 8.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TileArt(latest, com.example.ui.streak.TileState.EARNED, 26.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Latest tile: ${Tiles.all[latest].name}", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = colors.text)
                }
            }
        }
        if (empty != null) {
            Text(empty, fontFamily = InterFontFamily, fontSize = 14.sp, lineHeight = 20.sp, color = colors.mutedText, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(28.dp))
        } else {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Stat("${card?.currentStreakDays ?: "–"}", "day streak", Modifier.weight(1f))
                    Stat("${card?.longestStreakDays ?: "–"}", "longest streak", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Stat(card?.pagesThisYear?.let { "%,d".format(it) } ?: "–", "pages this year", Modifier.weight(1f))
                    Stat("${card?.khatms ?: "–"}", "khatms shared", Modifier.weight(1f))
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp), verticalAlignment = Alignment.Bottom) {
                Text("Tiles", fontFamily = FrauncesFontFamily, fontSize = 20.sp, color = colors.text, modifier = Modifier.weight(1f))
                if (onOpenPath != null) Text("Your path", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.pineText,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { onOpenPath() }.padding(horizontal = 4.dp, vertical = 8.dp))
            }
            Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for (row in 0 until 2) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        for (col in 0 until 5) { val i = row * 5 + col; TileArt(i, tileState(i, longest), 58.dp) }
                    }
                }
            }
        }
        if (footer != null) {
            Row(
                Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, colors.rules, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(footer, fontFamily = InterFontFamily, fontSize = 12.sp, lineHeight = 17.sp, color = colors.mutedText)
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    val colors = QuranBaantoDesignSystem.colors
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(colors.card).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(value, fontFamily = FrauncesFontFamily, fontSize = 28.sp, color = colors.text, maxLines = 1)
        Text(label, fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText, maxLines = 1)
    }
}

/** Home's profile button: your initial, with your latest tile on its corner. */
@Composable
fun ProfileButton(name: String, longest: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val latest = (Tiles.earned(longest) - 1).takeIf { it >= 0 }
    Box(
        modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Your profile") { onClick() }.testTag("home_profile_button"),
        contentAlignment = Alignment.Center
    ) {
        InitialAvatar(name.ifBlank { "You" }, 44.dp, filled = true)
        if (latest != null) Box(Modifier.align(Alignment.BottomEnd)) { TileArt(latest, com.example.ui.streak.TileState.EARNED, 20.dp) }
    }
}

/** Opens someone's profile from a room or circle (provided by the app's main screen). */
val LocalOpenProfile = staticCompositionLocalOf<((ProfileLinks.Other) -> Unit)?> { null }

/** Makes a name tappable to open that person's profile, when we know who they are online. */
@Composable
fun Modifier.opensProfile(name: String, isCircle: Boolean, code: String?, ownerHash: String?, sharedLine: String): Modifier {
    val open = LocalOpenProfile.current
    if (open == null || code.isNullOrBlank() || ownerHash.isNullOrBlank()) return this
    return this.clickable(role = Role.Button, onClickLabel = "See $name's profile") {
        open(ProfileLinks.Other(name, isCircle, code, ownerHash, sharedLine))
    }
}
