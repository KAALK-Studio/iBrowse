package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.home.HomeWidgetDataManager
import com.example.home.MarketChartSnapshot
import com.example.home.SystemTelemetrySnapshot
import com.example.home.WeatherSnapshot
import com.example.model.HomeWidgetItem
import com.example.model.HomeWidgetType
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun HomeWidgetCardFrame(
    widget: HomeWidgetItem,
    editMode: Boolean,
    hasWallpaper: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggleSpan: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val containerColor = if (hasWallpaper) {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    Surface(
        modifier = modifier.testTag("home_widget_${widget.type.name.lowercase()}"),
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            if (editMode) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = widget.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onMoveUp, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.widget_move_earlier), modifier = Modifier.size(15.dp))
                        }
                        IconButton(onClick = onMoveDown, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, stringResource(R.string.widget_move_later), modifier = Modifier.size(15.dp))
                        }
                        IconButton(onClick = onToggleSpan, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.ViewAgenda, stringResource(R.string.widget_resize_cd), modifier = Modifier.size(15.dp))
                        }
                        IconButton(onClick = onRemove, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.widget_remove_cd), tint = StatusError, modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
            content()
        }
    }
}

@Composable
fun GreetingWidgetContent(
    greetingText: String,
    onEditGreeting: () -> Unit
) {
    val dateStr = remember {
        SimpleDateFormat("EEEE, MMM d", Locale.US).format(Date())
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = dateStr.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = greetingText.ifBlank { stringResource(R.string.default_greeting) },
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(
            onClick = onEditGreeting,
            modifier = Modifier.size(34.dp).testTag("edit_greeting_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = stringResource(R.string.edit_greeting_cd),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
fun ClockWidgetContent() {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }
    val cal = remember(nowMs) { Calendar.getInstance().apply { timeInMillis = nowMs } }
    val timeText = remember(nowMs / 1000L) {
        SimpleDateFormat("HH:mm", Locale.US).format(Date(nowMs))
    }
    val secText = remember(nowMs / 1000L) {
        SimpleDateFormat(":ss", Locale.US).format(Date(nowMs))
    }
    val dayText = remember(nowMs / 60_000L) {
        SimpleDateFormat("EEE, MMM d", Locale.US).format(Date(nowMs))
    }

    val ringColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    val handColor = MaterialTheme.colorScheme.onSurface
    val accentColor = MaterialTheme.colorScheme.primary

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Canvas(modifier = Modifier.size(56.dp)) {
            val radius = size.minDimension / 2f - 3.dp.toPx()
            val c = Offset(size.width / 2f, size.height / 2f)
            drawCircle(color = ringColor, radius = radius, center = c, style = Stroke(width = 1.8.dp.toPx()))

            val hour = (cal.get(Calendar.HOUR) % 12) + cal.get(Calendar.MINUTE) / 60f
            val min = cal.get(Calendar.MINUTE).toFloat()
            val sec = cal.get(Calendar.SECOND).toFloat()

            fun handEnd(fraction: Float, len: Float): Offset {
                val angle = (fraction * 2.0 * PI) - (PI / 2.0)
                return Offset(c.x + (cos(angle) * len).toFloat(), c.y + (sin(angle) * len).toFloat())
            }

            drawLine(handColor, c, handEnd(hour / 12f, radius * 0.55f), strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round)
            drawLine(handColor, c, handEnd(min / 60f, radius * 0.78f), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
            drawLine(accentColor, c, handEnd(sec / 60f, radius * 0.85f), strokeWidth = 1.2.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(accentColor, radius = 2.5.dp.toPx(), center = c)
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = secText,
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
            Text(
                text = dayText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
fun WeatherWidgetContent(
    weather: WeatherSnapshot?,
    configuredCity: String,
    isSyncing: Boolean,
    onSyncWeather: () -> Unit,
    onEditCity: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onEditCity)
            ) {
                Icon(Icons.Rounded.WbSunny, null, tint = StatusWarning, modifier = Modifier.size(16.dp))
                Text(
                    text = weather?.city ?: configuredCity,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onSyncWeather,
                enabled = !isSyncing,
                modifier = Modifier.size(28.dp).testTag("weather_sync_btn")
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Refresh, stringResource(R.string.sync_offline_cd), modifier = Modifier.size(15.dp))
                }
            }
        }
        if (weather != null) {
            Text(
                text = "${weather.tempC.toInt()}°C",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "${weather.conditionLabel} • ${weather.humidityPercent}% RH",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            Text(
                text = stringResource(R.string.widget_tap_sync_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun RamMonitorWidgetContent(telemetry: SystemTelemetrySnapshot) {
    val appFrac = if (telemetry.appMaxRamMb > 0) {
        (telemetry.appUsedRamMb.toFloat() / telemetry.appMaxRamMb.toFloat()).coerceIn(0.05f, 1f)
    } else 0.1f
    val sysFrac = if (telemetry.systemTotalRamMb > 0) {
        (telemetry.systemUsedRamMb.toFloat() / telemetry.systemTotalRamMb.toFloat()).coerceIn(0.05f, 1f)
    } else 0.1f
    val appColor = MaterialTheme.colorScheme.primary
    val sysColor = MaterialTheme.colorScheme.tertiary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Canvas(modifier = Modifier.size(54.dp)) {
            val strokeOuter = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
            val strokeInner = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            drawArc(trackColor, 0f, 360f, false, style = strokeOuter)
            drawArc(sysColor, -90f, sysFrac * 360f, false, style = strokeOuter)
            val inset = 8.dp.toPx()
            val innerSize = Size(size.width - inset * 2, size.height - inset * 2)
            drawArc(trackColor, 0f, 360f, false, Offset(inset, inset), innerSize, style = strokeInner)
            drawArc(appColor, -90f, appFrac * 360f, false, Offset(inset, inset), innerSize, style = strokeInner)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.Memory, null, tint = appColor, modifier = Modifier.size(14.dp))
                Text(
                    text = "RAM",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "App: ${telemetry.appUsedRamMb}/${telemetry.appMaxRamMb}MB",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = appColor,
                maxLines = 1
            )
            val sysUsedGb = String.format(Locale.US, "%.1f", telemetry.systemUsedRamMb / 1024f)
            val sysTotGb = String.format(Locale.US, "%.1f", telemetry.systemTotalRamMb / 1024f)
            Text(
                text = "Sys: $sysUsedGb/${sysTotGb}GB",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
fun BatteryCpuWidgetContent(telemetry: SystemTelemetrySnapshot) {
    val batColor = when {
        telemetry.isCharging -> StatusConnected
        telemetry.batteryPercent <= 20 -> StatusError
        else -> MaterialTheme.colorScheme.primary
    }
    val cpuColor = MaterialTheme.colorScheme.secondary

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(
                    imageVector = if (telemetry.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                    contentDescription = null,
                    tint = batColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "${telemetry.batteryPercent}%",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = if (telemetry.batteryTempC > 0f) "${telemetry.batteryTempC}°C" else "${telemetry.cpuCores}c",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("CPU", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val freqSuffix = if (telemetry.cpuFreqMhz > 0) " • ${telemetry.cpuFreqMhz}MHz" else ""
                Text(
                    text = "${telemetry.cpuLoadPercent}%$freqSuffix",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = cpuColor
                )
            }
            val ratio = (telemetry.cpuLoadPercent / 100f).coerceIn(0.05f, 1f)
            val track = MaterialTheme.colorScheme.surfaceVariant
            Canvas(modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape)) {
                drawRect(track)
                drawRect(cpuColor, size = Size(size.width * ratio, size.height))
            }
        }
    }
}

@Composable
fun MarketChartWidgetContent(
    selectedSymbol: String,
    snapshot: MarketChartSnapshot?,
    isSyncing: Boolean,
    onSelectSymbol: (String) -> Unit,
    onSyncSymbol: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HomeWidgetDataManager.supportedMarketSymbols.forEach { sym ->
                    FilterChip(
                        selected = sym == selectedSymbol,
                        onClick = { onSelectSymbol(sym) },
                        label = { Text(sym, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            IconButton(
                onClick = { onSyncSymbol(selectedSymbol) },
                enabled = !isSyncing,
                modifier = Modifier.size(30.dp).testTag("market_sync_btn")
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Refresh, stringResource(R.string.sync_offline_cd), modifier = Modifier.size(16.dp))
                }
            }
        }

        if (snapshot != null && snapshot.points.size >= 2) {
            val isUp = snapshot.changePercent >= 0.0
            val chartColor = if (isUp) StatusConnected else StatusError
            val priceStr = if (snapshot.currentPrice < 10.0) {
                String.format(Locale.US, "%.4f", snapshot.currentPrice)
            } else {
                String.format(Locale.US, "%,.2f", snapshot.currentPrice)
            }
            val pctStr = String.format(Locale.US, "%+.2f%%", snapshot.changePercent)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = snapshot.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = priceStr,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = chartColor.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isUp) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
                            contentDescription = null,
                            tint = chartColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = pctStr,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = chartColor
                        )
                    }
                }
            }

            val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
            Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
                val pts = snapshot.points
                val minVal = pts.minOrNull() ?: 0f
                val maxVal = pts.maxOrNull() ?: 1f
                val span = (maxVal - minVal).takeIf { it > 0f } ?: 1f
                val stepX = size.width / (pts.size - 1).coerceAtLeast(1)
                val padTop = 8.dp.toPx()
                val usableH = (size.height - padTop * 2).coerceAtLeast(1f)

                drawLine(gridColor, Offset(0f, size.height * 0.5f), Offset(size.width, size.height * 0.5f), strokeWidth = 1.dp.toPx())

                val linePath = Path()
                val fillPath = Path()
                pts.forEachIndexed { idx, v ->
                    val x = idx * stepX
                    val norm = (v - minVal) / span
                    val y = padTop + (1f - norm) * usableH
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, size.height)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(size.width, size.height)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(chartColor.copy(alpha = 0.28f), Color.Transparent)
                    )
                )
                drawPath(
                    path = linePath,
                    color = chartColor,
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            Text(
                text = "${snapshot.source} • Offline cached",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.market_no_cache_hint, selectedSymbol),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { onSyncSymbol(selectedSymbol) }, enabled = !isSyncing) {
                    Text(stringResource(R.string.sync_offline_btn))
                }
            }
        }
    }
}

@Composable
fun PhotoFrameWidgetContent(
    configJson: String,
    isSyncing: Boolean,
    onRefreshPhoto: () -> Unit
) {
    val context = LocalContext.current
    val token = remember(configJson) {
        runCatching { JSONObject(configJson).optLong("updatedAt", 0L) }.getOrDefault(0L)
    }
    val bitmap by produceState<Bitmap?>(initialValue = null, token) {
        value = withContext(Dispatchers.IO) {
            val f = HomeWidgetDataManager.getLocalFile(context, HomeWidgetDataManager.PHOTO_WIDGET_FILENAME)
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.PhotoLibrary, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Text(
                    text = stringResource(R.string.widget_photo_title),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = onRefreshPhoto,
                enabled = !isSyncing,
                modifier = Modifier.size(28.dp).testTag("photo_widget_refresh_btn")
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Refresh, stringResource(R.string.refresh_photo_cd), modifier = Modifier.size(16.dp))
                }
            }
        }

        if (bitmap != null) {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = stringResource(R.string.widget_photo_title),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(enabled = !isSyncing, onClick = onRefreshPhoto),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.photo_download_prompt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun rememberOfflineWallpaperBitmap(wallpaperPath: String): Bitmap? {
    val cleanPath = remember(wallpaperPath) { wallpaperPath.substringBefore("?") }
    val bmp by produceState<Bitmap?>(initialValue = null, wallpaperPath) {
        value = withContext(Dispatchers.IO) {
            if (cleanPath.isBlank()) null
            else {
                val f = File(cleanPath)
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
            }
        }
    }
    return bmp
}
