package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
    val side = minOf(decoded.width, decoded.height)
    val square = Bitmap.createBitmap(decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side)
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
