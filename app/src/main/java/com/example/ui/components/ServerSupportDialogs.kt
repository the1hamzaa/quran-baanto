package com.example.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem
import com.example.util.ServerSupportAdManager

/**
 * The optional "support the servers" ad, offered after creating or joining an online room.
 * The v4 redesign dropped these dialogs, so the offer was raised but never shown.
 * Never shown while reading, and saying no changes nothing.
 */
@Composable
fun ServerSupportDialogs() {
    val colors = QuranBaantoDesignSystem.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val showPrompt by ServerSupportAdManager.showServerSupportPrompt.collectAsState()
    val loading by ServerSupportAdManager.isAdPlaying.collectAsState()
    val showThanks by ServerSupportAdManager.showGratitudeDialog.collectAsState()
    val adWasShown by ServerSupportAdManager.lastAdWasShown.collectAsState()
    val roomName by ServerSupportAdManager.pendingRoomName.collectAsState()

    if (showPrompt) {
        AlertDialog(
            onDismissRequest = { ServerSupportAdManager.dismissPrompt() },
            title = {
                Text("Help keep rooms free?", fontFamily = FrauncesFontFamily, fontWeight = FontWeight.SemiBold)
            },
            text = {
                Text(
                    "\"$roomName\" is ready. Keeping rooms in sync across phones has small server costs. " +
                        "Would you watch one short ad to help? There are no ads while you read, and skipping changes nothing.",
                    fontFamily = InterFontFamily,
                    fontSize = 15.sp,
                    lineHeight = 22.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { ServerSupportAdManager.acceptVoluntaryAd(context, scope) },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.pine, contentColor = Color(0xFFF1EBDD))
                ) { Text("Watch an ad", fontFamily = InterFontFamily) }
            },
            dismissButton = {
                TextButton(onClick = { ServerSupportAdManager.dismissPrompt() }) {
                    Text("Not now", fontFamily = InterFontFamily, color = colors.text)
                }
            }
        )
    }

    if (loading) {
        Dialog(onDismissRequest = {}) {
            Box(modifier = Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.gold)
            }
        }
    }

    if (showThanks) {
        AlertDialog(
            onDismissRequest = { ServerSupportAdManager.dismissGratitude() },
            title = {
                Text("Jazakallah khair", fontFamily = FrauncesFontFamily, fontWeight = FontWeight.SemiBold)
            },
            text = {
                Column {
                    Text(
                        if (adWasShown) "Thank you for supporting Quran Baanto. It keeps rooms in sync for families everywhere."
                        else "No ad was available right now, but thank you for offering. You can carry on as normal.",
                        fontFamily = InterFontFamily,
                        fontSize = 15.sp,
                        lineHeight = 22.sp
                    )
                    Spacer(Modifier.height(4.dp))
                }
            },
            confirmButton = {
                TextButton(onClick = { ServerSupportAdManager.dismissGratitude() }) {
                    Text("Back to my room", fontFamily = InterFontFamily, color = colors.text)
                }
            }
        )
    }
}
