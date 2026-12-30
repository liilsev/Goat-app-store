package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream

/** Shrinks a picked picture so it fits in one database document (the rules allow 400 KB). */
fun compressScreenshot(context: Context, uri: Uri): ByteArray {
    fun open() = context.contentResolver.openInputStream(uri) ?: error("Could not open the picture.")
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open().use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1280) sample *= 2
    val decoded = open().use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: error("That file is not a picture.")
    val scale = minOf(1f, 1280f / maxOf(decoded.width, decoded.height))
    val bitmap = Bitmap.createScaledBitmap(
        decoded, (decoded.width * scale).toInt(), (decoded.height * scale).toInt(), true,
    )
    var quality = 80
    while (true) {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (out.size() < 380_000 || quality <= 30) return out.toByteArray()
        quality -= 10
    }
}

/**
 * Turns a picked picture into a small square icon that is stored inside the app's own record,
 * so no separate file hosting is needed.
 */
fun encodeIcon(context: Context, uri: Uri): String {
    fun open() = context.contentResolver.openInputStream(uri) ?: error("Could not open the picture.")
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open().use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 192) sample *= 2
    val decoded = open().use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: error("That file is not a picture.")
    val square = fillSquare(decoded)
    val icon = Bitmap.createScaledBitmap(square, 192, 192, true)
    var quality = 90
    while (true) {
        val out = ByteArrayOutputStream()
        // WebP keeps the see-through corners that most icons have.
        @Suppress("DEPRECATION")
        icon.compress(Bitmap.CompressFormat.WEBP, quality, out)
        val text = "data:image/webp;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        if (text.length < MAX_ICON_LENGTH || quality <= 20) return text
        quality -= 10
    }
}

/** Matches the limit in firestore.rules. */
const val MAX_ICON_LENGTH = 40_000

/** Cuts away a picture's see-through margin, so the logo fills its icon, and makes it square. */
fun fillSquare(source: Bitmap): Bitmap {
    val width = source.width
    val height = source.height
    val pixels = IntArray(width * height)
    source.getPixels(pixels, 0, width, 0, 0, width, height)
    var left = width
    var top = height
    var right = -1
    var bottom = -1
    for (y in 0 until height) for (x in 0 until width) {
        if ((pixels[y * width + x] ushr 24) > 24) {
            left = minOf(left, x)
            right = maxOf(right, x)
            top = minOf(top, y)
            bottom = maxOf(bottom, y)
        }
    }
    if (right < 0) return source
    val w = right - left + 1
    val h = bottom - top + 1
    val side = maxOf(w, h)
    val square = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    Canvas(square).drawBitmap(Bitmap.createBitmap(source, left, top, w, h), (side - w) / 2f, (side - h) / 2f, null)
    return square
}
