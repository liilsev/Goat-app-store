package com.example

import android.content.Intent
import android.os.Bundle
import android.os.Build
import android.Manifest
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.example.ui.components.LocalScreenshotDraft
import com.example.ui.components.LocalScreenshotLoader
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.isServerConfigured
import com.example.data.GoatRepository
import com.example.deeplink.AppLinks
import com.example.installer.ApkInstallerManager
import com.example.notifications.UpdateNotifier
import com.example.ui.AccountGate
import com.example.ui.GoatStoreShell
import com.example.ui.LinkedAccountCard
import com.example.ui.theme.GoatStoreTheme
import com.example.viewmodel.GoatStoreViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    private var initialTabRoute by mutableStateOf<String?>(null)
    private var initialAppPackage by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        initialTabRoute = intent?.getStringExtra(UpdateNotifier.EXTRA_TARGET_TAB)
        initialAppPackage = AppLinks.packageNameFrom(intent?.data)
        val configured = isServerConfigured(this)
        // Android 13+ shows no notifications until asked.
        if (savedInstanceState == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !UpdateNotifier.hasNotificationPermission(this)
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        setContent {
            GoatStoreTheme {
                var currentUser by remember {
                    mutableStateOf(if (configured) Firebase.auth.currentUser else null)
                }

                if (configured) {
                    DisposableEffect(Unit) {
                        val listener = FirebaseAuth.AuthStateListener { auth ->
                            currentUser = auth.currentUser
                        }
                        Firebase.auth.addAuthStateListener(listener)
                        onDispose { Firebase.auth.removeAuthStateListener(listener) }
                    }
                }

                val user = currentUser
                if (user == null) {
                    AccountGate(configured = configured) { account, onSignIn ->
                        Store(sessionKey = "guest") { vm ->
                            GoatStoreShell(
                                viewModel = vm,
                                initialTabRoute = initialTabRoute,
                                initialAppPackage = initialAppPackage,
                                guestAccount = { LinkedAccountCard(account, onSignIn) }
                            )
                        }
                    }
                } else {
                    Store(sessionKey = user.uid) { vm ->
                        GoatStoreShell(
                            viewModel = vm,
                            initialTabRoute = initialTabRoute,
                            initialAppPackage = initialAppPackage
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun Store(sessionKey: String, content: @Composable (GoatStoreViewModel) -> Unit) {
        val context = LocalContext.current.applicationContext
        key(sessionKey) {
            val vm: GoatStoreViewModel =
                viewModel(
                    key = sessionKey,
                    factory = viewModelFactory {
                        initializer {
                            GoatStoreViewModel(
                                appContext = context,
                                repository = GoatRepository(context),
                                installerManager = ApkInstallerManager(context)
                            )
                        }
                    }
                )
            LaunchedEffect(vm) { vm.resumeIfStopped() }
            CompositionLocalProvider(
                LocalScreenshotDraft provides vm.screenshotDraft,
                LocalScreenshotLoader provides vm::loadScreenshots,
            ) { content(vm) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        initialTabRoute = intent.getStringExtra(UpdateNotifier.EXTRA_TARGET_TAB)
        initialAppPackage = AppLinks.packageNameFrom(intent.data)
    }
}
