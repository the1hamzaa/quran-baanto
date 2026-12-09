package com.example.ui.distribution

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.DistributionEntity
import com.example.data.db.DistributionType
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem

/** "How this room works": what the colours mean, who ticks what, and how months rotate. */
@Composable
fun RoomHelpDialog(dist: DistributionEntity, onDismiss: () -> Unit) {
    val colors = QuranBaantoDesignSystem.colors

    @Composable
    fun Heading(text: String) = Text(
        text, fontFamily = FrauncesFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 17.sp,
        color = colors.text, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)
    )

    @Composable
    fun Line(text: String) = Text(
        text, fontFamily = InterFontFamily, fontSize = 14.sp, lineHeight = 20.sp,
        color = colors.onSurfaceVariant, modifier = Modifier.padding(vertical = 2.dp)
    )

    @Composable
    fun Swatch(color: Color, label: String, outlined: Boolean = false) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(color)
                    .then(
                        if (outlined) Modifier.background(colors.background).padding(2.dp).clip(CircleShape).background(color.copy(alpha = 0.25f))
                        else Modifier
                    )
            )
            Spacer(Modifier.width(10.dp))
            Text(label, fontFamily = InterFontFamily, fontSize = 14.sp, color = colors.text)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("How this room works", fontFamily = FrauncesFontFamily, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                when (dist.type) {
                    DistributionType.ONE_TIME_KHATM -> {
                        Line("The group reads all 30 paras once, for one purpose (for someone who has passed away, a wedding, Ramadan...).")
                        Heading("The para grid")
                        Swatch(colors.wineFill, "Yours, still to read")
                        Swatch(colors.pine, "Read")
                        Swatch(Color(0xFF1B1B19), "Taken by someone else")
                        Swatch(colors.gold, "Open: tap it to claim it")
                        Heading("Your paras")
                        Line("Each para you claimed has its own row: tap Open to start reading it, and Mark read when you finish it. Read one at a time; the others stay open.")
                        Line("You can claim a para for someone without the app (like a grandparent). Only you can tick it for them.")
                        Heading("Who can tick")
                        Line("Only the person who claimed a para can mark it read. Not even the host can tick someone else's.")
                        Line("When all 30 are read, the room closes.")
                    }
                    DistributionType.KHATM -> {
                        Line("The group finishes the Quran every month. You pick your paras once; after that they move on by themselves.")
                        Heading("Each month")
                        Line("Everyone carries on right after what they read: if you read Paras 1–2 this month, next month you read 3–4, and after Para 30 it goes back to Para 1.")
                        Heading("The ring")
                        Swatch(colors.wineFill, "Yours this month, still to read")
                        Swatch(colors.pine, "Read this month")
                        Swatch(colors.gold, "Someone else's, not read yet")
                        Heading("Your paras")
                        Line("Each para has its own row: Open takes you to it, Mark read ticks just that para.")
                        Line("Only you can tick your paras.")
                        Heading("Moving on together")
                        Line("Next month opens only once everyone has finished this one. Until then you can look at later months but not tick them, and finished months are kept as they were.")
                        Line("See everyone's paras shows who is reading what this month and how far they've got.")
                    }
                    DistributionType.AMAL -> {
                        Line("The group shares out one big count, like 100,000 Durood. Each person pledges a part and counts what they recite.")
                        Heading("Your pledge")
                        Line("Tap + on your own row to add what you've recited. The total at the top is everyone's together.")
                        Line("You can pledge for someone without the app; only you can count for them.")
                        Heading("When it's done")
                        Line("When the total is reached, the host can start a new round with a new code.")
                    }
                }
                if (dist.isOnline) {
                    Heading("Sharing and reminders")
                    Line("Share the room code or QR code so family can join from their own phones.")
                    Line("The clock button sets reminders for your own paras only.")
                    if (dist.isHost) {
                        Line("As host, Admin powers lets you see everyone's paras and send one reminder message to everyone who hasn't finished.")
                    }
                } else {
                    Heading("On this phone")
                    Line("This room lives only on this phone, so you can tick anyone's paras. Use Share to send everyone their paras.")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got it", fontFamily = InterFontFamily, color = colors.text) } }
    )
}
