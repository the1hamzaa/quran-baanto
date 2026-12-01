package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.BuildConfig
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.util.AppUpdateChecker
import kotlinx.coroutines.launch

/**
 * Checks for a newer version whenever the app comes to the front, and shows:
 * - a dismissible "new version" dialog, or
 * - a full screen that can't be skipped when this version is no longer supported.
 */
@Composable
fun UpdateGate() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var status by remember { mutableStateOf<AppUpdateChecker.Status>(AppUpdateChecker.Status.UpToDate) }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            status = AppUpdateChecker.check(context)
        }
    }

    fun open(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) { }
    }

    when (val s = status) {
        is AppUpdateChecker.Status.Available -> AlertDialog(
            onDismissRequest = {
                AppUpdateChecker.snooze(context, s.info.latestVersionCode)
                status = AppUpdateChecker.Status.UpToDate
            },
            title = {
                Text(
                    "Quran Baanto ${s.info.latestVersionName} is out",
                    fontFamily = FrauncesFontFamily,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    buildString {
                        if (s.info.whatsNew.isNotBlank()) append(s.info.whatsNew).append("\n\n")
                        append("Install it over this version. Your rooms, circles and bookmarks stay.")
                    },
                    fontFamily = InterFontFamily
                )
            },
            confirmButton = {
                Button(onClick = { open(s.info.apkUrl.ifBlank { s.info.downloadUrl }) }) { Text("Download update") }
            },
            dismissButton = {
                TextButton(onClick = {
                    AppUpdateChecker.snooze(context, s.info.latestVersionCode)
                    status = AppUpdateChecker.Status.UpToDate
                }) { Text("Later") }
            }
        )

        is AppUpdateChecker.Status.Required -> UpdateRequiredScreen(
            info = s.info,
            onDownload = { open(s.info.apkUrl.ifBlank { s.info.downloadUrl }) },
            onOpenPage = { open(s.info.downloadUrl) },
            onCheckAgain = { status = it }
        )

        AppUpdateChecker.Status.UpToDate -> Unit
    }
}

@Composable
private fun UpdateRequiredScreen(
    info: AppUpdateChecker.Info,
    onDownload: () -> Unit,
    onOpenPage: () -> Unit,
    onCheckAgain: (AppUpdateChecker.Status) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp, vertical = 40.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start
            ) {
                Spacer(Modifier.height(40.dp))
                Text(
                    "Please update Quran Baanto",
                    fontFamily = FrauncesFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 32.sp,
                    lineHeight = 38.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    "This version (${BuildConfig.VERSION_NAME}) no longer works with shared rooms and circles. " +
                        "Install version ${info.latestVersionName} over it: your rooms, circles and bookmarks stay.",
                    fontFamily = InterFontFamily,
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.widthIn(max = 520.dp)
                )
                if (info.whatsNew.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        info.whatsNew,
                        fontFamily = InterFontFamily,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(28.dp))
                Button(onClick = onDownload, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text("Download version ${info.latestVersionName}", fontFamily = InterFontFamily, fontSize = 16.sp)
                }
                TextButton(onClick = onOpenPage, modifier = Modifier.fillMaxWidth()) {
                    Text("Open the download page", fontFamily = InterFontFamily)
                }
                TextButton(
                    onClick = { scope.launch { onCheckAgain(AppUpdateChecker.check(context, force = true)) } },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("I've updated, check again", fontFamily = InterFontFamily)
                }
            }
        }
    }
}
