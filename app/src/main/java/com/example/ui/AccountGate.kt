package com.example.ui

import android.content.Context
import android.content.Intent
import com.example.auth.ensureGoatProfile
import com.example.auth.connectGoogleAccount
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.data.AccountLink
import com.example.data.LinkState
import com.example.data.LinkedAccount
import com.example.ui.components.ClearGlassBackdrop
import com.example.ui.screens.AccountCard
import com.example.ui.screens.GoatAccountScreen
import com.example.ui.screens.LinkAccountScreen

private fun Context.open(intent: Intent) {
    runCatching { startActivity(intent) }
}

/**
 * Picks what a phone that is not signed in inside the store should see: the account
 * found in the Goat Account app, or the built-in Goat Account.
 */
@Composable
fun AccountGate(
    configured: Boolean,
    store: @Composable (LinkedAccount, onSignIn: () -> Unit) -> Unit,
) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var builtIn by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose {}
    }
    val linked by produceState<LinkedAccount?>(null, refresh) { value = AccountLink.read(context) }
    val approval = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh++ }

    val account = linked
    // Asked once per account, so dismissing it or signing out does not bring it back.
    LaunchedEffect(account?.state, account?.email) {
        val email = account?.email.orEmpty()
        if (!configured || account?.state != LinkState.READY || email.isBlank()) return@LaunchedEffect
        val prefs = context.getSharedPreferences("goat_link", Context.MODE_PRIVATE)
        if (prefs.getString("asked", null) == email) return@LaunchedEffect
        prefs.edit().putString("asked", email).apply()
        if (connectGoogleAccount(context, email)) ensureGoatProfile(context)
    }
    when {
        account == null -> ClearGlassBackdrop {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
        account.state == LinkState.NOT_INSTALLED -> GoatAccountScreen()
        builtIn -> {
            BackHandler { builtIn = false }
            GoatAccountScreen(prefillEmail = account.email, onBack = { builtIn = false })
        }
        account.state != LinkState.READY -> LinkAccountScreen(
            account = account,
            onAllow = { runCatching { approval.launch(AccountLink.approvalIntent()) } },
            onOpenAccountApp = { context.open(AccountLink.manageIntent()) },
            onUseBuiltIn = { builtIn = true },
        )
        configured -> store(account) { builtIn = true }
        else -> ClearGlassBackdrop {
            Column(
                modifier = Modifier.fillMaxSize().statusBarsPadding().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LinkedAccountCard(account)
                Text(
                    "Account detected. This build is not connected to the store server yet, so there is no catalog to show.",
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
    }
}

@Composable
fun LinkedAccountCard(account: LinkedAccount, onSignIn: (() -> Unit)? = null) {
    val context = LocalContext.current
    AccountCard(
        name = account.name,
        handle = account.handle,
        number = account.number,
        email = account.email,
        avatar = account.avatar,
        bio = account.bio,
        phone = account.phone,
        createdAt = account.createdAt,
    ) {
        Button(onClick = { context.open(AccountLink.manageIntent()) }) { Text("Manage in Goat Account") }
        if (onSignIn != null) TextButton(onClick = onSignIn) { Text("Connect this account") }
    }
}
