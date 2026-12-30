package com.example.ui.components

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.util.Base64
import android.graphics.BitmapFactory
import com.example.data.fillSquare
import androidx.compose.runtime.remember
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.AuroraIndigo
import com.example.ui.theme.GlassBodyTint
import com.example.ui.theme.GlassBottomTint
import com.example.ui.theme.GlassRimBright
import com.example.ui.theme.GlassRimSoft
import com.example.ui.theme.GlassTopSheen
import com.example.ui.theme.MonoBadgeStyle
import com.example.ui.theme.ObsidianBg
import java.util.Locale

/**
 * Luminous multi-layer ambient aurora canvas placed behind translucent glass surfaces
 * so frosted cards, pills, and floating docks visibly refract light and color.
 */
@Composable
fun ClearGlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.graphicsLayer {
            renderEffect = RenderEffect
                .createBlurEffect(120f, 120f, Shader.TileMode.CLAMP)
                .asComposeRenderEffect()
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF04101A),
                        ObsidianBg,
                        Color(0xFF071622)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(900f, 1800f)
                )
            )
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(blurModifier)
        ) {
            val w = size.width
            val h = size.height
            // Top-left electric emerald orb
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(AuroraEmerald.copy(alpha = 0.42f), Color.Transparent),
                    center = Offset(w * 0.14f, h * 0.12f),
                    radius = w * 0.72f
                ),
                center = Offset(w * 0.14f, h * 0.12f),
                radius = w * 0.72f
            )
            // Mid-right icy cyan orb
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(AuroraCyan.copy(alpha = 0.36f), Color.Transparent),
                    center = Offset(w * 0.92f, h * 0.42f),
                    radius = w * 0.68f
                ),
                center = Offset(w * 0.92f, h * 0.42f),
                radius = w * 0.68f
            )
            // Lower-left soft indigo glass reflection orb
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(AuroraIndigo.copy(alpha = 0.32f), Color.Transparent),
                    center = Offset(w * 0.22f, h * 0.84f),
                    radius = w * 0.74f
                ),
                center = Offset(w * 0.22f, h * 0.84f),
                radius = w * 0.74f
            )
            // Subtle crisp top-right light streak
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFE0F7FF).copy(alpha = 0.12f), Color.Transparent),
                    center = Offset(w * 0.78f, h * 0.08f),
                    radius = w * 0.45f
                ),
                center = Offset(w * 0.78f, h * 0.08f),
                radius = w * 0.45f
            )
        }
        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color = GlassRimBright,
    backgroundColor: Color = GlassBodyTint,
    cornerRadius: Dp = 22.dp,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val rimBrush = Brush.linearGradient(
        colors = listOf(
            borderColor.copy(alpha = borderColor.alpha.coerceAtLeast(0.32f)),
            GlassRimSoft,
            borderColor.copy(alpha = 0.18f)
        ),
        start = Offset.Zero,
        end = Offset(700f, 500f)
    )
    val fillBrush = Brush.verticalGradient(
        colors = listOf(
            GlassTopSheen.copy(alpha = if (backgroundColor == GlassBodyTint) 0.16f else backgroundColor.alpha + 0.06f),
            backgroundColor,
            GlassBottomTint.copy(alpha = if (backgroundColor == GlassBodyTint) 0.08f else backgroundColor.alpha)
        )
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(fillBrush, shape)
            .drawBehind {
                // Crisp top inner specular highlight hairline
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.42f),
                            Color.Transparent
                        )
                    ),
                    start = Offset(size.width * 0.08f, 1.dp.toPx()),
                    end = Offset(size.width * 0.92f, 1.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .border(width = 1.dp, brush = rimBrush, shape = shape)
    ) {
        content()
    }
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .clip(shape)
            .background(containerColor, shape)
            .border(
                width = 0.75.dp,
                color = contentColor.copy(alpha = 0.35f),
                shape = shape
            )
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text.uppercase(Locale.US),
            style = MonoBadgeStyle,
            color = contentColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun KpiTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    GlassCard(
        modifier = modifier,
        borderColor = accent.copy(alpha = 0.48f),
        cornerRadius = 20.dp
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(accent)
                    .border(1.dp, Color.White.copy(alpha = 0.65f), CircleShape)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun AppMonogramAvatar(
    appName: String,
    accentHex: String,
    size: Dp = 48.dp,
    iconUrl: String = ""
) {
    val accent = parseHexColor(accentHex, MaterialTheme.colorScheme.primary)
    val initials = appName
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifBlank { "G" }
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        accent.copy(alpha = 0.34f),
                        Color.White.copy(alpha = 0.08f),
                        accent.copy(alpha = 0.14f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.55f),
                        accent.copy(alpha = 0.45f)
                    )
                ),
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        val model: Any? = remember(iconUrl) {
            when {
                iconUrl.startsWith("https://") -> iconUrl
                iconUrl.startsWith("data:image/") -> runCatching {
                    val bytes = Base64.decode(iconUrl.substringAfter(","), Base64.DEFAULT)
                    fillSquare(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
                }.getOrNull()
                else -> null
            }
        }
        // Initials only when there is no picture: they would show through a see-through icon.
        if (model == null) {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 1
            )
        }
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = "$appName icon",
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape),
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
fun EmptyArtworkCard(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_releases)
    } else {
        null
    }
    GlassCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AsyncImage(
                model = R.drawable.img_empty_releases,
                contentDescription = title,
                placeholder = previewPainter,
                error = previewPainter,
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .height(140.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(
                        1.dp,
                        Color.White.copy(alpha = 0.22f),
                        RoundedCornerShape(16.dp)
                    ),
                contentScale = ContentScale.Crop
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (action != null) {
                Spacer(modifier = Modifier.height(16.dp))
                action()
            }
        }
    }
}

@Composable
fun DailyBarChart(
    bars: List<Pair<String, Int>>,
    barColor: Color,
    modifier: Modifier = Modifier
) {
    val trackColor = Color.White.copy(alpha = 0.08f)
    val maxVal = (bars.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
        ) {
            if (bars.isEmpty()) return@Canvas
            val count = bars.size
            val slot = size.width / count.toFloat()
            val barWidth = (slot * 0.56f).coerceAtMost(28.dp.toPx())
            bars.forEachIndexed { idx, (_, value) ->
                val x = idx * slot + (slot - barWidth) / 2f
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(x, 0f),
                    size = Size(barWidth, size.height),
                    cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx())
                )
                val fraction = value.toFloat() / maxVal.toFloat()
                val h = (size.height * fraction).coerceAtLeast(if (value > 0) 6.dp.toPx() else 0f)
                if (h > 0f) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.9f), barColor, barColor.copy(alpha = 0.42f)),
                            startY = size.height - h,
                            endY = size.height
                        ),
                        topLeft = Offset(x, size.height - h),
                        size = Size(barWidth, h),
                        cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx())
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            bars.forEach { (label, _) ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun CrashFreeDonut(
    crashFreePercent: Float,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val error = MaterialTheme.colorScheme.error
    val track = Color.White.copy(alpha = 0.12f)
    val clamped = crashFreePercent.coerceIn(0f, 100f)

    Box(modifier = modifier.size(96.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 10.dp.toPx()
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            drawArc(
                color = track,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            val sweep = 360f * (clamped / 100f)
            drawArc(
                color = if (clamped >= 95f) primary else error,
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = String.format(Locale.US, "%.0f%%", clamped),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "FREE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun HorizontalBarRow(
    label: String,
    valueText: String,
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = valueText,
                style = MonoBadgeStyle,
                color = color
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.10f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                    .height(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            listOf(color.copy(alpha = 0.72f), color, Color.White.copy(alpha = 0.75f))
                        )
                    )
            )
        }
    }
}

fun parseHexColor(hex: String, fallback: Color): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
    else String.format(Locale.US, "%.0f KB", kb)
}

fun formatRelativeSeconds(epochSeconds: Long?): String {
    if (epochSeconds == null || epochSeconds <= 0L) return "Just now"
    val diff = (System.currentTimeMillis() / 1000L) - epochSeconds
    return when {
        diff < 60 -> "Just now"
        diff < 3600 -> "${diff / 60}m ago"
        diff < 86400 -> "${diff / 3600}h ago"
        else -> "${diff / 86400}d ago"
    }
}
