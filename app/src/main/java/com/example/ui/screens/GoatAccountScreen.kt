package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.text.DateFormat
import java.util.Date
import androidx.credentials.CredentialManager
import com.example.auth.ensureGoatProfile
import com.example.auth.isServerConfigured
import com.example.auth.onGoogleSignInClicked
import com.example.auth.registerWithEmail
import com.example.auth.sendPasswordReset
import com.example.auth.signInWithEmail
import com.example.data.LinkState
import com.example.data.LinkedAccount
import com.example.ui.components.ClearGlassBackdrop
import com.example.ui.components.GlassCard

@Composable
private fun AccountPage(content: @Composable () -> Unit) {
    ClearGlassBackdrop {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Spacer(Modifier.height(24.dp))
                Text(
                    "Goat Account",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                content()
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The built-in Goat Account: sign in or create the same account the Goat Account app uses. */
@Composable
fun GoatAccountScreen(
    prefillEmail: String = "",
    onBack: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val configured = remember(context) { isServerConfigured(context) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf(prefillEmail) }
    var password by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val fail: (String) -> Unit = {
        busy = false
        message = it
    }

    AccountPage {
        Note(if (creating) "Create your account for all Goat apps." else "Sign in with your Goat account.")
        if (!configured) {
            Note("This build is not connected to the Goat server yet, so signing in is turned off.")
        }
        if (creating) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(80) },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth().testTag("account_email"),
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        if (message.isNotBlank()) {
            Text(message, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }
        Button(
            onClick = {
                busy = true
                message = ""
                if (creating) {
                    registerWithEmail(context, name, email, password, fail)
                } else {
                    signInWithEmail(context, email, password, fail)
                }
            },
            enabled = configured && !busy && email.isNotBlank() && password.length >= 6 &&
                (!creating || name.isNotBlank()),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Text(if (busy) "Please wait…" else if (creating) "Create account" else "Sign in")
        }
        OutlinedButton(
            onClick = {
                message = ""
                onGoogleSignInClicked(
                    context = context,
                    credentialManager = CredentialManager.create(context),
                    scope = scope,
                    onAuthSuccess = { ensureGoatProfile(context) },
                    onAuthError = { message = it },
                    onAuthCancelled = {},
                )
            },
            enabled = configured && !busy,
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("google_sign_in_button"),
        ) { Text("Continue with Google") }
        TextButton(onClick = { creating = !creating; message = "" }) {
            Text(if (creating) "I already have an account" else "Create a Goat account")
        }
        if (!creating) {
            TextButton(
                onClick = { sendPasswordReset(email) { message = it } },
                enabled = configured && email.isNotBlank(),
            ) { Text("Forgot password?") }
        }
        if (onBack != null) TextButton(onClick = onBack) { Text("Back to the store") }
    }
}

/** Shown when the Goat Account app is installed but the store cannot read the account yet. */
@Composable
fun LinkAccountScreen(
    account: LinkedAccount,
    onAllow: () -> Unit,
    onOpenAccountApp: () -> Unit,
    onUseBuiltIn: () -> Unit,
) {
    AccountPage {
        Note(
            when (account.state) {
                LinkState.NEEDS_APPROVAL -> "Goat Account found on this phone. Allow the store to see who is signed in."
                LinkState.REVOKED -> "You removed the store's access. Restore it inside Goat Account."
                LinkState.OUTDATED -> "Your Goat Account app is too old or not answering. Update it, then come back."
                else -> "Goat Account is installed but nobody is signed in."
            },
        )
        if (account.state == LinkState.NEEDS_APPROVAL) {
            Button(onClick = onAllow, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Allow") }
        }
        Button(onClick = onOpenAccountApp, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text("Open Goat Account")
        }
        TextButton(onClick = onUseBuiltIn) { Text("Sign in here instead") }
    }
}

@Composable
private fun Detail(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text(
            value.ifBlank { "Not added" },
            style = MaterialTheme.typography.bodyMedium,
            color = if (value.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun AccountCard(
    name: String,
    handle: String,
    number: Long,
    email: String,
    avatar: ByteArray?,
    modifier: Modifier = Modifier,
    bio: String = "",
    phone: String = "",
    createdAt: Long = 0L,
    avatarUrl: String? = null,
    actions: @Composable () -> Unit = {},
) {
    val picture = remember(avatar) {
        avatar?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap()
    }
    GlassCard(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val circle = Modifier.size(56.dp).clip(CircleShape)
                if (picture != null) {
                    Image(picture, contentDescription = null, modifier = circle)
                } else if (avatarUrl != null) {
                    AsyncImage(avatarUrl, contentDescription = null, modifier = circle)
                } else {
                    Box(circle.background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) {
                        Text(
                            name.ifBlank { email }.take(1).uppercase(),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        name.ifBlank { "Goat Member" },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (handle.isNotBlank()) Note(handle)
                }
            }
            Detail("Email", email)
            Detail("Goat ID", if (number > 0) number.toString() else "")
            Detail("Phone", phone)
            Detail("Bio", bio)
            Detail(
                "Member since",
                if (createdAt > 0) DateFormat.getDateInstance(DateFormat.LONG).format(Date(createdAt)) else "",
            )
            actions()
        }
    }
}
