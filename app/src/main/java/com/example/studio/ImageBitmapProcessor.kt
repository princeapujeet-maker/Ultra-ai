package com.example.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import kotlin.math.min

data class ImageEditParams(
    val brightness: Float = 0f,     // -100..100
    val contrast: Float = 1f,       // 0.5..2.0
    val saturation: Float = 1f,     // 0.0..2.0
    val overlayHeadline: String = "",
    val overlaySubtext: String = "",
    val headlineColorHex: String = "#00F0FF",
    val targetAspect: String = "Original" // Original, 16:9 (1280x720), 1:1, 9:16
)

object ImageBitmapProcessor {

    fun decodeUriSafely(context: Context, uri: Uri, maxDim: Int = 1600): Bitmap? {
        return try {
            val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, optsBounds)
            }
            var sample = 1
            while (optsBounds.outWidth / sample > maxDim || optsBounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun applyEdits(source: Bitmap, params: ImageEditParams): Bitmap {
        val cropped = cropToAspect(source, params.targetAspect)
        val out = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        // Color adjustments
        val cm = ColorMatrix()
        cm.setSaturation(params.saturation)

        val c = params.contrast
        val t = (1f - c) * 128f + params.brightness
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(contrastMatrix)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(cropped, 0f, 0f, paint)

        // Typography overlay for YouTube Thumbnails & Social Posters
        if (params.overlayHeadline.isNotBlank() || params.overlaySubtext.isNotBlank()) {
            val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(145, 5, 8, 18)
            }
            val barTop = out.height * 0.66f
            canvas.drawRoundRect(
                RectF(out.width * 0.04f, barTop, out.width * 0.96f, out.height * 0.95f),
                24f,
                24f,
                scrimPaint
            )

            val headlineColor = try {
                Color.parseColor(params.headlineColorHex)
            } catch (_: Exception) {
                Color.CYAN
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = headlineColor
                textSize = (out.height * 0.085f).coerceIn(28f, 96f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setShadowLayer(12f, 0f, 4f, Color.BLACK)
            }
            canvas.drawText(
                params.overlayHeadline.take(44),
                out.width * 0.08f,
                barTop + out.height * 0.12f,
                textPaint
            )

            if (params.overlaySubtext.isNotBlank()) {
                val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = (out.height * 0.045f).coerceIn(18f, 48f)
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                }
                canvas.drawText(
                    params.overlaySubtext.take(64),
                    out.width * 0.08f,
                    barTop + out.height * 0.21f,
                    subPaint
                )
            }
        }
        return out
    }

    private fun cropToAspect(source: Bitmap, aspect: String): Bitmap {
        val ratio = when (aspect) {
            "16:9 (1280x720)" -> 16f / 9f
            "1:1" -> 1f
            "9:16" -> 9f / 16f
            else -> return source
        }
        val srcW = source.width
        val srcH = source.height
        val currentRatio = srcW.toFloat() / srcH.toFloat()
        val (cropW, cropH) = if (currentRatio > ratio) {
            (srcH * ratio).toInt().coerceAtLeast(1) to srcH
        } else {
            srcW to (srcW / ratio).toInt().coerceAtLeast(1)
        }
        val startX = ((srcW - cropW) / 2).coerceAtLeast(0)
        val startY = ((srcH - cropH) / 2).coerceAtLeast(0)
        val cropped = Bitmap.createBitmap(
            source,
            startX,
            startY,
            min(cropW, srcW - startX),
            min(cropH, srcH - startY)
        )
        return if (aspect == "16:9 (1280x720)") {
            Bitmap.createScaledBitmap(cropped, 1280, 720, true)
        } else cropped
    }
}
