package com.example.pwa

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import java.util.Locale
import kotlin.math.abs

object PwaShortcutHelper {

    const val EXTRA_PWA_MODE = "com.example.ibrowse.EXTRA_PWA_MODE"
    const val EXTRA_PWA_TITLE = "com.example.ibrowse.EXTRA_PWA_TITLE"

    fun isPinSupported(context: Context): Boolean {
        return runCatching { ShortcutManagerCompat.isRequestPinShortcutSupported(context) }
            .getOrDefault(false)
    }

    fun requestPinPwaShortcut(
        context: Context,
        title: String,
        url: String,
        favicon: Bitmap?
    ): Boolean {
        if (url.isBlank()) return false
        if (!isPinSupported(context)) return false

        val cleanTitle = title.trim().ifBlank {
            runCatching { Uri.parse(url).host?.removePrefix("www.") }.getOrNull().orEmpty()
        }.ifBlank { "Web App" }.take(30)

        val shortcutId = "pwa_${abs(url.hashCode())}"
        val launchIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            setClassName(context.packageName, "com.example.MainActivity")
            putExtra(EXTRA_PWA_MODE, true)
            putExtra(EXTRA_PWA_TITLE, cleanTitle)
            addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        }

        val badgeBitmap = favicon ?: createMonogramIcon(cleanTitle)
        val iconCompat = IconCompat.createWithBitmap(badgeBitmap)

        val shortcut = ShortcutInfoCompat.Builder(context, shortcutId)
            .setShortLabel(cleanTitle)
            .setLongLabel(cleanTitle)
            .setIcon(iconCompat)
            .setIntent(launchIntent)
            .build()

        return runCatching {
            ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
        }.getOrDefault(false)
    }

    private fun createMonogramIcon(title: String): Bitmap {
        val size = 192
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#23262A")
        }
        canvas.drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), 44f, 44f, bgPaint)

        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#52B2A2")
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        canvas.drawRoundRect(10f, 10f, size - 10f, size - 10f, 38f, 38f, accentPaint)

        val letter = title.firstOrNull { it.isLetterOrDigit() }
            ?.uppercaseChar()?.toString() ?: "W"

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E3E6EA")
            textSize = 86f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val fm = textPaint.fontMetrics
        val baseline = size / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(letter.uppercase(Locale.US), size / 2f, baseline, textPaint)
        return bmp
    }
}
