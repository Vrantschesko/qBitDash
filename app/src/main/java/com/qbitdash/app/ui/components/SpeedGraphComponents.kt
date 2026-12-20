package com.qbitdash.app.ui.components

import android.content.res.Configuration
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.qbitdash.app.data.AppSettings
import com.qbitdash.app.data.GraphColorPalette
import com.qbitdash.app.data.GraphLineThickness
import com.qbitdash.app.data.ThemeMode
import com.qbitdash.app.model.SpeedSample
import com.qbitdash.app.util.FormatUtils

/**
 * Resolves easy-to-distinguish Download (first) and Upload (second) colors for both
 * speed readouts and live graphs across light and dark Android themes.
 */
@Composable
fun resolveSpeedColors(settings: AppSettings): Pair<Color, Color> {
    val isDark = when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    return when (settings.graphColorPalette) {
        GraphColorPalette.CYAN_AMBER -> if (isDark) {
            Color(0xFF38BDF8) to Color(0xFFFB923C) // Electric Sky Blue DL vs Vivid Orange UL
        } else {
            Color(0xFF0284C7) to Color(0xFFEA580C)
        }
        GraphColorPalette.CYAN_EMERALD -> if (isDark) {
            Color(0xFF38BDF8) to Color(0xFF34D399) // Sky Blue DL vs Bright Emerald UL
        } else {
            Color(0xFF0284C7) to Color(0xFF059669)
        }
        GraphColorPalette.BLUE_MAGENTA -> if (isDark) {
            Color(0xFF60A5FA) to Color(0xFFF472B6) // Electric Blue DL vs Vivid Pink/Magenta UL
        } else {
            Color(0xFF2563EB) to Color(0xFFDB2777)
        }
        GraphColorPalette.MATERIAL_YOU -> {
            MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.tertiary
        }
        GraphColorPalette.CUSTOM -> {
            Color(settings.customDlColorArgb) to Color(settings.customUlColorArgb)
        }
    }
}

private val TICK_FRACTIONS_5 = floatArrayOf(1f, 0.75f, 0.5f, 0.25f, 0f)
private val TICK_FRACTIONS_3 = floatArrayOf(1f, 0.5f, 0f)
private val X_GRID_FRACTIONS = floatArrayOf(0.25f, 0.5f, 0.75f)
private val GRID_DASH_EFFECT = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

private data class GraphWindowMetrics(
    val visibleSamples: List<SpeedSample>,
    val peakUp: Long,
    val peakDl: Long,
    val avgUp: Long,
    val avgDl: Long,
    val currentUp: Long,
    val currentDl: Long
)

private fun computeGraphWindowMetrics(samples: List<SpeedSample>, historySize: Int): GraphWindowMetrics {
    if (samples.isEmpty()) {
        return GraphWindowMetrics(emptyList(), 0L, 0L, 0L, 0L, 0L, 0L)
    }
    val window = historySize.coerceIn(20, 300)
    val startIdx = (samples.size - window).coerceAtLeast(0)
    val slice = if (startIdx == 0) samples else samples.subList(startIdx, samples.size)
    var peakUp = 0L
    var peakDl = 0L
    var sumUp = 0L
    var sumDl = 0L
    val count = slice.size
    for (i in 0 until count) {
        val s = slice[i]
        if (s.upSpeed > peakUp) peakUp = s.upSpeed
        if (s.dlSpeed > peakDl) peakDl = s.dlSpeed
        sumUp += s.upSpeed
        sumDl += s.dlSpeed
    }
    val last = slice[count - 1]
    return GraphWindowMetrics(
        visibleSamples = slice,
        peakUp = peakUp,
        peakDl = peakDl,
        avgUp = sumUp / count,
        avgDl = sumDl / count,
        currentUp = last.upSpeed,
        currentDl = last.dlSpeed
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InteractiveSpeedGraph(
    samples: List<SpeedSample>,
    settings: AppSettings,
    height: Dp = settings.graphHeightDp.dp,
    fillMaxHeight: Boolean = false,
    showExpandHint: Boolean = true,
    onExpandClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val (dlColor, ulColor) = resolveSpeedColors(settings)
    val metrics = remember(samples, settings.speedGraphHistorySize) {
        computeGraphWindowMetrics(samples, settings.speedGraphHistorySize)
    }
    val visibleSamples = metrics.visibleSamples
    val peakUp = metrics.peakUp
    val peakDl = metrics.peakDl
    val avgUp = metrics.avgUp
    val avgDl = metrics.avgDl
    val rawMaxSpeed = maxOf(
        if (settings.graphShowDownloadLine) peakDl else 0L,
        if (settings.graphShowUploadLine) peakUp else 0L
    ).coerceAtLeast(1024L)
    val maxSpeed = remember(rawMaxSpeed, settings.graphShowYAxisScale, settings.useBinaryUnits, settings.showSpeedInBits) {
        if (settings.graphShowYAxisScale) {
            computeNiceScaleMax(rawMaxSpeed, settings.useBinaryUnits, settings.showSpeedInBits)
        } else {
            rawMaxSpeed
        }
    }
    val useFiveTicks = fillMaxHeight || height >= 110.dp
    val tickFractions = if (useFiveTicks) TICK_FRACTIONS_5 else TICK_FRACTIONS_3

    val ulLinePath = remember { Path() }
    val ulFillPath = remember { Path() }
    val dlLinePath = remember { Path() }
    val dlFillPath = remember { Path() }
    val lineStroke = remember(settings.graphLineThickness) {
        Stroke(
            width = settings.graphLineThickness.strokePx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    }

    val gridColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (onExpandClick != null) Modifier.clickable(onClick = onExpandClick) else Modifier
            )
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.35f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (settings.graphShowLegend || settings.graphShowPeakStat || settings.graphShowAvgStat || showExpandHint) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (settings.graphShowLegend) {
                        if (settings.graphShowUploadLine) {
                            LegendDot(color = ulColor, label = "UL")
                        }
                        if (settings.graphShowDownloadLine) {
                            LegendDot(color = dlColor, label = "DL")
                        }
                    }
                    if (settings.graphShowPeakStat && visibleSamples.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Peak",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (settings.graphShowUploadLine) {
                                Text(
                                    text = "↑ ${FormatUtils.formatSpeed(peakUp, settings.useBinaryUnits, settings.showSpeedInBits)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ulColor
                                )
                            }
                            if (settings.graphShowDownloadLine) {
                                Text(
                                    text = "↓ ${FormatUtils.formatSpeed(peakDl, settings.useBinaryUnits, settings.showSpeedInBits)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = dlColor
                                )
                            }
                        }
                    }
                    if (settings.graphShowAvgStat && visibleSamples.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Avg",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (settings.graphShowUploadLine) {
                                Text(
                                    text = "↑ ${FormatUtils.formatSpeed(avgUp, settings.useBinaryUnits, settings.showSpeedInBits)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ulColor
                                )
                            }
                            if (settings.graphShowDownloadLine) {
                                Text(
                                    text = "↓ ${FormatUtils.formatSpeed(avgDl, settings.useBinaryUnits, settings.showSpeedInBits)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = dlColor
                                )
                            }
                        }
                    }
                }
                if (showExpandHint && onExpandClick != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(start = 6.dp)
                    ) {
                        Text(
                            text = "${visibleSamples.size}/${settings.speedGraphHistorySize}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = Icons.Default.OpenInFull,
                            contentDescription = "Expand graph",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (fillMaxHeight) Modifier.weight(1f) else Modifier.height(height)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (settings.graphShowYAxisScale) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(end = 6.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    for (i in tickFractions.indices) {
                        val frac = tickFractions[i]
                        val tickBytes = (maxSpeed * frac).toLong()
                        Text(
                            text = formatScaleTick(tickBytes, maxSpeed, settings.useBinaryUnits, settings.showSpeedInBits),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                val dotHaloColor = MaterialTheme.colorScheme.surface

                Canvas(modifier = Modifier.matchParentSize()) {
                    val w = size.width
                    val h = size.height
                    val topPad = 4f
                    val bottomPad = 4f
                    val rightPad = if (settings.graphShowLatestCallout) 5f else 0f
                    val plotW = (w - rightPad).coerceAtLeast(4f)
                    val usableH = (h - topPad - bottomPad).coerceAtLeast(4f)

                    if (settings.graphShowGridAndScale || settings.graphShowYAxisScale) {
                        for (i in tickFractions.indices) {
                            val frac = tickFractions[i]
                            val y = topPad + usableH * (1f - frac)
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, y),
                                end = Offset(plotW, y),
                                strokeWidth = 1.2f,
                                pathEffect = if (frac == 0f) null else GRID_DASH_EFFECT
                            )
                        }
                        if (settings.graphShowYAxisScale) {
                            val vGridColor = gridColor.copy(alpha = 0.14f)
                            for (i in X_GRID_FRACTIONS.indices) {
                                val x = plotW * X_GRID_FRACTIONS[i]
                                drawLine(
                                    color = vGridColor,
                                    start = Offset(x, topPad),
                                    end = Offset(x, topPad + usableH),
                                    strokeWidth = 1f,
                                    pathEffect = GRID_DASH_EFFECT
                                )
                            }
                        }
                    }

                    val count = visibleSamples.size
                    if (count < 2) return@Canvas

                    val stepX = plotW / (count - 1).coerceAtLeast(1)
                    val maxF = maxSpeed.toFloat()
                    val smooth = settings.graphSmoothCurves && count >= 3

                    fun drawSeries(
                        isUpload: Boolean,
                        linePath: Path,
                        fillPath: Path,
                        color: Color
                    ) {
                        linePath.rewind()
                        var prevX = 0f
                        var prevY = 0f
                        var firstX = 0f
                        for (i in 0 until count) {
                            val sample = visibleSamples[i]
                            val rawVal = if (isUpload) sample.upSpeed else sample.dlSpeed
                            val x = i * stepX
                            val ratio = (rawVal.toFloat() / maxF).coerceIn(0f, 1f)
                            val y = topPad + usableH * (1f - ratio)
                            if (i == 0) {
                                firstX = x
                                linePath.moveTo(x, y)
                            } else if (!smooth) {
                                linePath.lineTo(x, y)
                            } else {
                                val midX = (prevX + x) * 0.5f
                                linePath.cubicTo(midX, prevY, midX, y, x, y)
                            }
                            prevX = x
                            prevY = y
                        }

                        if (settings.graphFillArea) {
                            fillPath.rewind()
                            fillPath.addPath(linePath)
                            fillPath.lineTo(prevX, topPad + usableH)
                            fillPath.lineTo(firstX, topPad + usableH)
                            fillPath.close()
                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0.02f)),
                                    startY = topPad,
                                    endY = topPad + usableH
                                )
                            )
                        }
                        drawPath(
                            path = linePath,
                            color = color,
                            style = lineStroke
                        )
                        if (settings.graphShowLatestCallout) {
                            val newest = Offset(prevX, prevY)
                            drawCircle(color = dotHaloColor, radius = 6.5f, center = newest)
                            drawCircle(color = color, radius = 4.2f, center = newest)
                        }
                    }

                    if (settings.graphShowUploadLine) {
                        drawSeries(true, ulLinePath, ulFillPath, ulColor)
                    }
                    if (settings.graphShowDownloadLine) {
                        drawSeries(false, dlLinePath, dlFillPath, dlColor)
                    }
                }

                if (visibleSamples.size < 2) {
                    Text(
                        text = "Collecting live speed samples…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            // Dedicated right-hand stock-ticker gutter for latest speed callout pills so they NEVER cover the plotted lines!
            if (settings.graphShowLatestCallout && visibleSamples.size >= 2) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(start = 6.dp)
                ) {
                    val plotHeightDp = maxHeight
                    val latest = visibleSamples.last()
                    val badgeH = 18.dp
                    val maxY = (plotHeightDp - badgeH).coerceAtLeast(0.dp)
                    val maxF = maxSpeed.toFloat()

                    fun rawYFor(speed: Long): Dp {
                        val ratio = (speed.toFloat() / maxF).coerceIn(0f, 1f)
                        return (plotHeightDp * (1f - ratio) - badgeH / 2f).coerceIn(0.dp, maxY)
                    }

                    var ulY = rawYFor(latest.upSpeed)
                    var dlY = rawYFor(latest.dlSpeed)

                    // De-overlap when both UL and DL badges are shown close together
                    if (settings.graphShowUploadLine && settings.graphShowDownloadLine) {
                        val minGap = badgeH + 2.dp
                        if (kotlin.math.abs((ulY - dlY).value) < minGap.value) {
                            if (latest.upSpeed >= latest.dlSpeed) {
                                ulY = (dlY - minGap).coerceIn(0.dp, maxY)
                                if ((dlY - ulY) < minGap) {
                                    dlY = (ulY + minGap).coerceIn(0.dp, maxY)
                                }
                            } else {
                                dlY = (ulY - minGap).coerceIn(0.dp, maxY)
                                if ((ulY - dlY) < minGap) {
                                    ulY = (dlY + minGap).coerceIn(0.dp, maxY)
                                }
                            }
                        }
                    }

                    if (settings.graphShowUploadLine) {
                        LatestSpeedCalloutBadge(
                            text = "↑ ${FormatUtils.formatSpeed(latest.upSpeed, settings.useBinaryUnits, settings.showSpeedInBits)}",
                            bgColor = ulColor,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .offset(y = ulY)
                        )
                    }
                    if (settings.graphShowDownloadLine) {
                        LatestSpeedCalloutBadge(
                            text = "↓ ${FormatUtils.formatSpeed(latest.dlSpeed, settings.useBinaryUnits, settings.showSpeedInBits)}",
                            bgColor = dlColor,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .offset(y = dlY)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LatestSpeedCalloutBadge(
    text: String,
    bgColor: Color,
    modifier: Modifier = Modifier
) {
    val contentColor = if (bgColor.luminance() > 0.45f) Color(0xFF0A0E14) else Color.White
    Surface(
        color = bgColor.copy(alpha = 0.94f),
        shape = RoundedCornerShape(4.dp),
        shadowElevation = 2.dp,
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
            fontWeight = FontWeight.Bold,
            color = contentColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = color
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExpandedSpeedGraphSheet(
    title: String,
    samples: List<SpeedSample>,
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val (dlColor, ulColor) = resolveSpeedColors(settings)
    val metrics = remember(samples, settings.speedGraphHistorySize) {
        computeGraphWindowMetrics(samples, settings.speedGraphHistorySize)
    }
    val windowSamples = metrics.visibleSamples

    val currentDl = metrics.currentDl
    val currentUp = metrics.currentUp
    val peakDl = metrics.peakDl
    val peakUp = metrics.peakUp
    val avgDl = metrics.avgDl
    val avgUp = metrics.avgUp

    if (isLandscape) {
        // Capture the Activity's real WindowInsets BEFORE opening the Dialog, because Samsung One UI /
        // Android 15 Dialog windows often drop bottom navigation/taskbar insets!
        val layoutDir = LocalLayoutDirection.current
        val hostSafeInsets = WindowInsets.safeDrawing.asPaddingValues()
        val safeTop = maxOf(hostSafeInsets.calculateTopPadding(), 24.dp)
        val safeBottom = maxOf(hostSafeInsets.calculateBottomPadding(), 24.dp) + 12.dp
        val safeStart = hostSafeInsets.calculateStartPadding(layoutDir) + 12.dp
        val safeEnd = hostSafeInsets.calculateEndPadding(layoutDir) + 12.dp

        // True Fullscreen Landscape Mode with all settings tucked cleanly in top-right overflow menu!
        var overflowOpen by remember { mutableStateOf(false) }
        var showFullGraphOptionsDialog by remember { mutableStateOf(false) }

        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect {
                dialogWindow?.let { w ->
                    w.setLayout(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT
                    )
                    w.setDimAmount(0f)
                    WindowCompat.setDecorFitsSystemWindows(w, false)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val lp = w.attributes
                        lp.layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                        w.attributes = lp
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = safeStart,
                            end = safeEnd,
                            top = safeTop,
                            bottom = safeBottom
                        ),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Compact Fullscreen Landscape Top HUD
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Text(
                                text = "↑ ${FormatUtils.formatSpeed(currentUp, settings)}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = ulColor,
                                maxLines = 1
                            )
                            Text(
                                text = "↓ ${FormatUtils.formatSpeed(currentDl, settings)}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = dlColor,
                                maxLines = 1
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box {
                                IconButton(onClick = { overflowOpen = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Graph settings")
                                }
                                DropdownMenu(
                                    expanded = overflowOpen,
                                    onDismissRequest = { overflowOpen = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Length, Colors & Thickness…") },
                                        leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null) },
                                        onClick = {
                                            overflowOpen = false
                                            showFullGraphOptionsDialog = true
                                        }
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text((if (settings.graphFillArea) "✓ " else "   ") + "Area Fill") },
                                        onClick = { onUpdateSettings { it.copy(graphFillArea = !it.graphFillArea) } }
                                    )
                                    DropdownMenuItem(
                                        text = { Text((if (settings.graphSmoothCurves) "✓ " else "   ") + "Smooth Curves") },
                                        onClick = { onUpdateSettings { it.copy(graphSmoothCurves = !it.graphSmoothCurves) } }
                                    )
                                    DropdownMenuItem(
                                        text = { Text((if (settings.graphShowGridAndScale) "✓ " else "   ") + "Grid Lines") },
                                        onClick = { onUpdateSettings { it.copy(graphShowGridAndScale = !it.graphShowGridAndScale) } }
                                    )
                                    DropdownMenuItem(
                                        text = { Text((if (settings.graphShowPeakStat) "✓ " else "   ") + "Peak Speed") },
                                        onClick = { onUpdateSettings { it.copy(graphShowPeakStat = !it.graphShowPeakStat) } }
                                    )
                                    DropdownMenuItem(
                                        text = { Text((if (settings.graphShowAvgStat) "✓ " else "   ") + "Average Speed") },
                                        onClick = { onUpdateSettings { it.copy(graphShowAvgStat = !it.graphShowAvgStat) } }
                                    )
                                    DropdownMenuItem(
                                        text = { Text((if (settings.graphShowYAxisScale) "✓ " else "   ") + "Y-Axis Scale") },
                                        onClick = { onUpdateSettings { it.copy(graphShowYAxisScale = !it.graphShowYAxisScale) } }
                                    )
                                    DropdownMenuItem(
                                        text = { Text((if (settings.graphShowLatestCallout) "✓ " else "   ") + "Latest Speed Badges") },
                                        onClick = { onUpdateSettings { it.copy(graphShowLatestCallout = !it.graphShowLatestCallout) } }
                                    )
                                    DropdownMenuItem(
                                        text = { Text((if (settings.graphShowLegend) "✓ " else "   ") + "Legend") },
                                        onClick = { onUpdateSettings { it.copy(graphShowLegend = !it.graphShowLegend) } }
                                    )
                                    DropdownMenuItem(
                                        text = { Text((if (settings.graphShowUploadLine) "✓ " else "   ") + "Upload Line") },
                                        onClick = { onUpdateSettings { it.copy(graphShowUploadLine = !it.graphShowUploadLine) } }
                                    )
                                    DropdownMenuItem(
                                        text = { Text((if (settings.graphShowDownloadLine) "✓ " else "   ") + "Download Line") },
                                        onClick = { onUpdateSettings { it.copy(graphShowDownloadLine = !it.graphShowDownloadLine) } }
                                    )
                                }
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Default.Close, contentDescription = "Exit fullscreen graph")
                            }
                        }
                    }

                    // Full-height Landscape Graph filling the rest of the display!
                    InteractiveSpeedGraph(
                        samples = windowSamples,
                        settings = settings,
                        fillMaxHeight = true,
                        showExpandHint = false,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }
        }

        if (showFullGraphOptionsDialog) {
            AlertDialog(
                onDismissRequest = { showFullGraphOptionsDialog = false },
                title = { Text("Graph Settings") },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GraphSettingsControlsContent(
                            settings = settings,
                            onUpdateSettings = onUpdateSettings
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showFullGraphOptionsDialog = false }) { Text("Done") }
                }
            )
        }
        return
    }

    // Portrait Mode: ModalBottomSheet with Collapsible Graph Settings!
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var graphSettingsExpanded by rememberSaveable { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${windowSamples.size} of ${settings.speedGraphHistorySize} samples • Rotate sideways for fullscreen",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close expanded graph")
                }
            }

            // Large 220dp Expanded Graph
            InteractiveSpeedGraph(
                samples = windowSamples,
                settings = settings,
                height = 220.dp,
                showExpandHint = false
            )

            // Current / Peak / Avg Stats
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("UPLOAD", style = MaterialTheme.typography.labelSmall, color = ulColor, fontWeight = FontWeight.Bold)
                            Text("Now: ${FormatUtils.formatSpeed(currentUp, settings)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = ulColor)
                            Text("Peak: ${FormatUtils.formatSpeed(peakUp, settings.useBinaryUnits, settings.showSpeedInBits)}", style = MaterialTheme.typography.labelSmall)
                            Text("Avg: ${FormatUtils.formatSpeed(avgUp, settings.useBinaryUnits, settings.showSpeedInBits)}", style = MaterialTheme.typography.labelSmall)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("DOWNLOAD", style = MaterialTheme.typography.labelSmall, color = dlColor, fontWeight = FontWeight.Bold)
                            Text("Now: ${FormatUtils.formatSpeed(currentDl, settings)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = dlColor)
                            Text("Peak: ${FormatUtils.formatSpeed(peakDl, settings.useBinaryUnits, settings.showSpeedInBits)}", style = MaterialTheme.typography.labelSmall)
                            Text("Avg: ${FormatUtils.formatSpeed(avgDl, settings.useBinaryUnits, settings.showSpeedInBits)}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // Collapsible Graph Settings Card
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { graphSettingsExpanded = !graphSettingsExpanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("Graph Settings", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "${settings.speedGraphHistorySize} pts • ${settings.graphColorPalette.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = { graphSettingsExpanded = !graphSettingsExpanded }) {
                            Icon(
                                imageVector = if (graphSettingsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (graphSettingsExpanded) "Collapse settings" else "Expand settings"
                            )
                        }
                    }

                    AnimatedVisibility(visible = graphSettingsExpanded) {
                        Column(
                            modifier = Modifier.padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HorizontalDivider()
                            GraphSettingsControlsContent(
                                settings = settings,
                                onUpdateSettings = onUpdateSettings
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GraphSettingsControlsContent(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    // Graph Length (History Window) Selector
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Graph Length (History Samples)", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(20, 40, 60, 120, 180, 300).forEach { count ->
                FilterChip(
                    selected = settings.speedGraphHistorySize == count,
                    onClick = { onUpdateSettings { it.copy(speedGraphHistorySize = count) } },
                    label = { Text("$count pts") }
                )
            }
        }
    }

    // Color Palette Selector
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Download & Upload Color Palette", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            GraphColorPalette.entries.forEach { pal ->
                FilterChip(
                    selected = settings.graphColorPalette == pal,
                    onClick = { onUpdateSettings { it.copy(graphColorPalette = pal) } },
                    label = { Text(pal.label) }
                )
            }
        }
        if (settings.graphColorPalette == GraphColorPalette.CUSTOM) {
            CustomSpeedColorPickerSection(
                settings = settings,
                onUpdateSettings = onUpdateSettings
            )
        }
    }

    // Display Toggles
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Graph Options", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilterChip(
                selected = settings.graphFillArea,
                onClick = { onUpdateSettings { it.copy(graphFillArea = !it.graphFillArea) } },
                label = { Text("Area Fill") }
            )
            FilterChip(
                selected = settings.graphSmoothCurves,
                onClick = { onUpdateSettings { it.copy(graphSmoothCurves = !it.graphSmoothCurves) } },
                label = { Text("Smooth Curves") }
            )
            FilterChip(
                selected = settings.graphShowGridAndScale,
                onClick = { onUpdateSettings { it.copy(graphShowGridAndScale = !it.graphShowGridAndScale) } },
                label = { Text("Grid Lines") }
            )
            FilterChip(
                selected = settings.graphShowPeakStat,
                onClick = { onUpdateSettings { it.copy(graphShowPeakStat = !it.graphShowPeakStat) } },
                label = { Text("Peak Speed") }
            )
            FilterChip(
                selected = settings.graphShowAvgStat,
                onClick = { onUpdateSettings { it.copy(graphShowAvgStat = !it.graphShowAvgStat) } },
                label = { Text("Average Speed") }
            )
            FilterChip(
                selected = settings.graphShowYAxisScale,
                onClick = { onUpdateSettings { it.copy(graphShowYAxisScale = !it.graphShowYAxisScale) } },
                label = { Text("Y-Axis Scale") }
            )
            FilterChip(
                selected = settings.graphShowLatestCallout,
                onClick = { onUpdateSettings { it.copy(graphShowLatestCallout = !it.graphShowLatestCallout) } },
                label = { Text("Latest Speed Badges") }
            )
            FilterChip(
                selected = settings.graphShowLegend,
                onClick = { onUpdateSettings { it.copy(graphShowLegend = !it.graphShowLegend) } },
                label = { Text("Legend") }
            )
            FilterChip(
                selected = settings.graphShowUploadLine,
                onClick = { onUpdateSettings { it.copy(graphShowUploadLine = !it.graphShowUploadLine) } },
                label = { Text("Upload Line") }
            )
            FilterChip(
                selected = settings.graphShowDownloadLine,
                onClick = { onUpdateSettings { it.copy(graphShowDownloadLine = !it.graphShowDownloadLine) } },
                label = { Text("Download Line") }
            )
        }
    }

    // Line Thickness & Inline Card Graph Height
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Line Thickness", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GraphLineThickness.entries.forEach { th ->
                FilterChip(
                    selected = settings.graphLineThickness == th,
                    onClick = { onUpdateSettings { it.copy(graphLineThickness = th) } },
                    label = { Text(th.label) }
                )
            }
        }
        Text("Inline Card Graph Height: ${settings.graphHeightDp}dp", style = MaterialTheme.typography.bodyMedium)
        Slider(
            value = settings.graphHeightDp.toFloat(),
            onValueChange = { v -> onUpdateSettings { it.copy(graphHeightDp = v.toInt()) } },
            valueRange = 44f..150f
        )
    }
}

private val CUSTOM_SPEED_COLOR_SWATCHES = listOf(
    0xFF38BDF8L, // Sky Blue
    0xFF34D399L, // Emerald
    0xFFFB923CL, // Vivid Orange
    0xFFF472B6L, // Pink / Magenta
    0xFF60A5FAL, // Electric Blue
    0xFFA78BFAL, // Purple / Violet
    0xFF22D3EEL, // Cyan
    0xFFA3E635L, // Lime
    0xFFFACC15L, // Gold / Yellow
    0xFFF87171L, // Coral Red
    0xFF2DD4BFL, // Teal
    0xFFE2E8F0L  // Silver / Ice
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomSpeedColorPickerSection(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SingleColorSwatchPicker(
            label = "Upload Color (↑)",
            selectedArgb = settings.customUlColorArgb,
            onSelectArgb = { argb -> onUpdateSettings { it.copy(customUlColorArgb = argb) } }
        )
        SingleColorSwatchPicker(
            label = "Download Color (↓)",
            selectedArgb = settings.customDlColorArgb,
            onSelectArgb = { argb -> onUpdateSettings { it.copy(customDlColorArgb = argb) } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SingleColorSwatchPicker(
    label: String,
    selectedArgb: Long,
    onSelectArgb: (Long) -> Unit
) {
    var hexText by remember(selectedArgb) {
        mutableStateOf(String.format("#%06X", (selectedArgb and 0xFFFFFFL).toInt()))
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(Color(selectedArgb))
                )
                Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
            OutlinedTextField(
                value = hexText,
                onValueChange = { raw ->
                    val cleaned = raw.uppercase().take(7)
                    hexText = cleaned
                    val digits = cleaned.removePrefix("#")
                    if (digits.length == 6 && digits.all { it in "0123456789ABCDEF" }) {
                        val parsed = (0xFF000000L or digits.toLong(16))
                        onSelectArgb(parsed)
                    }
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.labelSmall,
                placeholder = { Text("#34D399", style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.width(104.dp)
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CUSTOM_SPEED_COLOR_SWATCHES.forEach { argb ->
                val swatchColor = Color(argb)
                val isSelected = (selectedArgb and 0xFFFFFFL) == (argb and 0xFFFFFFL)
                val checkTint = if (swatchColor.luminance() > 0.45f) Color(0xFF0A0E14) else Color.White
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .then(
                            if (isSelected) {
                                Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            } else {
                                Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                            }
                        )
                        .clickable { onSelectArgb(argb) },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selected",
                            tint = checkTint,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun computeNiceScaleMax(rawMaxBytesPerSec: Long, useBinary: Boolean, showInBits: Boolean): Long {
    val base = if (showInBits || !useBinary) 1000.0 else 1024.0
    val rawValue = if (showInBits) rawMaxBytesPerSec * 8.0 else rawMaxBytesPerSec.toDouble()
    var unitFactor = 1.0
    var scaled = rawValue
    var exp = 0
    while (scaled >= base && exp < 3) {
        scaled /= base
        unitFactor *= base
        exp++
    }
    val niceSteps = doubleArrayOf(
        1.0, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 10.0,
        12.0, 14.0, 16.0, 18.0, 20.0, 24.0, 25.0, 30.0, 35.0, 40.0, 50.0,
        60.0, 70.0, 80.0, 100.0, 120.0, 150.0, 180.0, 200.0, 250.0, 300.0,
        400.0, 500.0, 600.0, 800.0, 1000.0
    )
    val chosen = niceSteps.firstOrNull { it >= scaled } ?: (kotlin.math.ceil(scaled / 100.0) * 100.0)
    val niceRaw = chosen * unitFactor
    val niceBytes = if (showInBits) niceRaw / 8.0 else niceRaw
    return niceBytes.toLong().coerceAtLeast(1024L)
}

private fun formatScaleTick(
    tickBytesPerSec: Long,
    scaleMaxBytesPerSec: Long,
    useBinary: Boolean,
    showInBits: Boolean
): String {
    val base = if (showInBits || !useBinary) 1000.0 else 1024.0
    val maxVal = if (showInBits) scaleMaxBytesPerSec * 8.0 else scaleMaxBytesPerSec.toDouble()
    val units = when {
        showInBits -> arrayOf("bps", "Kbps", "Mbps", "Gbps")
        useBinary -> arrayOf("B/s", "KiB/s", "MiB/s", "GiB/s")
        else -> arrayOf("B/s", "KB/s", "MB/s", "GB/s")
    }
    var unitFactor = 1.0
    var exp = 0
    var tmp = maxVal
    while (tmp >= base && exp < units.lastIndex) {
        tmp /= base
        unitFactor *= base
        exp++
    }
    val tickVal = (if (showInBits) tickBytesPerSec * 8.0 else tickBytesPerSec.toDouble()) / unitFactor
    val formatted = if (tickVal == 0.0 || tickVal < 10.0) {
        String.format("%.1f", tickVal)
    } else {
        String.format("%.0f", tickVal)
    }
    return "$formatted ${units[exp]}"
}
