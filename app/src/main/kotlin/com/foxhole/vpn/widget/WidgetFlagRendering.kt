package com.foxhole.vpn.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.foxhole.vpn.R
import com.foxhole.vpn.flags.capitalLetterHeightPx
import com.foxhole.vpn.flags.countryFlagBitmap
import com.foxhole.vpn.flags.countryFlagSizePx
import kotlin.math.roundToInt

internal fun widgetFlagBitmap(context: Context, countryCode: String, monochrome: Boolean): Bitmap? {
    val source = countryFlagBitmap(context, countryCode) ?: return null
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = if (context.resources.configuration.locales[0].language == "ar") {
            Typeface.SANS_SERIF
        } else {
            ResourcesCompat.getFont(context, R.font.jetbrains_mono_bold)
        }
        textSize = context.resources.getDimensionPixelSize(R.dimen.widget_detail_text_size).toFloat()
    }
    val size = countryFlagSizePx(capitalLetterHeightPx(paint), source.width, source.height) ?: return null
    val width = size.width.roundToInt().coerceAtLeast(1)
    val height = size.height.roundToInt().coerceAtLeast(1)
    return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
        density = context.resources.displayMetrics.densityDpi
        val imagePaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            if (monochrome) colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        }
        Canvas(this).drawBitmap(source, null, Rect(0, 0, width, height), imagePaint)
    }
}
