package com.example.deeplink

import android.content.Intent
import android.net.Uri

/**
 * Links that open a specific app's page inside Goat Store, e.g. for sharing an
 * app with someone who already has the store installed: `goatstore://app/<packageName>`.
 *
 * The package name (not the Firestore document id) is used so links stay valid
 * even if an app is ever re-published under a new document.
 */
object AppLinks {
    private const val SCHEME = "goatstore"
    private const val HOST = "app"

    fun uriFor(packageName: String): Uri = Uri.parse("$SCHEME://$HOST/$packageName")

    /** The package name a deep link points to, or null if this isn't one of our links. */
    fun packageNameFrom(uri: Uri?): String? {
        if (uri == null || uri.scheme != SCHEME || uri.host != HOST) return null
        return uri.pathSegments.firstOrNull()?.takeIf { it.isNotBlank() }
    }

    /** A share-sheet intent with the app's name and link, ready to send anywhere. */
    fun shareIntent(packageName: String, appName: String): Intent {
        val link = uriFor(packageName).toString()
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "$appName on Goat Store:\n$link")
        }
    }
}
