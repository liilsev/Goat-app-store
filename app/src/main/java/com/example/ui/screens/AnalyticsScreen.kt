package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AnalyticsEvent
import com.example.model.CrashReport
import com.example.model.CrashSeverity
import com.example.model.CrashStatus
import com.example.model.ManagedApp
import com.example.model.UiState
import com.example.ui.components.CrashFreeDonut
import com.example.ui.components.DailyBarChart
import com.example.ui.components.GlassCard
import com.example.ui.components.HorizontalBarRow
import com.example.ui.components.KpiTile
import com.example.ui.components.StatusPill
import com.example.ui.components.formatRelativeSeconds
import com.example.ui.theme.MonoBadgeStyle
import com.example.ui.theme.MonoCodeStyle
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun AnalyticsScreen(
    appsState: UiState<List<ManagedApp>>,
    crashesState: UiState<List<CrashReport>>,
    analyticsState: UiState<List<AnalyticsEvent>>,
    onSubmitCrash: (ManagedApp?, CrashSeverity, String, String) -> Unit
) {
    val apps = (appsState as? UiState.Success)?.data ?: emptyList()
    val crashes = (crashesState as? UiState.Success)?.data ?: emptyList()
    val events = (analyticsState as? UiState.Success)?.data ?: emptyList()

    var showReportDialog by remember { mutableStateOf(false) }
    var expandedCrashId by remember { mutableStateOf<String?>(null) }

    val activeUsers = remember(events) {
        events.filter { it.eventType == "SESSION_ACTIVE" }.map { it.userId }.distinct().size
    }
    val sessionCount = remember(events) {
        events.count { it.eventType == "SESSION_ACTIVE" }
    }
    val fatalCount = remember(crashes) {
        crashes.count { it.severity == CrashSeverity.FATAL.name }
    }
    val crashFreeRate = remember(sessionCount, fatalCount) {
        val total = (sessionCount + fatalCount).coerceAtLeast(1)
        ((total - fatalCount).toFloat() / total.toFloat()) * 100f
    }

    val last7DaysBars = remember(events) {
        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val lblFmt = SimpleDateFormat("EEE", Locale.US)
        val cal = Calendar.getInstance()
        val countsByDay = events
            .filter { it.eventType == "SESSION_ACTIVE" }
            .groupBy { it.dayKey }
            .mapValues { (_, list) -> list.map { it.userId }.distinct().size }
        (6 downTo 0).map { daysAgo ->
            val c = cal.clone() as Calendar
            c.add(Calendar.DAY_OF_YEAR, -daysAgo)
            val key = keyFmt.format(c.time)
            val label = lblFmt.format(c.time).take(2)
            label to (countsByDay[key] ?: 0)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Analytics & Crashes",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Live active users, installs & error telemetry",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = { showReportDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("log_crash_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Log Error")
                }
            }
        }

        // KPIs
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiTile(
                    label = "Active Users",
                    value = "$activeUsers",
                    subtitle = "$sessionCount sessions",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                KpiTile(
                    label = "Open Crashes",
                    value = "${crashes.count { it.status != CrashStatus.RESOLVED.name }}",
                    subtitle = "$fatalCount fatal",
                    accent = if (fatalCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Daily Active Users chart
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Analytics,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Daily Active Users (7 Days)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    DailyBarChart(
                        bars = last7DaysBars,
                        barColor = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Crash-free & Severity breakdown
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CrashFreeDonut(crashFreePercent = crashFreeRate)
                    Spacer(modifier = Modifier.width(18.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val totalC = crashes.size.coerceAtLeast(1).toFloat()
                        val errCount = crashes.count { it.severity == CrashSeverity.ERROR.name }
                        val warnCount = crashes.count { it.severity == CrashSeverity.WARNING.name }
                        HorizontalBarRow(
                            label = "Fatal",
                            valueText = "$fatalCount",
                            fraction = fatalCount / totalC,
                            color = MaterialTheme.colorScheme.error
                        )
                        HorizontalBarRow(
                            label = "Error",
                            valueText = "$errCount",
                            fraction = errCount / totalC,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        HorizontalBarRow(
                            label = "Warning",
                            valueText = "$warnCount",
                            fraction = warnCount / totalC,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }

        // Downloads per app
        if (apps.isNotEmpty()) {
            item {
                val maxDl = apps.maxOfOrNull { it.downloadCount }?.coerceAtLeast(1L) ?: 1L
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Downloads by Application",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        apps.sortedByDescending { it.downloadCount }.take(6).forEach { app ->
                            HorizontalBarRow(
                                label = app.name,
                                valueText = "${app.downloadCount}",
                                fraction = app.downloadCount.toFloat() / maxDl.toFloat(),
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        }

        // Crash Reports Feed
        item {
            Text(
                text = "Recent Error & Crash Reports",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        if (crashes.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BugReport,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Zero crash reports logged. Uncaught app crashes capture automatically on next launch.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(crashes, key = { it.id }) { report ->
                val expanded = expandedCrashId == report.id
                CrashReportCard(
                    report = report,
                    expanded = expanded,
                    onClick = { expandedCrashId = if (expanded) null else report.id }
                )
            }
        }
    }

    if (showReportDialog) {
        SubmitCrashDialog(
            apps = apps,
            onDismiss = { showReportDialog = false },
            onSubmit = { app, sev, title, trace ->
                onSubmitCrash(app, sev, title, trace)
                showReportDialog = false
            }
        )
    }
}

@Composable
fun CrashReportCard(
    report: CrashReport,
    expanded: Boolean,
    onClick: () -> Unit,
    trailingActions: (@Composable () -> Unit)? = null
) {
    val sevColor = when (CrashSeverity.fromRaw(report.severity)) {
        CrashSeverity.FATAL -> MaterialTheme.colorScheme.error
        CrashSeverity.ERROR -> MaterialTheme.colorScheme.tertiary
        CrashSeverity.WARNING -> MaterialTheme.colorScheme.secondary
    }
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        text = report.severity,
                        containerColor = sevColor.copy(alpha = 0.16f),
                        contentColor = sevColor
                    )
                    StatusPill(
                        text = report.status,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = formatRelativeSeconds(report.createdAt?.seconds),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = report.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (expanded) 4 else 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${report.appName} v${report.versionName} • ${report.deviceModel}",
                style = MonoBadgeStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (expanded) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = report.stackTrace,
                    style = MonoCodeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.28f),
                            RoundedCornerShape(12.dp)
                        )
                        .padding(10.dp)
                )
                if (trailingActions != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    trailingActions()
                }
            }
        }
    }
}

@Composable
fun SubmitCrashDialog(
    apps: List<ManagedApp>,
    preselectedApp: ManagedApp? = null,
    onDismiss: () -> Unit,
    onSubmit: (ManagedApp?, CrashSeverity, String, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var stackTrace by remember { mutableStateOf("") }
    var severity by remember { mutableStateOf(CrashSeverity.ERROR) }
    val target = preselectedApp ?: apps.firstOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = com.example.ui.theme.GlassSheetSurface,
        title = { Text("Submit Error Report") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "App: ${target?.name ?: "Goat Store"}",
                    style = MonoBadgeStyle,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CrashSeverity.entries.forEach { sev ->
                        FilterChip(
                            selected = severity == sev,
                            onClick = { severity = sev },
                            label = { Text(sev.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Error Summary") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = stackTrace,
                    onValueChange = { stackTrace = it },
                    label = { Text("Stack Trace / Details") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(target, severity, title, stackTrace) },
                enabled = title.isNotBlank()
            ) {
                Text("Submit")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
