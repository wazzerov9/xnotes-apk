package com.xnotes.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xnotes.core.model.Rgba

/**
 * ryz: the colour of our floating bar. Null keeps the theme's own panel colour, which is white on
 * the dark theme and the page's tint on the light one, so the bar is unchanged until it is set.
 */
internal object BarTint {
    private const val PREFS = "ryz_bar"
    private const val KEY = "tint"
    private var loaded = false

    var value: Rgba? by mutableStateOf(null)
        private set

    fun ensure(ctx: Context) {
        if (loaded) return
        loaded = true
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return
        value = parseHex(raw)
    }

    fun set(ctx: Context, c: Rgba?) {
        value = c
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            if (c == null) remove(KEY) else putString(KEY, Rgba.toHex(c))
        }.apply()
    }

    private fun parseHex(raw: String): Rgba? {
        val h = raw.removePrefix("#")
        if (h.length < 6) return null
        return runCatching {
            Rgba(h.substring(0, 2).toInt(16), h.substring(2, 4).toInt(16), h.substring(4, 6).toInt(16))
        }.getOrNull()
    }
}
