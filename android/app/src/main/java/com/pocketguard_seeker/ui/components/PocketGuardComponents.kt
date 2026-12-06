package com.pocketguard_seeker.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val chartTimeFormatter = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneOffset.UTC)

private val fallbackAvatarAccents = listOf(
    Color(0xFF38BDF8), // Sky
    Color(0xFFA78BFA), // Violet
    Color(0xFF34D399), // Emerald
    Color(0xFFFBBF24), // Amber
    Color(0xFFFB7185), // Rose
    Color(0xFF60A5FA), // Blue
)

private fun tokenFallbackAccent(symbol: String, isSeekerNative: Boolean): Color {
    if (isSeekerNative) return PgColors.SeekerMint
    return when (symbol.uppercase(Locale.US)) {
        "SOL", "WSOL" -> Color(0xFF9945FF)
        "WETH", "ETH" -> Color(0xFF627EEA)
        "WBTC", "CBBTC", "BTC" -> Color(0xFFF7931A)
        "USDC" -> Color(0xFF2775CA)
        "USDT" -> Color(0xFF26A17B)
        "JUP" -> Color(0xFF14F195)
        "BONK" -> Color(0xFFF59E0B)
        "ZEC" -> Color(0xFFF4B728)
        else -> fallbackAvatarAccents[abs(symbol.uppercase(Locale.US).hashCode()) % fallbackAvatarAccents.size]
    }
}

@Composable
fun SheetDragHandle(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(PgColors.TextMuted.copy(alpha = 0.45f)),
        )
    }
}

@Composable
fun LivePulseDot(
    color: Color,
    active: Boolean,
    size: Dp = 8.dp,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "live_pulse")
    val pulseProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_progress",
    )

    Box(
        modifier = modifier.size(size * 2f),
        contentAlignment = Alignment.Center,
    ) {
        if (active) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val baseRadius = (size.toPx() / 2f)
                val maxRadius = this.size.minDimension / 2f
                val r = baseRadius + (maxRadius - baseRadius) * pulseProgress
                val alpha = (1f - pulseProgress) * 0.45f
                drawCircle(color = color.copy(alpha = alpha), radius = r)
            }
        }
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(color),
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

    val accent = remember(symbol, isSeekerNative) { tokenFallbackAccent(symbol, isSeekerNative) }
    val image = bmp
    val borderColor = if (isSeekerNative) {
        PgColors.SeekerMint
    } else if (image != null) {
        PgColors.Border
    } else {
        accent.copy(alpha = 0.42f)
    }
    val bgColor = if (image != null) PgColors.SurfaceElevated else accent.copy(alpha = 0.13f)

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
                display.length <= 2 -> 12.sp
                display.length == 3 -> 10.5.sp
                display.length == 4 -> 9.sp
                else -> 8.sp
            }
            Text(
                text = display,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = fontSize,
                    letterSpacing = if (display.length >= 4) (-0.3).sp else 0.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                ),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
fun PoolDepthBadge(
    score: Int,
    grade: RiskGrade,
    modifier: Modifier = Modifier,
) {
    val fg = PgColors.forGrade(grade)
    val bg = PgColors.bgForGrade(grade)
    val tier = when (grade) {
        RiskGrade.SAFE -> "HEALTHY"
        RiskGrade.WATCH -> "WATCH"
        RiskGrade.CRITICAL -> "THIN"
        else -> grade.name
    }
    val label = if (grade == RiskGrade.UNKNOWN && score <= 0) {
        "-- · $tier"
    } else {
        "$score · $tier"
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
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
                text = label,
                style = TabularNumberStyle.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = fg,
                ),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
fun RiskBadge(
    score: Int,
    grade: RiskGrade,
    modifier: Modifier = Modifier,
) {
    val fg = PgColors.forGrade(grade)
    val bg = PgColors.bgForGrade(grade)
    val label = if (grade == RiskGrade.UNKNOWN && score <= 0) {
        "-- · ${grade.name}"
    } else {
        "$score · ${grade.name}"
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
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
                text = label,
                style = TabularNumberStyle.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = fg,
                ),
            )
        }
    }
}

@Composable
fun StatusTag(
    label: String,
    color: Color,
    background: Color = color.copy(alpha = 0.14f),
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = background,
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.32f)),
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
fun RiskScoreRing(
    score: Int,
    grade: RiskGrade,
    size: Dp = 88.dp,
) {
    val color = PgColors.forGrade(grade)
    val isUnknown = grade == RiskGrade.UNKNOWN && score <= 0
    var played by remember(score, grade) { mutableStateOf(false) }
    LaunchedEffect(score, grade) { played = true }

    val targetSweep = if (isUnknown) 0f else (score.coerceIn(0, 100) / 100f) * 270f
    val animatedSweep by animateFloatAsState(
        targetValue = if (played) targetSweep else 0f,
        animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing),
        label = "risk_ring_sweep",
    )

    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            val stroke = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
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
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = PgColors.TextPrimary,
                ),
            )
            Text(
                text = grade.name,
                style = MonoCodeStyle.copy(
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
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
                .clip(RoundedCornerShape(10.dp))
                .background(PgColors.Surface)
                .border(1.dp, PgColors.Border, RoundedCornerShape(10.dp)),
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
            .clip(RoundedCornerShape(10.dp))
            .background(PgColors.Surface)
            .border(1.dp, PgColors.Border, RoundedCornerShape(10.dp))
            .padding(12.dp),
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
                    "CANDLE #${(scrubbedIdx ?: 0) + 1}"
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = Formatters.formatPrice(activeCandle.close),
                        style = TabularNumberStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PgColors.TextPrimary),
                    )
                    Text(
                        text = ts,
                        style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.SeekerMint),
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
                        text = "5M PRICE",
                        style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted),
                    )
                    Text(
                        text = Formatters.formatPct(periodPct),
                        style = TabularNumberStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = strokeColor),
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
                .height(124.dp)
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

            // Subtle horizontal gridlines
            for (i in 0..3) {
                val y = padV + (plotH / 3f) * i
                drawLine(
                    color = PgColors.Border.copy(alpha = 0.5f),
                    start = Offset(padH, y),
                    end = Offset(padH + plotW, y),
                    strokeWidth = 1f,
                )
            }

            // Dashed opening reference line
            val openY = yFor(firstPrice)
            drawLine(
                color = PgColors.TextMuted.copy(alpha = 0.45f),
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
                    colors = listOf(strokeColor.copy(alpha = 0.22f), Color.Transparent),
                ),
            )
            drawPath(
                path = linePath,
                color = strokeColor,
                style = Stroke(
                    width = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )

            val highlightIdx = scrubbedIdx ?: closes.lastIndex
            val hlX = padH + highlightIdx * stepX
            val hlY = yFor(closes[highlightIdx])

            if (scrubbedIdx != null) {
                drawLine(
                    color = PgColors.SeekerMint.copy(alpha = 0.55f),
                    start = Offset(hlX, 0f),
                    end = Offset(hlX, h),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f),
                )
            }

            val dotColor = if (scrubbedIdx != null) PgColors.SeekerMint else strokeColor
            drawCircle(
                color = dotColor.copy(alpha = 0.24f),
                radius = 6.5.dp.toPx(),
                center = Offset(hlX, hlY),
            )
            drawCircle(
                color = dotColor,
                radius = 3.2.dp.toPx(),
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
                    style = MonoCodeStyle.copy(fontSize = 9.sp, color = PgColors.TextMuted),
                )
                Text(
                    text = "TOUCH CHART TO SCRUB",
                    style = MonoCodeStyle.copy(fontSize = 8.5.sp, color = PgColors.TextMuted.copy(alpha = 0.75f)),
                )
                Text(
                    text = chartTimeFormatter.format(Instant.ofEpochSecond(lSec)) + " UTC",
                    style = MonoCodeStyle.copy(fontSize = 9.sp, color = PgColors.TextMuted),
                )
            }
        }
    }
}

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
            .clip(RoundedCornerShape(8.dp))
            .background(PgColors.Surface)
            .border(1.dp, PgColors.Border, RoundedCornerShape(8.dp))
            .padding(horizontal = 11.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(PocketGuardConstants.ATTRIBUTION_URL))
                        )
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Verified,
                contentDescription = null,
                tint = PgColors.SafeGreen,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = PocketGuardConstants.ATTRIBUTION_TEXT,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = PgColors.TextSecondary,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                contentDescription = "Open CoinGecko API",
                tint = PgColors.TextMuted,
                modifier = Modifier.size(12.dp),
            )
        }

        if (onOpenProofs != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                modifier = Modifier.clickable(onClick = onOpenProofs),
                color = PgColors.SurfaceElevated,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, PgColors.Border),
            ) {
                Text(
                    text = if (proofCount > 0) "LIVE PROOF ($proofCount)" else "LIVE PROOF",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    style = MonoCodeStyle.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PgColors.SeekerMint,
                    ),
                )
            }
        }
    }
}
