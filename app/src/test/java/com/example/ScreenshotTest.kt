package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.example.model.InstalledPackageState
import com.example.model.ManagedApp
import com.example.model.PermissionHealth
import com.example.model.UiState
import com.example.ui.components.ClearGlassBackdrop
import com.example.ui.screens.AccessCards
import com.example.ui.screens.AccountCard
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GoatAccountScreen
import com.example.ui.screens.StoreScreen
import com.example.ui.theme.GoatStoreTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class ScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String, content: @Composable () -> Unit) {
        compose.setContent { GoatStoreTheme { ClearGlassBackdrop { content() } } }
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(bitmap)) }
        val small = Bitmap.createScaledBitmap(bitmap, view.width / 2, view.height / 2, true)
        val out = ByteArrayOutputStream()
        small.compress(Bitmap.CompressFormat.JPEG, 88, out)
        // The build log drops very long lines, so the picture goes out in pieces.
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP).chunked(4000).forEach { println("SHOT $name $it") }
    }

    private fun app(id: String, name: String, category: String, color: String, version: Long) = ManagedApp(
        id = id, name = name, packageName = "com.goat.$id", category = category, accentHex = color,
        publisherName = "Goat", latestVersionName = "1.$version", latestVersionCode = version,
        sizeBytes = 14_000_000, apkUrl = "https://example.invalid/a.apk",
        description = "A short line about what $name does for you.",
    )

    @Test
    fun store() = shot("store") {
        StoreScreen(
            appsState = UiState.Success(
                listOf(
                    app("browser", "Goat Browser", "UTILITIES", "#2F6F5E", 4),
                    app("keyboard", "Goat Keyboard", "PRODUCTIVITY", "#9A5B00", 3),
                    app("launcher", "Goat Launcher", "SYSTEM", "#4F46E5", 2),
                ),
            ),
            installedMap = mapOf(
                "com.goat.browser" to InstalledPackageState("com.goat.browser", "1.2", 2, null),
                "com.goat.keyboard" to InstalledPackageState("com.goat.keyboard", "1.3", 3, null),
            ),
            isAdmin = false, onRefresh = {}, onSelectApp = {}, onInstallClick = {}, onOpenAdmin = {},
        )
    }

    @Test
    fun account() = shot("account") {
        DashboardScreen(
            appsState = UiState.Success(emptyList()), downloadsState = UiState.Success(emptyList()),
            installedMap = emptyMap(), profile = null,
            permissionHealth = PermissionHealth(true, false, false, true), deviceOwnerCommand = "",
            onRefreshPermissions = {}, onOpenUnknownSources = {}, onUpdatePreference = { _, _, _, _, _, _, _ -> },
            onSendTestNotification = {}, onCancelOrDeleteDownload = {}, onSignOut = {}, onMessage = {},
            accountCard = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    AccountCard("Goat Member", "@goat", 6904337568, "member@example.com", null, createdAt = 1_780_000_000_000, bio = "Making Goat apps.")
                    AccessCards(null, false, {}, {}, {})
                }
            },
        )
    }

    @Test
    fun signIn() = shot("signin") { GoatAccountScreen() }
}
