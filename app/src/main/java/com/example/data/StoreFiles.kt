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
import okio.source
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** The store's own file server (worker/goat-store-files.js), which keeps APKs in a private repo. */
object StoreFiles {
    private const val BASE = "https://goat-store-files.liilsev.workers.dev"
    private const val MAX_BYTES = 100L * 1000 * 1000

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
    suspend fun upload(context: Context, uri: Uri, packageName: String): String = withContext(Dispatchers.IO) {
        val length = context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        require(length > 0) { "Could not read the APK. Choose it again." }
        require(length <= MAX_BYTES) { "The APK is over 100 MB, which is the upload limit." }
        val body = object : RequestBody() {
            override fun contentType() = "application/vnd.android.package-archive".toMediaType()
            override fun contentLength() = length
            override fun writeTo(sink: BufferedSink) {
                val input = context.contentResolver.openInputStream(uri) ?: error("Could not read the APK.")
                input.source().use { sink.writeAll(it) }
            }
        }
        val signIn = token() ?: error("Sign in first.")
        val request = Request.Builder()
            .url("$BASE/upload?app=" + Uri.encode(packageName))
            .header("Authorization", "Bearer $signIn")
            .post(body)
            .build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            check(response.isSuccessful) { text.take(150).ifBlank { "Upload failed: HTTP ${response.code}" } }
            JSONObject(text).getString("url")
        }
    }
}
