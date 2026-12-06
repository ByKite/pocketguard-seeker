package com.pocketguard_seeker.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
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
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.pocketguard_seeker.data.Formatters
import com.pocketguard_seeker.data.OhlcvCandle
import com.pocketguard_seeker.data.OhlcvPeriod
import com.pocketguard_seeker.data.PocketGuardConstants
import com.pocketguard_seeker.data.RiskGrade
import com.pocketguard_seeker.ui.theme.MonoCodeStyle
import com.pocketguard_seeker.ui.theme.PgColors
import com.pocketguard_seeker.ui.theme.TabularNumberStyle
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private val chartTimeFormatter = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneOffset.UTC)
private val chartDateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneOffset.UTC)

/** Strong ease-out curve matching the design engineering motion spec. */
val PgEaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/** Curated low-saturation dark terminal gradient palettes for mint-hashed fallback avatars. */
private data class MonogramPalette(
    val topColor: Color,
    val bottomColor: Color,
    val ringColor: Color,
    val textColor: Color,
)

private val FallbackPalettes = listOf(
    MonogramPalette(Color(0xFF192A2D), Color(0xFF10181B), Color(0xFF2E545A), Color(0xFFBBD7DC)),
    MonogramPalette(Color(0xFF1E2236), Color(0xFF121420), Color(0xFF3E4870), Color(0xFFC5CCE8)),
    MonogramPalette(Color(0xFF1A2921), Color(0xFF101713), Color(0xFF325441), Color(0xFFBCD8C7)),
    MonogramPalette(Color(0xFF2A221A), Color(0xFF16120F), Color(0xFF5A4834), Color(0xFFDCCBB8)),
    MonogramPalette(Color(0xFF281E2B), Color(0xFF151018), Color(0xFF533B5B), Color(0xFFD8C2DF)),
    MonogramPalette(Color(0xFF1A242E), Color(0xFF10151C), Color(0xFF334A61), Color(0xFFC0D3E5)),
    MonogramPalette(Color(0xFF26261B), Color(0xFF141510), Color(0xFF515035), Color(0xFFD9D8B8)),
    MonogramPalette(Color(0xFF2B1E22), Color(0xFF171113), Color(0xFF5A3B44), Color(0xFFE0C2CA)),
)

private fun paletteForSeed(seed: String): MonogramPalette {
    var hash = 2166136261L
    for (ch in seed) {
        hash = (hash xor ch.code.toLong()) * 16777619L
    }
    val idx = (abs(hash) % FallbackPalettes.size).toInt()
    return FallbackPalettes[idx]
}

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

/**
 * Reusable inline copy feedback controller: copies to system clipboard, triggers a light haptic
 * tick, and exposes a timed `copied` flag (1.8s) so buttons can swap cleanly to `✓ Copied`.
 */
class CopyFeedbackState(
    val copied: Boolean,
    private val onCopy: (label: String, value: String) -> Unit,
) {
    fun copy(label: String, value: String) = onCopy(label, value)
}

@Composable
fun rememberCopyFeedback(key: Any? = Unit): CopyFeedbackState {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var copyNonce by remember(key) { mutableStateOf(0) }
    var copied by remember(key) { mutableStateOf(false) }

    LaunchedEffect(copyNonce) {
        if (copyNonce > 0) {
            copied = true
            delay(2200)
            copied = false
        }
    }

    return remember(copied, context, haptic) {
        CopyFeedbackState(copied = copied) { label, value ->
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(label, value))
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            copyNonce += 1
        }
    }
}

@Composable
fun CopyFeedbackBadge(
    copied: Boolean,
    modifier: Modifier = Modifier,
    idleLabel: String? = null,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (copied) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = "Copied",
                tint = PgColors.SeekerMintText,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = "Copied",
                style = MonoCodeStyle.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PgColors.SeekerMintText,
                ),
                maxLines = 1,
            )
        } else {
            if (!idleLabel.isNullOrBlank()) {
                Text(
                    text = idleLabel,
                    style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted),
                    maxLines = 1,
                )
            }
            Icon(
                imageVector = Icons.Outlined.ContentCopy,
                contentDescription = "Copy",
                tint = PgColors.TextSecondary,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}

/** Dark-mode shimmer placeholder block that never flashes bright white. */
@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(6.dp),
) {
    val transition = rememberInfiniteTransition(label = "pg_shimmer")
    val shift by transition.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pg_shimmer_shift",
    )
    val brush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF141820),
            Color(0xFF212734),
            Color(0xFF141820),
        ),
        start = Offset(x = shift * 300f, y = 0f),
        end = Offset(x = (shift + 1f) * 300f, y = 80f),
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush),
    )
}

/** Structured skeleton rows matching PoolRow geometry for cold start & search states. */
@Composable
fun ShieldPoolSkeletonList(
    count: Int = 6,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(PgColors.Surface)
            .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp)),
    ) {
        repeat(count) { idx ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ShimmerBox(modifier = Modifier.size(34.dp), shape = CircleShape)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ShimmerBox(modifier = Modifier.width(68.dp).height(12.dp))
                        ShimmerBox(modifier = Modifier.width(126.dp).height(9.dp))
                    }
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ShimmerBox(modifier = Modifier.width(64.dp).height(12.dp))
                    ShimmerBox(modifier = Modifier.width(86.dp).height(9.dp))
                }
            }
            if (idx < count - 1) {
                HorizontalDivider(color = PgColors.Divider, thickness = 1.dp)
            }
        }
    }
}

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

/**
 * Flagship Coil 3 token avatar:
 * - Memory + disk cache with 180ms crossfade and dark shimmer while loading (zero white flash).
 * - Filters CoinGecko missing.png placeholders and load errors into a deterministic mint-hashed
 *   low-saturation gradient ring + centered monogram.
 * - Preserves a restrained emerald-specular recognition ring on Seeker native ($SKR).
 */
@Composable
fun TokenAvatar(
    symbol: String,
    imageUrl: String?,
    mint: String = symbol,
    isSeekerNative: Boolean = false,
    size: Dp = 36.dp,
) {
    val context = LocalContext.current
    val cleanUrl = remember(imageUrl) { Formatters.sanitizeImageUrl(imageUrl) }
    val seed = remember(mint, symbol) { mint.ifBlank { symbol } }

    val ringModifier = if (isSeekerNative) {
        Modifier.border(
            width = 1.4.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    PgColors.SeekerMint.copy(alpha = 0.85f),
                    PgColors.BorderStrong,
                    PgColors.SeekerMintText.copy(alpha = 0.55f),
                ),
            ),
            shape = CircleShape,
        )
    } else {
        Modifier.border(1.dp, PgColors.Border, CircleShape)
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(PgColors.SurfaceElevated)
            .then(ringModifier),
        contentAlignment = Alignment.Center,
    ) {
        if (cleanUrl != null) {
            val request = remember(cleanUrl, context) {
                ImageRequest.Builder(context)
                    .data(cleanUrl)
                    .crossfade(180)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                contentDescription = symbol,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(if (isSeekerNative) 1.5.dp else 0.5.dp)
                    .clip(CircleShape),
                contentScale = ContentScale.Crop,
                loading = {
                    ShimmerBox(modifier = Modifier.fillMaxSize(), shape = CircleShape)
                },
                error = {
                    DeterministicTokenMonogram(
                        symbol = symbol,
                        seed = seed,
                        isSeekerNative = isSeekerNative,
                        size = size,
                    )
                },
            )
        } else {
            DeterministicTokenMonogram(
                symbol = symbol,
                seed = seed,
                isSeekerNative = isSeekerNative,
                size = size,
            )
        }
    }
}

@Composable
private fun DeterministicTokenMonogram(
    symbol: String,
    seed: String,
    isSeekerNative: Boolean,
    size: Dp,
) {
    val palette = remember(seed) { paletteForSeed(seed) }
    val clean = symbol.filter { it.isLetterOrDigit() }.ifBlank { "T" }.uppercase()
    val display = if (clean.length <= 4) clean else clean.take(3)
    val scaleRatio = (size.value / 36f).coerceIn(0.75f, 1.35f)
    val baseFontSp = when {
        display.length <= 2 -> 11.5f
        display.length == 3 -> 9.8f
        else -> 8.6f
    } * scaleRatio

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(palette.topColor, palette.bottomColor),
                ),
            )
            .border(
                width = 1.dp,
                color = if (isSeekerNative) PgColors.SeekerMint.copy(alpha = 0.5f) else palette.ringColor.copy(alpha = 0.55f),
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = display,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = baseFontSp.sp,
                letterSpacing = if (display.length >= 4) (-0.4).sp else 0.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isSeekerNative) PgColors.TextPrimary else palette.textColor,
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * 90/9/1 pool health readout:
 * - Healthy / Unknown pools stay calm neutral gray so normal rows never emit colored noise.
 * - WATCH / DEGRADED (amber) and CRITICAL / THIN (red) surface immediately as subtle semantic pills.
 */
@Composable
fun PoolDepthBadge(
    score: Int,
    grade: RiskGrade,
    prefix: String = "",
    modifier: Modifier = Modifier,
) {
    when (grade) {
        RiskGrade.SAFE -> {
            Text(
                text = "$prefix$score · Healthy",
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
                text = if (score <= 0) "${prefix}-- · Unrated" else "$prefix$score · Unrated",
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
                        text = "$prefix$score · $tier",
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

/**
 * Interactive financial terminal OHLCV price chart:
 * - Period selector (`5m / 15m / 1h`) wired to CoinGecko OHLCV endpoint.
 * - Monotone cubic Bezier path (Fritsch-Carlson tangents: silky smooth with zero overshoot).
 * - Subdued dashed baseline, full vertical + horizontal crosshair on scrub, floating readout,
 *   and crisp haptic tick on every candle index step.
 */
@Composable
fun OhlcvChartCanvas(
    candles: List<OhlcvCandle>,
    selectedPeriod: OhlcvPeriod = OhlcvPeriod.M5,
    isLoadingPeriod: Boolean = false,
    onSelectPeriod: ((OhlcvPeriod) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var scrubbedIdx by remember(candles, selectedPeriod) { mutableStateOf<Int?>(null) }

    LaunchedEffect(scrubbedIdx) {
        if (scrubbedIdx != null) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val closes = remember(candles) { candles.map { it.close } }
    val hasSeries = closes.size >= 2
    val minPrice = remember(candles) {
        if (candles.isEmpty()) 0.0 else candles.minOf { it.low }.coerceAtMost(closes.min())
    }
    val maxPrice = remember(candles) {
        if (candles.isEmpty()) 0.0 else candles.maxOf { it.high }.coerceAtLeast(closes.max())
    }
    val firstPrice = closes.firstOrNull() ?: 0.0
    val lastPrice = closes.lastOrNull() ?: 0.0
    val periodPct = if (firstPrice > 0.0) ((lastPrice - firstPrice) / firstPrice) * 100.0 else 0.0
    val isUp = lastPrice >= firstPrice
    val strokeColor = if (isUp) PgColors.SafeGreen else PgColors.CriticalRed
    val activeCandle = scrubbedIdx?.let { candles.getOrNull(it) }
    val axisFormatter = if (selectedPeriod == OhlcvPeriod.H1) chartDateTimeFormatter else chartTimeFormatter

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(PgColors.Surface)
            .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp))
            .padding(14.dp),
    ) {
        // Row 1: Scrubbed/Live Price Readout + Compact Period Pills (5m / 15m / 1h)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (activeCandle != null) {
                val ts = if (activeCandle.timestamp > 0L) {
                    val sec = if (activeCandle.timestamp > 10_000_000_000L) activeCandle.timestamp / 1000L else activeCandle.timestamp
                    axisFormatter.format(Instant.ofEpochSecond(sec)) + " UTC"
                } else {
                    "#${(scrubbedIdx ?: 0) + 1}"
                }
                Surface(
                    color = PgColors.SurfaceElevated,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, PgColors.BorderStrong),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = Formatters.formatPrice(activeCandle.close),
                            style = TabularNumberStyle.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = PgColors.TextPrimary,
                            ),
                        )
                        Text(
                            text = ts,
                            style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextSecondary),
                        )
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "${selectedPeriod.label} Price",
                        style = MaterialTheme.typography.labelMedium.copy(color = PgColors.TextMuted),
                    )
                    if (hasSeries) {
                        Surface(
                            color = if (isUp) PgColors.SafeBg else PgColors.CriticalBg,
                            shape = RoundedCornerShape(5.dp),
                        ) {
                            Text(
                                text = Formatters.formatPct(periodPct),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = TabularNumberStyle.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = strokeColor,
                                ),
                            )
                        }
                    }
                }
            }

            if (onSelectPeriod != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(PgColors.SurfaceSubtle)
                        .border(1.dp, PgColors.Border, RoundedCornerShape(7.dp))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OhlcvPeriod.entries.forEach { period ->
                        val active = period == selectedPeriod
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (active) PgColors.SurfaceElevated else Color.Transparent)
                                .then(
                                    if (active) Modifier.border(1.dp, PgColors.BorderStrong, RoundedCornerShape(5.dp))
                                    else Modifier
                                )
                                .pgClickable(targetScale = 0.95f) {
                                    scrubbedIdx = null
                                    onSelectPeriod(period)
                                }
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = period.label,
                                style = MonoCodeStyle.copy(
                                    fontSize = 10.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) PgColors.TextPrimary else PgColors.TextMuted,
                                ),
                            )
                        }
                    }
                }
            }
        }

        // Row 2: Range / Active Volume sub-readout
        if (hasSeries) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "H ${Formatters.formatPrice(maxPrice)} · L ${Formatters.formatPrice(minPrice)}",
                    style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextMuted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (activeCandle != null) {
                    Text(
                        text = "Vol ${Formatters.formatCompactUsd(activeCandle.volumeUsd)}",
                        style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.TextSecondary),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Chart Body (fixed height prevents layout jumps when switching 5m / 15m / 1h)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (!hasSeries) {
                if (isLoadingPeriod) {
                    ShimmerBox(modifier = Modifier.fillMaxSize(), shape = RoundedCornerShape(8.dp))
                } else {
                    Text(
                        text = "Waiting for ${selectedPeriod.label} OHLCV candles…",
                        style = MaterialTheme.typography.bodySmall,
                        color = PgColors.TextMuted,
                    )
                }
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(candles) {
                            detectTapGestures(
                                onTap = { offset ->
                                    val pad = 6.dp.toPx()
                                    val usableW = (size.width - pad * 2f).coerceAtLeast(1f)
                                    val frac = ((offset.x - pad) / usableW).coerceIn(0f, 1f)
                                    val tappedIdx = (frac * (candles.size - 1)).roundToInt().coerceIn(0, candles.lastIndex)
                                    scrubbedIdx = if (scrubbedIdx == tappedIdx) null else tappedIdx
                                },
                            )
                        }
                        .pointerInput(candles) {
                            detectHorizontalDragGestures(
                                onDragEnd = { scrubbedIdx = null },
                                onDragCancel = { scrubbedIdx = null },
                                onHorizontalDrag = { change, _ ->
                                    val pad = 6.dp.toPx()
                                    val usableW = (size.width - pad * 2f).coerceAtLeast(1f)
                                    val frac = ((change.position.x - pad) / usableW).coerceIn(0f, 1f)
                                    scrubbedIdx = (frac * (candles.size - 1)).roundToInt().coerceIn(0, candles.lastIndex)
                                },
                            )
                        },
                ) {
                    val padH = 6.dp.toPx()
                    val padV = 8.dp.toPx()
                    val plotW = (size.width - padH * 2f).coerceAtLeast(1f)
                    val plotH = (size.height - padV * 2f).coerceAtLeast(1f)
                    val h = size.height
                    val range = (maxPrice - minPrice).takeIf { it > 0.0 } ?: (maxPrice * 0.01).coerceAtLeast(1e-9)

                    fun yFor(price: Double): Float {
                        val norm = ((price - minPrice) / range).toFloat().coerceIn(0f, 1f)
                        return padV + (1f - norm) * plotH
                    }

                    // Quiet horizontal grid hairlines
                    for (i in 0..2) {
                        val y = padV + (plotH / 2f) * i
                        drawLine(
                            color = PgColors.Divider.copy(alpha = 0.7f),
                            start = Offset(padH, y),
                            end = Offset(padH + plotW, y),
                            strokeWidth = 1f,
                        )
                    }

                    // Subdued dashed open-price reference line
                    val openY = yFor(firstPrice)
                    drawLine(
                        color = PgColors.TextMuted.copy(alpha = 0.28f),
                        start = Offset(padH, openY),
                        end = Offset(padH + plotW, openY),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f),
                    )

                    val n = closes.size
                    val stepX = plotW / (n - 1).coerceAtLeast(1)
                    val xs = FloatArray(n) { idx -> padH + idx * stepX }
                    val ys = FloatArray(n) { idx -> yFor(closes[idx]) }

                    // Fritsch-Carlson monotone cubic Bezier tangents (smooth, zero overshoot)
                    val d = FloatArray(n - 1) { i -> (ys[i + 1] - ys[i]) / stepX }
                    val m = FloatArray(n)
                    m[0] = d[0]
                    m[n - 1] = d[n - 2]
                    for (i in 1 until n - 1) {
                        m[i] = if (d[i - 1] * d[i] <= 0f) 0f else (d[i - 1] + d[i]) * 0.5f
                    }
                    for (i in 0 until n - 1) {
                        if (abs(d[i]) < 1e-6f) {
                            m[i] = 0f
                            m[i + 1] = 0f
                        } else {
                            val alpha = m[i] / d[i]
                            val beta = m[i + 1] / d[i]
                            val mag = hypot(alpha.toDouble(), beta.toDouble()).toFloat()
                            if (mag > 3f) {
                                val tau = 3f / mag
                                m[i] = tau * alpha * d[i]
                                m[i + 1] = tau * beta * d[i]
                            }
                        }
                    }

                    val linePath = Path().apply {
                        moveTo(xs[0], ys[0])
                        for (i in 0 until n - 1) {
                            val cx1 = xs[i] + stepX / 3f
                            val cy1 = ys[i] + m[i] * stepX / 3f
                            val cx2 = xs[i + 1] - stepX / 3f
                            val cy2 = ys[i + 1] - m[i + 1] * stepX / 3f
                            cubicTo(cx1, cy1, cx2, cy2, xs[i + 1], ys[i + 1])
                        }
                    }
                    val fillPath = Path().apply {
                        addPath(linePath)
                        lineTo(xs[n - 1], h)
                        lineTo(xs[0], h)
                        close()
                    }

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(strokeColor.copy(alpha = 0.17f), Color.Transparent),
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
                    val hlX = xs[highlightIdx]
                    val hlY = ys[highlightIdx]

                    if (scrubbedIdx != null) {
                        // Crisp vertical crosshair + subtle horizontal price guide
                        drawLine(
                            color = PgColors.TextSecondary.copy(alpha = 0.62f),
                            start = Offset(hlX, 0f),
                            end = Offset(hlX, h),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f),
                        )
                        drawLine(
                            color = PgColors.TextMuted.copy(alpha = 0.35f),
                            start = Offset(padH, hlY),
                            end = Offset(padH + plotW, hlY),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f), 0f),
                        )
                    }

                    val dotColor = if (scrubbedIdx != null) PgColors.TextPrimary else strokeColor
                    drawCircle(
                        color = dotColor.copy(alpha = 0.24f),
                        radius = if (scrubbedIdx != null) 7.5.dp.toPx() else 6.dp.toPx(),
                        center = Offset(hlX, hlY),
                    )
                    drawCircle(
                        color = dotColor,
                        radius = if (scrubbedIdx != null) 3.5.dp.toPx() else 3.dp.toPx(),
                        center = Offset(hlX, hlY),
                    )
                }

                if (isLoadingPeriod) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(PgColors.Surface.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = PgColors.TextSecondary,
                            strokeWidth = 2.dp,
                        )
                    }
                }
            }
        }

        val firstTs = candles.firstOrNull()?.timestamp ?: 0L
        val lastTs = candles.lastOrNull()?.timestamp ?: 0L
        if (hasSeries && firstTs > 0L && lastTs > 0L) {
            Spacer(modifier = Modifier.height(6.dp))
            val fSec = if (firstTs > 10_000_000_000L) firstTs / 1000L else firstTs
            val lSec = if (lastTs > 10_000_000_000L) lastTs / 1000L else lastTs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = axisFormatter.format(Instant.ofEpochSecond(fSec)) + " UTC",
                    style = MonoCodeStyle.copy(fontSize = 9.5.sp, color = PgColors.TextMuted),
                )
                Text(
                    text = if (scrubbedIdx != null) "Release to reset" else "Drag to inspect",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 10.sp,
                        color = PgColors.TextMuted,
                    ),
                )
                Text(
                    text = axisFormatter.format(Instant.ofEpochSecond(lSec)) + " UTC",
                    style = MonoCodeStyle.copy(fontSize = 9.5.sp, color = PgColors.TextMuted),
                )
            }
        }
    }
}

/**
 * Low-noise CoinGecko attribution bar: visible without boxed visual clutter.
 * Keeps mandatory `Data by CoinGecko API` attribution and optional neutral `Live Proof` sheet trigger.
 */
@Composable
fun CoinGeckoAttributionBar(
    proofCount: Int = 0,
    onOpenProofs: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Row(
        modifier = modifier.fillMaxWidth(),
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
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Verified,
                contentDescription = null,
                tint = PgColors.TextMuted,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = PocketGuardConstants.ATTRIBUTION_TEXT,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 10.5.sp,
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
                modifier = Modifier.size(10.dp),
            )
        }

        if (onOpenProofs != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .pgClickable(targetScale = 0.96f, onClick = onOpenProofs),
                color = PgColors.Surface,
                shape = RoundedCornerShape(5.dp),
                border = BorderStroke(1.dp, PgColors.Border),
            ) {
                Text(
                    text = if (proofCount > 0) "Live Proof · $proofCount" else "Live Proof",
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    style = MonoCodeStyle.copy(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = PgColors.TextSecondary,
                    ),
                )
            }
        }
    }
}

/**
 * Razor-thin pinned footer strip keeping `Data by CoinGecko API` and `Live Proof`
 * visible above the fold on every primary screen without fighting list content.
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
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
}
