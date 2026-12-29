package com.example.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.quran.ArabicFontStyle
import com.example.ui.components.Toggle
import com.example.ui.components.WaveDivider
import com.example.ui.components.WaveSlider
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem
import com.example.ui.viewmodel.DistributionViewModel
import com.example.ui.viewmodel.QuranViewModel
import com.example.util.KhatmNotificationHelper
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * EXACT SETTINGS SCREEN IMPLEMENTATION
 * Matches attached target screenshots precisely in both Light and Dark modes.
 *
 * Visual Rules:
 * - 28dp side margins, 390dp reference width.
 * - Sections in order:
 *   1. Room Profile & Reminders (open field with wave underline, Firebase ID line,
 *      wine outline delete pill, 40x22 pine toggle with cream knob).
 *   2. Appearance (two arch-shaped previews: Warm Parchment and Evening Sky with check badge).
 *   3. Mushaf Script & Size (two 46dp pills, wavy track slider, live verse preview with wine ayah marker).
 *   4. Privacy & Data Safety (gold outline pill).
 *   5. Footer (Fraunces version & Hambasy Studios).
 * - No cards, rounded rectangle boxes, shadows, gradients, or emoji anywhere.
 * - High-performance GPU rendering without layout wrapping or stutter.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    isDarkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    quranViewModel: QuranViewModel? = null,
    distributionViewModel: DistributionViewModel? = null
) {
    val context = LocalContext.current
    val colors = QuranBaantoDesignSystem.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val fontSizeSp by quranViewModel?.fontSizeSp?.collectAsState()
        ?: remember { mutableIntStateOf(24) }
    val fontStyle by quranViewModel?.arabicFontStyle?.collectAsState()
        ?: remember { mutableStateOf(ArabicFontStyle.UTHMANI) }

    val savedProfileName by distributionViewModel?.userProfileName?.collectAsState()
        ?: remember { mutableStateOf("") }
    val notificationsEnabled by distributionViewModel?.notificationsEnabled?.collectAsState()
        ?: remember { mutableStateOf(true) }
    val firebaseProfile by distributionViewModel?.firebaseUserProfile?.collectAsState()
        ?: remember { mutableStateOf(null) }

    // The draft is the source of truth while the sheet is open. It is filled once from the saved
    // name and never overwritten by it again, so a slow save can't eat the last letter typed.
    var localNameDraft by remember { mutableStateOf(savedProfileName) }
    var nameTouched by remember { mutableStateOf(false) }
    LaunchedEffect(savedProfileName) { if (!nameTouched) localNameDraft = savedProfileName }
    LaunchedEffect(localNameDraft) {
        if (nameTouched) {
            kotlinx.coroutines.delay(600)
            if (localNameDraft.trim() != savedProfileName) distributionViewModel?.setUserProfileName(localNameDraft.trim())
        }
    }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showDeleteProfileConfirm by remember { mutableStateOf(false) }
    var deleteProfileStatus by remember { mutableStateOf<String?>(null) }
    var sliderFontSize by remember(fontSizeSp) { mutableFloatStateOf(fontSizeSp.toFloat()) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    ModalBottomSheet(
        onDismissRequest = {
            if (localNameDraft.trim() != savedProfileName) {
                distributionViewModel?.setUserProfileName(localNameDraft.trim())
            }
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = colors.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            // Gold drag handle pill
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.gold)
            )
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.background)
        ) {

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp)
                    .padding(bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                Text(
                    text = "Settings",
                    fontFamily = FrauncesFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 34.sp,
                    lineHeight = 40.sp,
                    color = colors.text,
                    modifier = Modifier.padding(top = 8.dp)
                )

                // ----------------------------------------------------
                // 1. Room Profile & Reminders
                // ----------------------------------------------------
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    com.example.ui.components.CalmSectionTitle("Your name")

                    Text(
                        text = "Shown next to your paras in online rooms and circles",
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        color = colors.mutedText
                    )

                    androidx.compose.foundation.text.BasicTextField(
                        value = localNameDraft,
                        onValueChange = {
                            nameTouched = true
                            localNameDraft = it.take(40)
                        },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done
                        ),
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            fontFamily = InterFontFamily,
                            fontSize = 16.sp,
                            color = colors.text
                        ),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.pineStrokes),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, colors.mutedText.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 16.dp, vertical = 15.dp)
                            .testTag("settings_profile_name_input"),
                        decorationBox = { inner ->
                            if (localNameDraft.isEmpty()) {
                                Text("Your name", fontFamily = InterFontFamily, fontSize = 16.sp, color = colors.mutedText)
                            }
                            inner()
                        }
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    com.example.ui.components.CalmSectionTitle("Notifications")

                    // Notification rows: each one can be turned off on its own.
                    fun askIfNeeded() {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !KhatmNotificationHelper.hasNotificationPermission(context)
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }

                    var streakReminderOn by remember { mutableStateOf(com.example.util.NotificationSettings.streakReminderOn(context)) }
                    var streakHour by remember { mutableStateOf(com.example.util.NotificationSettings.streakHour(context)) }
                    var nudgesOn by remember { mutableStateOf(com.example.util.NotificationSettings.nudgesOn(context)) }

                    NotificationSettingRow(
                        title = "Daily streak reminder",
                        subtitle = "Once a day at ${com.example.util.NotificationSettings.hourLabel(streakHour)}, only if you haven't read yet",
                        checked = streakReminderOn,
                        testTag = "toggle_streak_reminder",
                        onCheckedChange = { on ->
                            streakReminderOn = on
                            com.example.util.NotificationSettings.setStreakReminderOn(context, on)
                            com.example.util.StreakReminder.schedule(context)
                            if (on) askIfNeeded()
                        }
                    )
                    if (streakReminderOn) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 34.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            com.example.util.NotificationSettings.STREAK_HOURS.forEach { h ->
                                val selected = h == streakHour
                                Surface(
                                    onClick = {
                                        streakHour = h
                                        com.example.util.NotificationSettings.setStreakHour(context, h)
                                        com.example.util.StreakReminder.schedule(context)
                                    },
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) colors.text else Color.Transparent,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) colors.text else colors.rules),
                                    modifier = Modifier.testTag("streak_hour_$h")
                                ) {
                                    Text(
                                        text = com.example.util.NotificationSettings.hourLabel(h).removeSuffix(":00 pm") + "pm",
                                        fontFamily = InterFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) colors.background else colors.text,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }

                    NotificationSettingRow(
                        title = "Room activity",
                        subtitle = "When someone in your online rooms finishes a para or adds to an amal, when a new month begins, and on the 28th if your own paras aren't done",
                        checked = notificationsEnabled,
                        testTag = "toggle_room_activity",
                        onCheckedChange = { enabled ->
                            distributionViewModel?.setNotificationsEnabled(enabled)
                            if (enabled) askIfNeeded()
                        }
                    )

                    NotificationSettingRow(
                        title = "Nudges",
                        subtitle = "When a friend in your circle nudges you to read",
                        checked = nudgesOn,
                        testTag = "toggle_nudges",
                        onCheckedChange = { on ->
                            nudgesOn = on
                            com.example.util.NotificationSettings.setNudgesOn(context, on)
                            if (on) askIfNeeded()
                        }
                    )
                }

                // ----------------------------------------------------
                // 2. Appearance (Exact Screenshot Design)
                // ----------------------------------------------------
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    com.example.ui.components.CalmSectionTitle("Appearance")

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Light Mode Arch: Warm Parchment
                        ThemeArchPreview(
                            title = "Warm Parchment",
                            subtitle = "Light mode",
                            isLight = true,
                            isSelected = !isDarkTheme,
                            onClick = { onToggleDarkTheme(false) },
                            modifier = Modifier.weight(1f)
                        )

                        // Dark Mode Arch: Evening Sky
                        ThemeArchPreview(
                            title = "Evening Sky",
                            subtitle = "Dark mode",
                            isLight = false,
                            isSelected = isDarkTheme,
                            onClick = { onToggleDarkTheme(true) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // ----------------------------------------------------
                // 3. Mushaf Script & Size
                // ----------------------------------------------------
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Qur'an text",
                                fontFamily = FrauncesFontFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = 22.sp,
                                color = colors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Text(
                            text = "Reset",
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            color = colors.mutedText,
                            modifier = Modifier.clickable {
                                quranViewModel?.setFontSize(24)
                                quranViewModel?.setArabicFontStyle(ArabicFontStyle.UTHMANI)
                                sliderFontSize = 24f
                            }
                        )
                    }

                    // Two 46dp pills for script choice
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        ScriptChoicePill(
                            title = "Uthmani",
                            selected = fontStyle == ArabicFontStyle.UTHMANI,
                            onClick = { quranViewModel?.setArabicFontStyle(ArabicFontStyle.UTHMANI) },
                            modifier = Modifier.weight(1f)
                        )

                        ScriptChoicePill(
                            title = "Indo-Pak",
                            selected = fontStyle == ArabicFontStyle.INDO_PAK,
                            onClick = { quranViewModel?.setArabicFontStyle(ArabicFontStyle.INDO_PAK) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Arabic Text Size label and wavy slider
                    val currentDisplaySp = sliderFontSize.toInt().coerceIn(18, 42)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Text size",
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = colors.text,
                            maxLines = 1
                        )
                        Text(
                            text = "${currentDisplaySp}sp",
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = if (colors.isDark) colors.pineText else colors.pine,
                            maxLines = 1
                        )
                    }

                    WaveSlider(
                        value = sliderFontSize,
                        onValueChange = { newSize ->
                            sliderFontSize = newSize
                            quranViewModel?.setFontSize(newSize.toInt())
                        },
                        valueRange = 18f..42f
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    // Live preview verse: Surah Al-Fatihah Ayah 1 with wine ayah marker
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Al-Fatihah, ayah 1, ${if (fontStyle == ArabicFontStyle.UTHMANI) "Uthmani" else "Indo-Pak"}",
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            letterSpacing = 1.2.sp,
                            color = colors.mutedText,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            AyahWineMarker(ayahNumber = "١")
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = if (fontStyle == ArabicFontStyle.INDO_PAK) com.example.data.quran.QuranRepository.INDO_PAK_BISMILLAH else "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ",
                                fontFamily = if (fontStyle == ArabicFontStyle.INDO_PAK) com.example.ui.theme.IndoPakFontFamily else AmiriFontFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = currentDisplaySp.sp,
                                color = colors.text,
                                textAlign = TextAlign.Center
                            )
                        }

                        Text(
                            text = "In the name of Allah, the Entirely Merciful, the Especially Merciful.",
                            fontFamily = InterFontFamily,
                            fontStyle = FontStyle.Italic,
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                            color = colors.mutedText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )
                    }
                }

                // ----------------------------------------------------
                // 3b. Quran translation (4.2)
                // ----------------------------------------------------
                LaunchedEffect(Unit) { com.example.data.quran.Translations.checkForUpdates(context) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_translation_section"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    com.example.ui.components.CalmSectionTitle("Quran translation")
                    Text(
                        text = "The meaning shown under each ayah when the reader is on With meaning. One language at a time; each works offline once downloaded.",
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = colors.mutedText
                    )
                    com.example.ui.quran.TranslationLanguageList(allowRemove = true)
                    Text(
                        text = "Translations of the meanings from QuranEnc.com, shown unchanged with their translator and version.",
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = colors.mutedText
                    )
                }

                // ----------------------------------------------------
                // 4. Privacy & Data Safety
                // ----------------------------------------------------
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Privacy",
                            fontFamily = FrauncesFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 22.sp,
                            color = colors.text,
                            maxLines = 1
                        )
                    }

                    Text(
                        text = "Your reading stays on your phone. Online rooms and circles share only what members can see. Ads play only when you choose to watch one.",
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = colors.mutedText
                    )

                    Text(
                        text = "Read the privacy policy",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = colors.pineText,
                        modifier = Modifier
                            .clickable(role = androidx.compose.ui.semantics.Role.Button) { showPrivacyDialog = true }
                            .padding(vertical = 10.dp)
                    )
                    Text(
                        text = "Delete my online profile",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = colors.wineText,
                        modifier = Modifier
                            .clickable(role = androidx.compose.ui.semantics.Role.Button) { showDeleteProfileConfirm = true }
                            .padding(vertical = 10.dp)
                            .testTag("delete_cloud_profile_button")
                    )

                    // Required by Google where ad consent applies (EEA/UK/CH): lets users change their choice.
                    val adPrivacyRequired by com.example.util.AdConsentManager.privacyOptionsRequired.collectAsState()
                    if (adPrivacyRequired) {
                        TextButton(
                            onClick = {
                                (context as? android.app.Activity)?.let {
                                    com.example.util.AdConsentManager.showPrivacyOptions(it)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Ad privacy choices", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = colors.text)
                        }
                    }
                }

                // ----------------------------------------------------
                // 5. Footer
                // ----------------------------------------------------
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    var showCredits by remember { mutableStateOf(false) }
                    Text(
                        text = "Quran Baanto ${com.example.BuildConfig.VERSION_NAME}, by Hambasy Studios",
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        color = colors.mutedText
                    )
                    Text(
                        text = if (showCredits) "Hide credits" else "Font and text credits",
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        color = colors.mutedText,
                        textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                        modifier = Modifier
                            .clickable { showCredits = !showCredits }
                            .padding(vertical = 8.dp)
                    )
                    if (showCredits) {
                        Text(
                            text = "Indo-Pak text: QUL by Tarteel Inc. Indo-Pak font: DigitalKhatt IndoPak by Amine Anane and Tarteel Inc (SIL Open Font License).",
                            fontFamily = InterFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = colors.mutedText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }
                }
            }
        }
    }

    if (showDeleteProfileConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteProfileConfirm = false },
            title = {
                Text(
                    text = "Delete your online profile?",
                    fontFamily = FrauncesFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 20.sp,
                    color = colors.text
                )
            },
            text = {
                Text(
                    text = "This erases your display name and anonymous ID from our servers, deletes the online rooms you host (for everyone in them), and removes your entries from rooms you joined.\n\nYour rooms stay on this phone as private local copies. This can't be undone.",
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    color = colors.text
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteProfileConfirm = false
                    deleteProfileStatus = "Deleting…"
                    distributionViewModel?.deleteCloudProfileAndResetId { ok ->
                        if (ok) localNameDraft = ""
                        deleteProfileStatus = if (ok) {
                            "Cloud profile deleted."
                        } else {
                            "Couldn't reach the server. Nothing was deleted from your phone. Check your connection and try again."
                        }
                    }
                }) {
                    Text("Delete", fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, color = colors.wineText)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteProfileConfirm = false }) {
                    Text("Cancel", fontFamily = InterFontFamily, color = colors.text)
                }
            },
            containerColor = colors.background
        )
    }

    deleteProfileStatus?.let { status ->
        AlertDialog(
            onDismissRequest = { if (status != "Deleting…") deleteProfileStatus = null },
            text = { Text(status, fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.text) },
            confirmButton = {
                if (status != "Deleting…") {
                    TextButton(onClick = { deleteProfileStatus = null }) {
                        Text("OK", fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, color = colors.pine)
                    }
                }
            },
            containerColor = colors.background
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = {
                Text(
                    text = "Privacy",
                    fontFamily = FrauncesFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 20.sp,
                    color = colors.text
                )
            },
            text = {
                Text(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    text = "Your reading, bookmarks, streaks and local rooms are stored only on this phone.\n\nOnline rooms and reading circles sync the names, assignments and progress that members can see, protected by Firestore security rules. Ads are provided by Google AdMob and only play when you choose to watch one.",
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    color = colors.text
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text("OK", fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, color = colors.pine)
                }
            },
            dismissButton = {
                val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                TextButton(onClick = {
                    try {
                        uriHandler.openUri("https://the1hamzaa.github.io/quran-baanto/privacy-policy.html")
                    } catch (_: Exception) {
                    }
                }) {
                    Text("Full privacy policy", fontFamily = InterFontFamily, color = colors.text)
                }
            },
            containerColor = colors.background
        )
    }
}

/**
 * Open text field with a flowing wave underline in gold and NO box around it
 */
@Composable
private fun OpenWaveUnderlineField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    waveColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = QuranBaantoDesignSystem.colors

    Column(modifier = modifier.fillMaxWidth()) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = TextStyle(
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 17.sp,
                color = colors.text
            ),
            singleLine = true,
            cursorBrush = SolidColor(colors.pine),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 17.sp,
                            color = colors.mutedText.copy(alpha = 0.6f)
                        )
                    }
                    innerTextField()
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_profile_name_input"),
keyboardActions = com.example.ui.components.closeKeyboardActions(),
keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done)
)

        WaveDivider(
            color = waveColor,
            strokeWidth = 1.6.dp,
            amplitude = 3.dp,
            wavelength = 50.dp,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

/**
 * Script choice 46dp pill:
 * Selected is filled pine, unselected has a gold outline.
 */
@Composable
private fun ScriptChoicePill(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QuranBaantoDesignSystem.colors

    Box(
        modifier = modifier
            .height(46.dp)
            .clip(CircleShape)
            .background(if (selected) colors.pine else Color.Transparent)
            .then(
                if (!selected) {
                    Modifier.border(1.4.dp, colors.gold, CircleShape)
                } else Modifier
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = if (selected) Color.White else colors.text
        )
    }
}

/**
 * THEME PREVIEW: a small reader page (ayah line, translation lines, green action) drawn in the
 * theme's own colours. Selected: pine border and check badge.
 *
 */
@Composable
private fun ThemeArchPreview(
    title: String,
    subtitle: String,
    isLight: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QuranBaantoDesignSystem.colors
    // Each preview is a small reader page drawn in that theme's real colours.
    val pageBg = if (isLight) Color(0xFFF6F0E4) else Color(0xFF0F1E19)
    val ink = if (isLight) Color(0xFF1B1B19) else Color(0xFFEFE6D2)
    val soft = if (isLight) Color(0xFFCFC6B4) else Color(0xFF3B4D44)
    val accent = if (isLight) Color(0xFF1F3D36) else Color(0xFFE2C891)
    val gold = if (isLight) Color(0xFFC5A77D) else Color(0xFFC9A86F)
    val selectedBorder = if (colors.isDark) Color(0xFFE2C891) else Color(0xFF1F3D36)
    val idleBorder = if (colors.isDark) Color(0xFF2B3B33) else Color(0xFFE2D9C8)
    val cardShape = RoundedCornerShape(18.dp)

    Column(
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(cardShape)
                .background(pageBg)
                .border(if (isSelected) 2.dp else 1.dp, if (isSelected) selectedBorder else idleBorder, cardShape)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Mini header: sun or moon, and a short title bar
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                        if (isLight) GoldSunIcon() else GoldMoonWithStarsIcon()
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.45f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(soft)
                    )
                }
                // An ayah line, as it looks in the reader
                Text(
                    text = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ",
                    fontFamily = AmiriFontFamily,
                    fontSize = 17.sp,
                    color = ink,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.align(Alignment.End)
                )
                // Translation lines and the green action
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.fillMaxWidth(0.9f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(soft))
                    Box(Modifier.fillMaxWidth(0.62f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(soft))
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(46.dp).height(12.dp).clip(RoundedCornerShape(6.dp)).background(accent))
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(Modifier.size(6.dp).clip(CircleShape).background(gold))
                    }
                }
            }

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 12.dp, end = 12.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(selectedBorder),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = title,
            fontFamily = FrauncesFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            color = colors.text,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            fontFamily = InterFontFamily,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = colors.mutedText,
            maxLines = 1
        )
    }
}

/**
 * Top right decorative soft neutral bubble cropped by corner with the version pill
 */
@Composable
private fun TopRightSettingsBubble(isDark: Boolean) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
    ) {
        val w = size.width
        val circleCenter = Offset(w + 10.dp.toPx(), -10.dp.toPx())
        val circleRadius = 75.dp.toPx()
        val circleColor = if (isDark) Color(0xFF2B2823) else Color(0xFFE9E1D1)

        drawCircle(
            color = circleColor,
            radius = circleRadius,
            center = circleCenter
        )
    }
}

/**
 * Vector icons with 1.8 stroke width
 */
@Composable
private fun ArchDotIcon(dotColor: Color, strokeColor: Color) {
    Canvas(modifier = Modifier.size(width = 28.dp, height = 34.dp)) {
        val w = size.width
        val h = size.height
        val r = w / 2f
        val strokePx = 1.8.dp.toPx()

        val archPath = Path().apply {
            moveTo(strokePx / 2, h)
            lineTo(strokePx / 2, r)
            arcTo(
                rect = Rect(strokePx / 2, strokePx / 2, w - strokePx / 2, 2f * r),
                startAngleDegrees = 180f,
                sweepAngleDegrees = 180f,
                forceMoveTo = false
            )
            lineTo(w - strokePx / 2, h)
        }

        drawPath(path = archPath, color = strokeColor, style = Stroke(width = strokePx, cap = StrokeCap.Round))
        drawCircle(color = dotColor, radius = 3.5.dp.toPx(), center = Offset(w / 2f, h * 0.65f))
    }
}

@Composable
private fun PersonStrokeIcon(strokeColor: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val strokePx = 1.8.dp.toPx()
        drawCircle(
            color = strokeColor,
            radius = 4.5.dp.toPx(),
            center = Offset(size.width / 2f, 7.dp.toPx()),
            style = Stroke(width = strokePx)
        )
        val bodyPath = Path().apply {
            moveTo(3.dp.toPx(), size.height - 3.dp.toPx())
            cubicTo(
                4.dp.toPx(), 14.dp.toPx(),
                size.width - 4.dp.toPx(), 14.dp.toPx(),
                size.width - 3.dp.toPx(), size.height - 3.dp.toPx()
            )
        }
        drawPath(path = bodyPath, color = strokeColor, style = Stroke(width = strokePx, cap = StrokeCap.Round))
    }
}

@Composable
private fun BellStrokeIcon(strokeColor: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val strokePx = 1.8.dp.toPx()
        val bellPath = Path().apply {
            moveTo(size.width / 2f, 3.dp.toPx())
            lineTo(size.width / 2f + 6.dp.toPx(), 12.dp.toPx())
            lineTo(size.width - 3.dp.toPx(), 15.dp.toPx())
            lineTo(3.dp.toPx(), 15.dp.toPx())
            lineTo(size.width / 2f - 6.dp.toPx(), 12.dp.toPx())
            close()
        }
        drawPath(path = bellPath, color = strokeColor, style = Stroke(width = strokePx, cap = StrokeCap.Round))
        drawCircle(
            color = strokeColor,
            radius = 1.8.dp.toPx(),
            center = Offset(size.width / 2f, 18.dp.toPx())
        )
    }
}

@Composable
private fun AaStrokeIcon() {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(Color(0xFFE9E1D1).copy(alpha = 0.5f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "Aa",
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = Color(0xFF1B1B19)
        )
    }
}

@Composable
private fun ShieldStrokeIcon(strokeColor: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val strokePx = 1.8.dp.toPx()
        val path = Path().apply {
            moveTo(size.width / 2f, 2.dp.toPx())
            lineTo(size.width - 3.dp.toPx(), 5.dp.toPx())
            lineTo(size.width - 3.dp.toPx(), 12.dp.toPx())
            cubicTo(
                size.width - 3.dp.toPx(), 18.dp.toPx(),
                size.width / 2f, 20.dp.toPx(),
                size.width / 2f, 20.dp.toPx()
            )
            cubicTo(
                size.width / 2f, 20.dp.toPx(),
                3.dp.toPx(), 18.dp.toPx(),
                3.dp.toPx(), 12.dp.toPx()
            )
            lineTo(3.dp.toPx(), 5.dp.toPx())
            close()
        }
        drawPath(path = path, color = strokeColor, style = Stroke(width = strokePx, cap = StrokeCap.Round))
    }
}

@Composable
private fun AyahWineMarker(ayahNumber: String) {
    val colors = QuranBaantoDesignSystem.colors

    Box(
        modifier = Modifier
            .size(28.dp)
            .border(1.5.dp, colors.wine, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = ayahNumber,
            fontFamily = AmiriFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            color = colors.wineText
        )
    }
}

@Composable
private fun GoldSunIcon() {
    Canvas(modifier = Modifier.size(28.dp)) {
        val center = center
        val r = 5.dp.toPx()
        val gold = Color(0xFFC5A77D)
        drawCircle(color = gold, radius = r, center = center)

        val rayLen = 3.dp.toPx()
        for (i in 0 until 8) {
            val angle = (i * 2f * PI / 8).toFloat()
            val startX = center.x + (r + 2.dp.toPx()) * cos(angle)
            val startY = center.y + (r + 2.dp.toPx()) * sin(angle)
            val endX = center.x + (r + 2.dp.toPx() + rayLen) * cos(angle)
            val endY = center.y + (r + 2.dp.toPx() + rayLen) * sin(angle)
            drawLine(color = gold, start = Offset(startX, startY), end = Offset(endX, endY), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun GoldMoonWithStarsIcon() {
    Canvas(modifier = Modifier.size(28.dp)) {
        val gold = Color(0xFFC5A77D)
        val moonPath = Path().apply {
            moveTo(14.dp.toPx(), 4.dp.toPx())
            cubicTo(
                20.dp.toPx(), 8.dp.toPx(),
                20.dp.toPx(), 20.dp.toPx(),
                12.dp.toPx(), 24.dp.toPx()
            )
            cubicTo(
                17.dp.toPx(), 19.dp.toPx(),
                16.dp.toPx(), 9.dp.toPx(),
                14.dp.toPx(), 4.dp.toPx()
            )
            close()
        }
        drawPath(path = moonPath, color = gold)

        drawCircle(color = gold, radius = 1.2.dp.toPx(), center = Offset(22.dp.toPx(), 6.dp.toPx()))
        drawCircle(color = gold, radius = 0.9.dp.toPx(), center = Offset(24.dp.toPx(), 14.dp.toPx()))
    }
}

@Composable
private fun NotificationSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = QuranBaantoDesignSystem.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            BellStrokeIcon(strokeColor = colors.text)
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = colors.text,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontFamily = InterFontFamily,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = colors.mutedText
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(modifier = Modifier.testTag(testTag)) {
            Toggle(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
