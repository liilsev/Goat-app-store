package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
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
