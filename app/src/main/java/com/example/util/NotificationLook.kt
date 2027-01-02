package com.example.util

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How Quran Baanto's notifications look: like a message from a person in a room (their initial in a
 * pine circle with a gold ring), grouped per room, with buttons that open the right place.
 */
object NotificationLook {
    const val PINE = 0xFF1F3D36.toInt()
    private const val GOLD = 0xFFC9A86F.toInt()
    private const val CREAM = 0xFFF1EBDD.toInt()

    /** A person's avatar: their first letter, cream on pine, with a gold ring. */
    fun avatar(name: String, size: Int = 160): Bitmap {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = size / 2f
        p.color = PINE; c.drawCircle(r, r, r, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = size * 0.035f; p.color = GOLD
        c.drawCircle(r, r, r - size * 0.06f, p)
        p.style = Paint.Style.FILL; p.color = CREAM
        p.typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        p.textSize = size * 0.46f; p.textAlign = Paint.Align.CENTER
        val letter = name.trim().take(1).uppercase().ifBlank { "Q" }
        val fm = p.fontMetrics
        c.drawText(letter, r, r - (fm.ascent + fm.descent) / 2f, p)
        return b
    }

    /** The app's own badge for reminders: a gold crescent and a star on pine. */
    fun crescent(size: Int = 160): Bitmap {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = size / 2f
        p.color = PINE; c.drawCircle(r, r, r, p)
        val moon = Path().apply { addCircle(r * 0.92f, r, r * 0.5f, Path.Direction.CW) }
        val bite = Path().apply { addCircle(r * 1.14f, r * 0.86f, r * 0.44f, Path.Direction.CW) }
        moon.op(bite, Path.Op.DIFFERENCE)
        p.color = GOLD; c.drawPath(moon, p)
        // a small four-point star
        val sx = r * 1.36f; val sy = r * 0.62f; val s = r * 0.13f
        val star = Path().apply {
            moveTo(sx, sy - s); quadTo(sx, sy, sx + s, sy); quadTo(sx, sy, sx, sy + s); quadTo(sx, sy, sx - s, sy); quadTo(sx, sy, sx, sy - s); close()
        }
        c.drawPath(star, p)
        return b
    }

    /** The room itself as a "person": an arch window with beads, for summaries. */
    fun roomIcon(size: Int = 160): Bitmap {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = size / 2f
        p.color = PINE; c.drawCircle(r, r, r, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = size * 0.04f; p.color = GOLD
        val w = size * 0.34f; val top = size * 0.26f; val bottom = size * 0.74f
        val arch = Path().apply {
            moveTo(r - w / 2, bottom); lineTo(r - w / 2, top + w / 2)
            arcTo(RectF(r - w / 2, top, r + w / 2, top + w), 180f, 180f)
            lineTo(r + w / 2, bottom)
        }
        c.drawPath(arch, p)
        return b
    }

    fun person(name: String): Person = Person.Builder()
        .setName(name.ifBlank { "Someone" })
        .setIcon(IconCompat.createWithBitmap(avatar(name)))
        .setKey("p:" + name.trim().lowercase())
        .build()

    val me: Person by lazy { Person.Builder().setName("You").setKey("me").build() }

    /** Opens the app at a place: "room:<id>", "read" or "progress". */
    fun open(context: Context, requestCode: Int, where: String): PendingIntent = PendingIntent.getActivity(
        context, requestCode,
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(NotificationLinks.EXTRA, where)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    fun action(context: Context, requestCode: Int, label: String, where: String) =
        NotificationCompat.Action.Builder(null, label, open(context, requestCode, where)).build()

    /** Messages in a room, as a conversation titled with the room's name. */
    fun roomConversation(roomName: String, messages: List<Pair<String, String>>): NotificationCompat.MessagingStyle {
        val st = NotificationCompat.MessagingStyle(me)
            .setConversationTitle(roomName)
            .setGroupConversation(true)
        val now = System.currentTimeMillis()
        messages.forEachIndexed { i, (who, text) ->
            st.addMessage(NotificationCompat.MessagingStyle.Message(text, now - (messages.size - i) * 1000L, person(who)))
        }
        return st
    }

    /** "Abbas finished their share" → "Finished their share", since the name is shown beside it. */
    fun withoutName(who: String, text: String): String {
        val t = text.trim()
        return if (who.isNotBlank() && t.startsWith(who, ignoreCase = true)) t.substring(who.length).trim().replaceFirstChar { it.uppercase() } else t
    }
}

/** Where a tapped notification wants to go, waiting for the UI. */
object NotificationLinks {
    const val EXTRA = "qb_open"
    private val _pending = MutableStateFlow<String?>(null)
    val pending: StateFlow<String?> = _pending.asStateFlow()
    fun handleIntent(intent: Intent?) {
        intent?.getStringExtra(EXTRA)?.let { _pending.value = it; intent.removeExtra(EXTRA) }
    }
    fun consume() { _pending.value = null }
}
