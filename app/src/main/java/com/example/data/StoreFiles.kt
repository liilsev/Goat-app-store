package com.example.data

import android.content.Context
import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import okio.buffer
import okio.source
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** The store's own file server (worker/goat-store-files.js), which keeps APKs in a private repo. */
object StoreFiles {
    private const val BASE = "https://goat-app-store.liilsev.workers.dev"
    // The server takes 100 MB at a time, so bigger APKs go up in parts.
    private const val PART_BYTES = 100L * 1000 * 1000
    private const val MAX_BYTES = 20 * PART_BYTES

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.MINUTES)
        .readTimeout(5, TimeUnit.MINUTES)
        .build()

    fun isStoreFile(url: String) = url.startsWith("$BASE/d/")

    /** The sign-in token the server checks, or null when browsing as a guest. */
    suspend fun token(): String? = runCatching {
        FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token
    }.getOrNull()

    /** Sends the APK and returns the download link to store with the app. */
    suspend fun upload(
        context: Context,
        uri: Uri,
        packageName: String,
        onProgress: (percent: Int) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        val length = context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        require(length > 0) { "Could not read the APK. Choose it again." }
        require(length <= MAX_BYTES) { "The APK is over 2 GB, which is the upload limit." }
        val parts = ((length + PART_BYTES - 1) / PART_BYTES).toInt()
        val ids = (0 until parts).map { index ->
            val offset = index * PART_BYTES
            val size = minOf(PART_BYTES, length - offset)
            // One more try, so a short signal drop doesn't throw away a long upload.
            var last = -1
            val sent = { bytes: Long ->
                val percent = ((offset + bytes) * 100 / length).toInt()
                if (percent != last) {
                    last = percent
                    onProgress(percent)
                }
            }
            runCatching { sendPart(context, uri, packageName, offset, size, sent) }
                .getOrElse { sendPart(context, uri, packageName, offset, size, sent) }
        }
        "$BASE/d/" + ids.joinToString("-") + "/" + packageName.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".apk"
    }

    private suspend fun sendPart(
        context: Context,
        uri: Uri,
        packageName: String,
        offset: Long,
        size: Long,
        onSent: (bytes: Long) -> Unit,
    ): Long {
        val body = object : RequestBody() {
            override fun contentType() = "application/vnd.android.package-archive".toMediaType()
            override fun contentLength() = size
            override fun writeTo(sink: BufferedSink) {
                val input = context.contentResolver.openInputStream(uri) ?: error("Could not read the APK.")
                input.source().buffer().use {
                    it.skip(offset)
                    // In small steps, so the progress bar moves.
                    var done = 0L
                    while (done < size) {
                        val step = minOf(64 * 1024L, size - done)
                        sink.write(it, step)
                        sink.flush()
                        done += step
                        onSent(done)
                    }
                }
            }
        }
        // Asked for every part: a long upload can outlive one token.
        val signIn = token() ?: error("Sign in first.")
        val request = Request.Builder()
            .url("$BASE/upload?app=" + Uri.encode(packageName))
            .header("Authorization", "Bearer $signIn")
            .post(body)
            .build()
        return client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            check(response.isSuccessful) { text.take(150).ifBlank { "Upload failed: HTTP ${response.code}" } }
            JSONObject(text).getLong("id")
        }
    }
}
