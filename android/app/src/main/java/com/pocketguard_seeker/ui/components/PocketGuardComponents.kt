package com.pocketguard_seeker.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketguard_seeker.data.Formatters
import com.pocketguard_seeker.data.OhlcvCandle
import com.pocketguard_seeker.data.PocketGuardApi
import com.pocketguard_seeker.data.PocketGuardConstants
import com.pocketguard_seeker.data.RiskGrade
import com.pocketguard_seeker.ui.theme.MonoCodeStyle
import com.pocketguard_seeker.ui.theme.PgColors
import com.pocketguard_seeker.ui.theme.TabularNumberStyle
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val chartTimeFormatter = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneOffset.UTC)

/** Strong ease-out curve matching the design engineering motion spec. */
val PgEaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/** GPU-composited spring press scale without gesture competition or layout passes. */
@Composable
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    targetScale: Float = 0.97f,
    enabled: Boolean = true,
): Modifier {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed) targetScale else 1f,
        animationSpec = spring(stiffness = 600f, dampingRatio = 0.8f),
        label = "pg_press_scale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Interactive click modifier combining spring press scale and light haptic confirmation. */
@Composable
fun Modifier.pgClickable(
    enabled: Boolean = true,
    targetScale: Float = 0.97f,
    haptic: Boolean = true,
    onClick: () -> Unit,
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val hapticFeedback = LocalHapticFeedback.current
    return this
        .pressScale(interactionSource = interactionSource, targetScale = targetScale, enabled = enabled)
        .clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            enabled = enabled,
            onClick = {
                if (haptic) {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            },
        )
}

/** Smooth non-bouncy layout expansion capped at 200ms ease-out. */
fun Modifier.pgAnimateContentSize(): Modifier = this.animateContentSize(
    animationSpec = tween(durationMillis = 200, easing = PgEaseOut),
)

@Composable
fun PgSolidButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = PgColors.TextPrimary,
    contentColor: Color = PgColors.BgCanvas,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    Button(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        modifier = modifier.pressScale(interactionSource = interactionSource, targetScale = 0.97f, enabled = enabled),
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = PgColors.SurfaceElevated,
            disabledContentColor = PgColors.TextMuted,
        ),
        contentPadding = contentPadding,
        content = content,
    )
}

@Composable
fun PgOutlineButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    borderColor: Color = PgColors.Border,
    containerColor: Color = PgColors.SurfaceElevated,
    contentColor: Color = PgColors.TextPrimary,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    OutlinedButton(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        modifier = modifier.pressScale(interactionSource = interactionSource, targetScale = 0.97f, enabled = enabled),
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (enabled) borderColor else PgColors.Divider),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContentColor = PgColors.TextMuted,
        ),
        contentPadding = contentPadding,
        content = content,
    )
}

@Composable
fun SheetDragHandle(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(PgColors.BorderStrong),
        )
    }
}

@Composable
fun TokenAvatar(
    symbol: String,
    imageUrl: String?,
    isSeekerNative: Boolean = false,
    size: Dp = 36.dp,
) {
    var bmp by remember(imageUrl) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(imageUrl) {
        if (!imageUrl.isNullOrBlank()) {
            bmp = PocketGuardApi.fetchTokenBitmap(imageUrl)
        }
    }

    val image = bmp
    val borderColor = if (isSeekerNative) PgColors.BorderStrong else PgColors.Border
    val bgColor = PgColors.SurfaceElevated

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor)
            .border(1.dp, borderColor, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = symbol,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            val clean = symbol.filter { it.isLetterOrDigit() }.ifBlank { "T" }
            val display = if (clean.length <= 5) clean else clean.take(4)
            val fontSize = when {
                display.length <= 2 -> 11.5.sp
                display.length == 3 -> 10.sp
                display.length == 4 -> 9.sp
                else -> 8.sp
            }
            Text(
                text = display,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = fontSize,
                    letterSpacing = if (display.length >= 4) (-0.3).sp else 0.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isSeekerNative) PgColors.TextPrimary else PgColors.TextSecondary,
                ),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * 90/9/1 pool depth readout:
 * - Healthy / Unknown pools stay calm neutral gray so normal rows never emit colored noise.
 * - WATCH / DEGRADED (amber) and CRITICAL / THIN (red) surface immediately as subtle semantic pills.
 */
@Composable
fun PoolDepthBadge(
    score: Int,
    grade: RiskGrade,
    modifier: Modifier = Modifier,
) {
    when (grade) {
        RiskGrade.SAFE -> {
            Text(
                text = "$score · Healthy",
                modifier = modifier,
                style = TabularNumberStyle.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = PgColors.TextSecondary,
                ),
                maxLines = 1,
                softWrap = false,
            )
        }
        RiskGrade.UNKNOWN -> {
            Text(
                text = if (score <= 0) "-- · Unrated" else "$score · Unrated",
                modifier = modifier,
                style = TabularNumberStyle.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = PgColors.TextMuted,
                ),
                maxLines = 1,
                softWrap = false,
            )
        }
        else -> {
            val fg = PgColors.forGrade(grade)
            val bg = PgColors.bgForGrade(grade)
            val tier = when (grade) {
                RiskGrade.WATCH -> "Watch"
                RiskGrade.DEGRADED -> "Degraded"
                RiskGrade.CRITICAL -> "Thin"
                RiskGrade.ALERT_ACTIVE -> "Alert"
                RiskGrade.SAFE -> "Healthy"
                RiskGrade.UNKNOWN -> "Unrated"
            }
            Surface(
                modifier = modifier,
                color = bg,
                shape = RoundedCornerShape(5.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(fg),
                    )
                    Text(
                        text = "$score · $tier",
                        style = TabularNumberStyle.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = fg,
                        ),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
fun StatusTag(
    label: String,
    color: Color,
    background: Color = color.copy(alpha = 0.11f),
    bordered: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = background,
        shape = RoundedCornerShape(5.dp),
        border = if (bordered) BorderStroke(1.dp, color.copy(alpha = 0.24f)) else null,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = MonoCodeStyle.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = color,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun NeutralTag(
    label: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = PgColors.SurfaceElevated,
        shape = RoundedCornerShape(5.dp),
        border = BorderStroke(1.dp, PgColors.Border),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = MonoCodeStyle.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = PgColors.TextSecondary,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun RiskScoreRing(
    score: Int,
    grade: RiskGrade,
    size: Dp = 84.dp,
) {
    val color = when (grade) {
        RiskGrade.SAFE -> PgColors.SeekerMint
        else -> PgColors.forGrade(grade)
    }
    val isUnknown = grade == RiskGrade.UNKNOWN && score <= 0
    var played by remember(score, grade) { mutableStateOf(false) }
    LaunchedEffect(score, grade) { played = true }

    val targetSweep = if (isUnknown) 0f else (score.coerceIn(0, 100) / 100f) * 270f
    val animatedSweep by animateFloatAsState(
        targetValue = if (played) targetSweep else 0f,
        animationSpec = tween(durationMillis = 260, easing = PgEaseOut),
        label = "risk_ring_sweep",
    )

    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(5.dp)) {
            val stroke = Stroke(width = 6.5.dp.toPx(), cap = StrokeCap.Round)
            val arcSize = Size(this.size.width, this.size.height)
            drawArc(
                color = PgColors.Border,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                style = stroke,
                size = arcSize,
            )
            if (animatedSweep > 0.5f) {
                drawArc(
                    color = color,
                    startAngle = 135f,
                    sweepAngle = animatedSweep,
                    useCenter = false,
                    style = stroke,
                    size = arcSize,
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (isUnknown) "--" else "$score",
                style = TabularNumberStyle.copy(
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    color = PgColors.TextPrimary,
                ),
            )
            Text(
                text = grade.name,
                style = MonoCodeStyle.copy(
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = color,
                ),
            )
        }
    }
}

@Composable
fun OhlcvChartCanvas(
    candles: List<OhlcvCandle>,
    modifier: Modifier = Modifier,
) {
    if (candles.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(140.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(PgColors.Surface)
                .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Waiting for 5m OHLCV candles…",
                style = MaterialTheme.typography.bodySmall,
                color = PgColors.TextMuted,
            )
        }
        return
    }

    val closes = remember(candles) { candles.map { it.close } }
    val minPrice = remember(candles) { candles.minOf { it.low }.coerceAtMost(closes.min()) }
    val maxPrice = remember(candles) { candles.maxOf { it.high }.coerceAtLeast(closes.max()) }
    val firstPrice = closes.first()
    val lastPrice = closes.last()
    val periodPct = if (firstPrice > 0.0) ((lastPrice - firstPrice) / firstPrice) * 100.0 else 0.0
    val isUp = lastPrice >= firstPrice
    val strokeColor = if (isUp) PgColors.SafeGreen else PgColors.CriticalRed

    var scrubbedIdx by remember(candles) { mutableStateOf<Int?>(null) }
    val activeCandle = scrubbedIdx?.let { candles.getOrNull(it) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(PgColors.Surface)
            .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp))
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (activeCandle != null) {
                val ts = if (activeCandle.timestamp > 0L) {
                    val sec = if (activeCandle.timestamp > 10_000_000_000L) activeCandle.timestamp / 1000L else activeCandle.timestamp
                    chartTimeFormatter.format(Instant.ofEpochSecond(sec)) + " UTC"
                } else {
                    "Candle #${(scrubbedIdx ?: 0) + 1}"
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = Formatters.formatPrice(activeCandle.close),
                        style = TabularNumberStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PgColors.TextPrimary),
                    )
                    Text(
                        text = ts,
                        style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextSecondary),
                    )
                }
                Text(
                    text = "Vol ${Formatters.formatCompactUsd(activeCandle.volumeUsd)}",
                    style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextSecondary),
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "5m Price",
                        style = MaterialTheme.typography.labelMedium.copy(color = PgColors.TextMuted),
                    )
                    Text(
                        text = Formatters.formatPct(periodPct),
                        style = TabularNumberStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = strokeColor),
                    )
                }
                Text(
                    text = "H ${Formatters.formatPrice(maxPrice)} · L ${Formatters.formatPrice(minPrice)}",
                    style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .pointerInput(candles) {
                    detectTapGestures(
                        onPress = { offset ->
                            val pad = 7.dp.toPx()
                            val usableW = (size.width - pad * 2f).coerceAtLeast(1f)
                            val frac = ((offset.x - pad) / usableW).coerceIn(0f, 1f)
                            scrubbedIdx = (frac * (candles.size - 1)).roundToInt().coerceIn(0, candles.lastIndex)
                            tryAwaitRelease()
                            scrubbedIdx = null
                        }
                    )
                }
                .pointerInput(candles) {
                    detectHorizontalDragGestures(
                        onDragEnd = { scrubbedIdx = null },
                        onDragCancel = { scrubbedIdx = null },
                        onHorizontalDrag = { change, _ ->
                            val pad = 7.dp.toPx()
                            val usableW = (size.width - pad * 2f).coerceAtLeast(1f)
                            val frac = ((change.position.x - pad) / usableW).coerceIn(0f, 1f)
                            scrubbedIdx = (frac * (candles.size - 1)).roundToInt().coerceIn(0, candles.lastIndex)
                        },
                    )
                },
        ) {
            val padH = 7.dp.toPx()
            val padV = 6.dp.toPx()
            val plotW = (size.width - padH * 2f).coerceAtLeast(1f)
            val plotH = (size.height - padV * 2f).coerceAtLeast(1f)
            val h = size.height
            val range = (maxPrice - minPrice).takeIf { it > 0.0 } ?: (maxPrice * 0.01).coerceAtLeast(1e-9)

            fun yFor(price: Double): Float {
                val norm = ((price - minPrice) / range).toFloat().coerceIn(0f, 1f)
                return padV + (1f - norm) * plotH
            }

            for (i in 0..3) {
                val y = padV + (plotH / 3f) * i
                drawLine(
                    color = PgColors.Divider,
                    start = Offset(padH, y),
                    end = Offset(padH + plotW, y),
                    strokeWidth = 1f,
                )
            }

            val openY = yFor(firstPrice)
            drawLine(
                color = PgColors.TextMuted.copy(alpha = 0.4f),
                start = Offset(padH, openY),
                end = Offset(padH + plotW, openY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f),
            )

            val linePath = Path()
            val fillPath = Path()
            val stepX = plotW / (closes.size - 1).coerceAtLeast(1)

            closes.forEachIndexed { idx, price ->
                val x = padH + idx * stepX
                val y = yFor(price)
                if (idx == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, h)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(padH + plotW, h)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(strokeColor.copy(alpha = 0.16f), Color.Transparent),
                ),
            )
            drawPath(
                path = linePath,
                color = strokeColor,
                style = Stroke(
                    width = 1.8.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )

            val highlightIdx = scrubbedIdx ?: closes.lastIndex
            val hlX = padH + highlightIdx * stepX
            val hlY = yFor(closes[highlightIdx])

            if (scrubbedIdx != null) {
                drawLine(
                    color = PgColors.TextSecondary.copy(alpha = 0.5f),
                    start = Offset(hlX, 0f),
                    end = Offset(hlX, h),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f),
                )
            }

            val dotColor = if (scrubbedIdx != null) PgColors.TextPrimary else strokeColor
            drawCircle(
                color = dotColor.copy(alpha = 0.22f),
                radius = 6.dp.toPx(),
                center = Offset(hlX, hlY),
            )
            drawCircle(
                color = dotColor,
                radius = 3.dp.toPx(),
                center = Offset(hlX, hlY),
            )
        }

        val firstTs = candles.first().timestamp
        val lastTs = candles.last().timestamp
        if (firstTs > 0L && lastTs > 0L) {
            Spacer(modifier = Modifier.height(6.dp))
            val fSec = if (firstTs > 10_000_000_000L) firstTs / 1000L else firstTs
            val lSec = if (lastTs > 10_000_000_000L) lastTs / 1000L else lastTs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = chartTimeFormatter.format(Instant.ofEpochSecond(fSec)) + " UTC",
                    style = MonoCodeStyle.copy(fontSize = 9.5.sp, color = PgColors.TextMuted),
                )
                Text(
                    text = "Drag to inspect",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 10.sp,
                        color = PgColors.TextMuted,
                    ),
                )
                Text(
                    text = chartTimeFormatter.format(Instant.ofEpochSecond(lSec)) + " UTC",
                    style = MonoCodeStyle.copy(fontSize = 9.5.sp, color = PgColors.TextMuted),
                )
            }
        }
    }
}

/**
 * Low-noise CoinGecko attribution bar: visible without boxed visual clutter.
 * Keeps mandatory `Data by CoinGecko API` attribution and optional neutral `Proofs (N)` sheet trigger.
 */
@Composable
fun CoinGeckoAttributionBar(
    proofCount: Int = 0,
    onOpenProofs: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(6.dp))
                .pgClickable(targetScale = 0.98f, haptic = false) {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(PocketGuardConstants.ATTRIBUTION_URL))
                        )
                    }
                }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Verified,
                contentDescription = null,
                tint = PgColors.TextMuted,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = PocketGuardConstants.ATTRIBUTION_TEXT,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = PgColors.TextSecondary,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                contentDescription = "Open CoinGecko API",
                tint = PgColors.TextMuted,
                modifier = Modifier.size(11.dp),
            )
        }

        if (onOpenProofs != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .pgClickable(targetScale = 0.96f, onClick = onOpenProofs),
                color = PgColors.Surface,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, PgColors.Border),
            ) {
                Text(
                    text = if (proofCount > 0) "Live Proof · $proofCount" else "Live Proof",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MonoCodeStyle.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = PgColors.TextSecondary,
                    ),
                )
            }
        }
    }
}

/**
 * Slim pinned footer strip that guarantees visible `Data by CoinGecko API` attribution
 * and `Live Proof` access above the fold on every primary screen without adding card chrome.
 */
@Composable
fun PinnedAttributionFooter(
    proofCount: Int = 0,
    onOpenProofs: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(PgColors.BgCanvas),
    ) {
        HorizontalDivider(color = PgColors.Divider, thickness = 1.dp)
        CoinGeckoAttributionBar(
            proofCount = proofCount,
            onOpenProofs = onOpenProofs,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp),
        )
    }
}
