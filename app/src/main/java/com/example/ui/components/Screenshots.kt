package com.example.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import com.example.data.encodeIcon
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.Row

const val MAX_SCREENSHOTS = 5

/** Pictures picked for the next upload. */
val LocalScreenshotDraft = compositionLocalOf<SnapshotStateList<Uri>?> { null }

/** Reads an app's screenshots from the server. */
val LocalScreenshotLoader = compositionLocalOf<(suspend (String) -> List<ByteArray>)?> { null }

/** The "add screenshots" part of the publish form. */
@Composable
fun ScreenshotPicker(enabled: Boolean = true) {
    val draft = LocalScreenshotDraft.current ?: return
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(MAX_SCREENSHOTS),
    ) { picked ->
        if (picked.isNotEmpty()) {
            draft.clear()
            draft.addAll(picked.take(MAX_SCREENSHOTS))
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Screenshots", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "Up to $MAX_SCREENSHOTS. New ones replace the old ones.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (draft.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(draft) { uri ->
                    AsyncImage(
                        model = uri,
                        contentDescription = null,
                        modifier = Modifier.width(90.dp).height(160.dp).clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
            TextButton(onClick = { draft.clear() }) { Text("Remove") }
        }
        OutlinedButton(
            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            enabled = enabled,
        ) { Text(if (draft.isEmpty()) "Add screenshots" else "Choose again") }
    }
}

/** The row of screenshots on an app's page. */
@Composable
fun ScreenshotStrip(appId: String) {
    val load = LocalScreenshotLoader.current ?: return
    val shots by produceState(emptyList<ByteArray>(), appId) { value = load(appId) }
    if (shots.isEmpty()) return
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(shots) { bytes ->
            val picture = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }
            if (picture != null) {
                Image(
                    bitmap = picture,
                    contentDescription = "Screenshot",
                    modifier = Modifier.height(280.dp).clip(RoundedCornerShape(16.dp)),
                    contentScale = ContentScale.FillHeight,
                )
            }
        }
    }
}

/** The "app icon" part of the publish form. */
@Composable
fun IconPicker(
    appName: String,
    accentHex: String,
    icon: String,
    enabled: Boolean,
    onPicked: (String) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { encodeIcon(context.applicationContext, uri) } }
                    .onSuccess(onPicked)
                    .onFailure { onError(it.localizedMessage ?: "Could not use that picture.") }
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AppMonogramAvatar(appName = appName.ifBlank { "App" }, accentHex = accentHex, size = 64.dp, iconUrl = icon)
        Column {
            Text("App icon", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            OutlinedButton(
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = enabled,
            ) { Text(if (icon.isEmpty()) "Choose icon" else "Change icon") }
        }
    }
}
