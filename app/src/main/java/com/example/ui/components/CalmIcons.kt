package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser

/** Stroke icons on a 24-unit grid, drawn at any size. Used by CalmIconButton and rows. */
object CalmIcons {
    private val cache = HashMap<String, Path>()
    private fun path(d: String): Path = cache.getOrPut(d) { PathParser().parsePathString(d).toPath() }

    private fun DrawScope.strokeIcon(tint: Color, vararg d: String) {
        val s = size.minDimension / 24f
        scale(s, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            d.forEach {
                drawPath(path(it), tint, style = Stroke(1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }

    val gear: DrawScope.(Color) -> Unit = { t ->
        strokeIcon(
            t,
            "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z",
            "M15 12a3 3 0 1 1-6 0a3 3 0 1 1 6 0z"
        )
    }
    val help: DrawScope.(Color) -> Unit = { t ->
        strokeIcon(t, "M21 12a9 9 0 1 1-18 0a9 9 0 1 1 18 0z", "M9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.6.3-1 .8-1 1.5v.4", "M12 17h.01")
    }
    val bell: DrawScope.(Color) -> Unit = { t ->
        strokeIcon(t, "M6 16V11a6 6 0 0 1 12 0v5l2 2H4z", "M10 20a2 2 0 0 0 4 0")
    }
    val qr: DrawScope.(Color) -> Unit = { t ->
        strokeIcon(t, "M4 4h6v6H4z", "M14 4h6v6h-6z", "M4 14h6v6H4z", "M14 14h2v2h-2z", "M18 18h2v2h-2z", "M14 18h2")
    }
    val share: DrawScope.(Color) -> Unit = { t ->
        strokeIcon(t, "M12 3v12", "M7 8l5-5 5 5", "M5 14v5a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-5")
    }
    val edit: DrawScope.(Color) -> Unit = { t -> strokeIcon(t, "M4 20h4L19 9l-4-4L4 16z") }
    val back: DrawScope.(Color) -> Unit = { t -> strokeIcon(t, "M19 12H5", "M11 6l-6 6 6 6") }
    val chevronRight: DrawScope.(Color) -> Unit = { t -> strokeIcon(t, "M9 6l6 6-6 6") }
    val chevronLeft: DrawScope.(Color) -> Unit = { t -> strokeIcon(t, "M15 6l-6 6 6 6") }
    val close: DrawScope.(Color) -> Unit = { t -> strokeIcon(t, "M6 6l12 12", "M18 6L6 18") }
    val copy: DrawScope.(Color) -> Unit = { t -> strokeIcon(t, "M9 9h11v11H9z", "M5 15H4V4h11v1") }
    val trash: DrawScope.(Color) -> Unit = { t -> strokeIcon(t, "M4 7h16", "M10 11v6", "M14 11v6", "M6 7l1 13h10l1-13", "M9 7V4h6v3") }
    val shield: DrawScope.(Color) -> Unit = { t -> strokeIcon(t, "M12 2.5l7.5 3v6c0 4.6-3.2 8.1-7.5 10-4.3-1.9-7.5-5.4-7.5-10v-6z", "M12 8v8", "M8 12h8") }
}
