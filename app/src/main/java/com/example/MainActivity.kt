package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.GoatRepository
import com.example.installer.ApkInstallerManager
import com.example.notifications.UpdateNotifier
import com.example.ui.GoatStoreShell
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.GoatStoreTheme
import com.example.viewmodel.GoatStoreViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    private var initialTabRoute by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        initialTabRoute = intent?.getStringExtra(UpdateNotifier.EXTRA_TARGET_TAB)

        setContent {
            GoatStoreTheme {
                val context = LocalContext.current
                var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

                DisposableEffect(Unit) {
                    val listener = FirebaseAuth.AuthStateListener { auth ->
                        currentUser = auth.currentUser
                    }
                    Firebase.auth.addAuthStateListener(listener)
                    onDispose { Firebase.auth.removeAuthStateListener(listener) }
                }

                if (currentUser == null) {
                    AuthScreen(
                        onAuthSuccess = { currentUser = Firebase.auth.currentUser }
                    )
                } else {
                    val uid = currentUser!!.uid
                    key(uid) {
                        val vm: GoatStoreViewModel = viewModel(
                            key = uid,
                            factory = viewModelFactory {
                                initializer {
                                    GoatStoreViewModel(
                                        appContext = context.applicationContext,
                                        repository = GoatRepository(context.applicationContext),
                                        installerManager = ApkInstallerManager(context.applicationContext)
                                    )
                                }
                            }
                        )
                        GoatStoreShell(
                            viewModel = vm,
                            initialTabRoute = initialTabRoute
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        initialTabRoute = intent.getStringExtra(UpdateNotifier.EXTRA_TARGET_TAB)
    }
}
