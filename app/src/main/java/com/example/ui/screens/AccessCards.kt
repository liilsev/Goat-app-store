package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.Publisher
import com.example.ui.components.GlassCard

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            content()
        }
    }
}

@Composable
private fun Line(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Publisher approval status and the admin password box shown on the Dashboard. */
@Composable
fun AccessCards(
    publisherStatus: String?,
    isAdmin: Boolean,
    onRequestPublisher: () -> Unit,
    onUnlockAdmin: (String) -> Unit,
    onOpenAdmin: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (!isAdmin) {
            Section("Publishing") {
                when (publisherStatus) {
                    "APPROVED" -> Line("You are approved. Upload from the Publish tab.")
                    "PENDING" -> Line("Waiting for an admin to approve your request.")
                    else -> {
                        Line("Uploading apps needs an admin's approval.")
                        Button(onClick = onRequestPublisher) { Text("Ask to publish") }
                    }
                }
            }
        }
        Section("Admin") {
            if (isAdmin) {
                Button(onClick = onOpenAdmin) { Text("Open admin dashboard") }
            } else {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Admin password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth().testTag("admin_password"),
                )
                Button(
                    onClick = {
                        onUnlockAdmin(password)
                        password = ""
                    },
                    enabled = password.isNotBlank(),
                ) { Text("Unlock") }
            }
        }
    }
}

@Composable
fun PublisherRequests(publishers: List<Publisher>, onSet: (String, Boolean) -> Unit) {
    Section("Publishers") {
        if (publishers.isEmpty()) Line("No requests yet.")
        publishers.forEach { person ->
            val approved = person.status == "APPROVED"
            Line(person.name.ifBlank { person.email } + " · " + person.email + if (approved) " · approved" else " · waiting")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!approved) Button(onClick = { onSet(person.uid, true) }) { Text("Approve") }
                TextButton(onClick = { onSet(person.uid, false) }) { Text(if (approved) "Remove" else "Reject") }
            }
        }
    }
}
