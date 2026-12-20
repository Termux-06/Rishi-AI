package com.example.integrations

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.core.graphics.ColorUtils
import com.example.data.model.ThemePaletteOverride

object LogoPaletteExtractor {

  fun extractLightPaletteFromUri(context: Context, uri: Uri): ThemePaletteOverride? {
    val bitmap = runCatching {
      context.contentResolver.openInputStream(uri)?.use { stream ->
        val options = BitmapFactory.Options().apply {
          inSampleSize = 4
          inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeStream(stream, null, options)
      }
    }.getOrNull() ?: return null

    return try {
      val scaled = Bitmap.createScaledBitmap(bitmap, 48, 48, true)
      val buckets = mutableMapOf<Int, Int>()
      val hsv = FloatArray(3)

      for (y in 0 until scaled.height) {
        for (x in 0 until scaled.width) {
          val pixel = scaled.getPixel(x, y)
          if (Color.alpha(pixel) < 128) continue
          Color.colorToHSV(pixel, hsv)
          val sat = hsv[1]
          val valBright = hsv[2]
          // Skip near-white, near-black, and muddy grays
          if (sat < 0.18f || valBright < 0.12f || valBright > 0.96f && sat < 0.25f) continue

          val quantizedHue = ((hsv[0] / 15f).toInt() * 15) % 360
          val bucketKey = (quantizedHue shl 8) or ((sat * 4).toInt())
          buckets[bucketKey] = (buckets[bucketKey] ?: 0) + 1
        }
      }

      if (buckets.isEmpty()) {
        // Fallback to RISHI AI brand logo spectrum if picked image is purely monochrome
        return ThemePaletteOverride(
          logoUri = uri.toString(),
          primaryHex = 0xFF4356B5L,
          secondaryHex = 0xFF0B78ABL,
          tertiaryHex = 0xFFB83B8EL
        )
      }

      val sortedBuckets = buckets.entries.sortedByDescending { it.value }
      val primaryHue = (sortedBuckets.first().key shr 8).toFloat()
      val secondaryHue = sortedBuckets.drop(1)
        .map { (it.key shr 8).toFloat() }
        .firstOrNull { kotlin.math.abs(it - primaryHue) > 28f }
        ?: ((primaryHue + 150f) % 360f)
      val tertiaryHue = (primaryHue + 45f) % 360f

      val primaryColor = buildContrastSafeAccent(primaryHue, 0.72f, 0.56f)
      val secondaryColor = buildContrastSafeAccent(secondaryHue, 0.68f, 0.48f)
      val tertiaryColor = buildContrastSafeAccent(tertiaryHue, 0.58f, 0.52f)

      ThemePaletteOverride(
        logoUri = uri.toString(),
        primaryHex = (primaryColor.toLong() and 0xFFFFFFFFL),
        secondaryHex = (secondaryColor.toLong() and 0xFFFFFFFFL),
        tertiaryHex = (tertiaryColor.toLong() and 0xFFFFFFFFL)
      )
    } finally {
      bitmap.recycle()
    }
  }

  private fun buildContrastSafeAccent(hue: Float, sat: Float, initialValue: Float): Int {
    var v = initialValue
    var color = Color.HSVToColor(floatArrayOf(hue, sat, v))
    while (ColorUtils.calculateContrast(Color.WHITE, color) < 4.5 && v > 0.22f) {
      v -= 0.05f
      color = Color.HSVToColor(floatArrayOf(hue, sat, v))
    }
    return color
  }
}
