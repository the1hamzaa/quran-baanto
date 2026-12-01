package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Invite links for rooms and circles.
 *
 * QR codes hold a link like https://quran-baanto.netlify.app/join/?code=QBM-AB12CD34.
 * - Scanned with the phone's normal camera: opens the app straight on the join screen
 *   (Android App Links), or the website's join page if the app isn't installed yet.
 * - Scanned inside the app: the code is read from the link.
 * Links only ever pre-fill the join screen; the person still taps Join themselves.
 */
object InviteLinks {

    const val HOST = "quran-baanto.netlify.app"
    private const val JOIN_PATH = "/join/"

    private val roomCode = Regex("\\bQB[MOA]?-[A-Z0-9]{4,10}\\b")
    private val circleCode = Regex("\\bQBC-[A-Z0-9]{4,10}\\b")

    fun linkFor(code: String): String = "https://$HOST$JOIN_PATH?code=${Uri.encode(code.trim().uppercase())}"

    fun isCircleCode(code: String): Boolean = circleCode.matches(code.trim().uppercase())

    /** Pulls a room or circle code out of a link, an old-style QR text, or a pasted invite message. */
    fun extractCode(raw: String): String? {
        val upper = raw.trim().uppercase()
        val fromLink = runCatching { Uri.parse(raw.trim()).getQueryParameter("code") }.getOrNull()
            ?.trim()?.uppercase()
        val candidates = listOfNotNull(fromLink, upper)
        for (c in candidates) {
            circleCode.find(c)?.let { return it.value }
            roomCode.find(c)?.let { return it.value }
        }
        return null
    }

    /** A code that arrived from a tapped link, waiting for the UI to open the right join screen. */
    private val _pending = MutableStateFlow<String?>(null)
    val pending: StateFlow<String?> = _pending.asStateFlow()

    fun handleIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (intent.action != Intent.ACTION_VIEW) return
        if (data.host != HOST || data.path?.startsWith("/join") != true) return
        extractCode(data.toString())?.let { _pending.value = it }
    }

    fun consumePending() {
        _pending.value = null
    }

    /**
     * Opens Google's code scanner (part of Play services: no camera permission needed, and the app
     * never sees the camera feed). Calls [onCode] with the room or circle code it finds.
     */
    fun scan(context: Context, onCode: (String) -> Unit) {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
        GmsBarcodeScanning.getClient(context, options)
            .startScan()
            .addOnSuccessListener { barcode ->
                val code = barcode.rawValue?.let { extractCode(it) }
                if (code != null) onCode(code)
                else Toast.makeText(context, "That QR code isn't a Quran Baanto invite.", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener {
                Toast.makeText(context, "Couldn't open the scanner. Type the code instead.", Toast.LENGTH_SHORT).show()
            }
    }
}
