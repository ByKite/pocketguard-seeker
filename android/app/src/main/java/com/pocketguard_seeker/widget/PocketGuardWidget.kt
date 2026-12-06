package com.pocketguard_seeker.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.pocketguard_seeker.MainActivity
import com.pocketguard_seeker.R
import com.pocketguard_seeker.data.DeviceIdStore
import com.pocketguard_seeker.data.Formatters
import com.pocketguard_seeker.data.PocketGuardApi
import com.pocketguard_seeker.data.PocketGuardConstants
import com.pocketguard_seeker.data.PocketGuardJsonParser
import com.pocketguard_seeker.data.RiskGrade
import com.pocketguard_seeker.data.WidgetSummary
import com.pocketguard_seeker.data.WidgetToken
import com.pocketguard_seeker.ui.theme.PgColors
import org.json.JSONObject

class PocketGuardWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val summary = loadOrFetchSummary(context)
        provideContent {
            WidgetContent(context = context, summary = summary)
        }
    }

    companion object {
        suspend fun loadOrFetchSummary(context: Context, forceNetwork: Boolean = false): WidgetSummary {
            val store = DeviceIdStore(context)
            if (forceNetwork || store.loadWidgetSummaryRaw().isNullOrBlank()) {
                val fresh = runCatching { PocketGuardApi.getWidgetSummaryRaw(context) }.getOrNull()
                if (fresh != null) {
                    store.saveWidgetSummaryRaw(fresh.second)
                    return fresh.first
                }
            }
            val cached = store.loadWidgetSummaryRaw()?.let { raw ->
                runCatching { PocketGuardJsonParser.parseWidgetSummary(JSONObject(raw)) }.getOrNull()
            }
            return cached ?: WidgetSummary(
                shieldStatus = RiskGrade.UNKNOWN,
                activeAlertCount = 0,
                latestAlertTitle = null,
                tokens = listOf(
                    WidgetToken(PocketGuardConstants.SKR_MINT, "SKR", 0.0, 0.0, 0.0, 0, RiskGrade.UNKNOWN, true),
                    WidgetToken(PocketGuardConstants.SOL_MINT, "SOL", 0.0, 0.0, 0.0, 0, RiskGrade.UNKNOWN, false),
                    WidgetToken(PocketGuardConstants.JUP_MINT, "JUP", 0.0, 0.0, 0.0, 0, RiskGrade.UNKNOWN, false),
                    WidgetToken(PocketGuardConstants.BONK_MINT, "BONK", 0.0, 0.0, 0.0, 0, RiskGrade.UNKNOWN, false),
                ),
                attribution = PocketGuardConstants.ATTRIBUTION_TEXT,
                updatedAt = "",
                dataStatus = "UNAVAILABLE",
            )
        }

        suspend fun refreshAll(context: Context) {
            runCatching {
                loadOrFetchSummary(context, forceNetwork = true)
                PocketGuardWidget().updateAll(context)
            }
        }
    }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        PocketGuardWidget.refreshAll(context)
    }
}

class PocketGuardWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PocketGuardWidget()
}

@Composable
private fun WidgetContent(
    context: Context,
    summary: WidgetSummary,
) {
    val shieldStatus = when {
        summary.shieldStatus != RiskGrade.SAFE -> summary.shieldStatus
        summary.dataStatus == "UNAVAILABLE" -> RiskGrade.UNKNOWN
        summary.dataStatus == "DEGRADED" -> RiskGrade.DEGRADED
        else -> summary.shieldStatus
    }
    val statusDotColor = when (shieldStatus) {
        RiskGrade.SAFE -> PgColors.SeekerMint
        else -> PgColors.forGrade(shieldStatus)
    }
    val statusLabelColor = when (shieldStatus) {
        RiskGrade.SAFE -> PgColors.TextSecondary
        else -> PgColors.forGrade(shieldStatus)
    }
    val statusLabel = when (shieldStatus) {
        RiskGrade.ALERT_ACTIVE -> "ALERT (${summary.activeAlertCount})"
        RiskGrade.UNKNOWN -> "OFFLINE"
        RiskGrade.SAFE -> "ACTIVE"
        else -> shieldStatus.name
    }

    val openAppIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val openAlertsIntent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("pocketguard://alerts"),
        context,
        MainActivity::class.java,
    ).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val openCgIntent = Intent(Intent.ACTION_VIEW, Uri.parse(PocketGuardConstants.ATTRIBUTION_URL)).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }

    val displayTokens = summary.tokens.take(4)
    val topRow = displayTokens.take(2)
    val bottomRow = displayTokens.drop(2).take(2)
    val hasAlertBanner = summary.activeAlertCount > 0 && !summary.latestAlertTitle.isNullOrBlank()

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(R.drawable.widget_bg_dark))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        // Header Row (90/9/1: neutral chrome, semantic color only on active alert / tiny dot)
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity(openAppIntent)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "● ",
                    style = TextStyle(color = ColorProvider(statusDotColor), fontSize = 9.sp, fontWeight = FontWeight.Bold),
                )
                Text(
                    text = "PocketGuard",
                    style = TextStyle(color = ColorProvider(PgColors.TextPrimary), fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                Text(
                    text = statusLabel,
                    style = TextStyle(color = ColorProvider(statusLabelColor), fontSize = 10.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
            }
            Text(
                text = "↻ Sync",
                modifier = GlanceModifier
                    .clickable(actionRunCallback<RefreshWidgetAction>())
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                style = TextStyle(color = ColorProvider(PgColors.TextSecondary), fontSize = 10.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
        }

        if (hasAlertBanner) {
            Spacer(modifier = GlanceModifier.height(6.dp))
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(ImageProvider(R.drawable.widget_alert_dark))
                    .clickable(actionStartActivity(openAlertsIntent))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = summary.latestAlertTitle.orEmpty(),
                    modifier = GlanceModifier.defaultWeight(),
                    style = TextStyle(color = ColorProvider(Color(0xFFFCA5A5)), fontSize = 10.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                Text(
                    text = "EXIT →",
                    style = TextStyle(color = ColorProvider(PgColors.CriticalRed), fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(7.dp))

        // 2x2 Token Grid
        Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
            if (topRow.isNotEmpty()) {
                WidgetTokenRow(
                    context = context,
                    tokens = topRow,
                    dataStatus = summary.dataStatus,
                    modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                )
            }
            if (bottomRow.isNotEmpty()) {
                Spacer(modifier = GlanceModifier.height(6.dp))
                WidgetTokenRow(
                    context = context,
                    tokens = bottomRow,
                    dataStatus = summary.dataStatus,
                    modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(7.dp))

        // Attribution Footer
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = PocketGuardConstants.ATTRIBUTION_TEXT,
                modifier = GlanceModifier
                    .defaultWeight()
                    .clickable(actionStartActivity(openCgIntent)),
                style = TextStyle(color = ColorProvider(PgColors.TextSecondary), fontSize = 9.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
            if (summary.updatedAt.isNotBlank()) {
                Text(
                    text = Formatters.formatShortTime(summary.updatedAt),
                    style = TextStyle(color = ColorProvider(PgColors.TextMuted), fontSize = 9.sp),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun WidgetTokenRow(
    context: Context,
    tokens: List<WidgetToken>,
    dataStatus: String,
    modifier: GlanceModifier = GlanceModifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tokens.forEachIndexed { idx, token ->
            WidgetTokenTile(
                context = context,
                token = token,
                dataStatus = dataStatus,
                modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
            )
            if (idx < tokens.lastIndex) {
                Spacer(modifier = GlanceModifier.width(6.dp))
            }
        }
    }
}

@Composable
private fun WidgetTokenTile(
    context: Context,
    token: WidgetToken,
    dataStatus: String,
    modifier: GlanceModifier = GlanceModifier,
) {
    // 90/9/1: Healthy scores recede to neutral gray; only WATCH / CRITICAL anomalies highlight in color
    val isAnomaly = token.riskGrade == RiskGrade.WATCH || token.riskGrade == RiskGrade.DEGRADED ||
        token.riskGrade == RiskGrade.CRITICAL || token.riskGrade == RiskGrade.ALERT_ACTIVE
    val scoreColor = PgColors.quietForGrade(token.riskGrade)
    val hasPrice = dataStatus != "UNAVAILABLE" && token.priceUsd > 0.0
    val changeColor = when {
        !hasPrice -> PgColors.TextSecondary
        token.change24hPct >= 0 -> PgColors.SafeGreen
        else -> PgColors.CriticalRed
    }
    val scoreText = when {
        token.riskGrade == RiskGrade.UNKNOWN && token.riskScore <= 0 -> "--"
        else -> "${token.riskScore}"
    }
    val tokenIntent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("pocketguard://token?mint=${token.mint}"),
        context,
        MainActivity::class.java,
    ).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }

    Box(
        modifier = modifier
            .background(ImageProvider(R.drawable.widget_card_dark))
            .clickable(actionStartActivity(tokenIntent))
            .padding(horizontal = 9.dp, vertical = 7.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Column(modifier = GlanceModifier.fillMaxWidth()) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = GlanceModifier.defaultWeight(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isAnomaly) {
                        Text(
                            text = "● ",
                            style = TextStyle(color = ColorProvider(scoreColor), fontSize = 8.sp),
                        )
                    }
                    Text(
                        text = if (token.isSeekerNative) "\$${token.symbol}" else token.symbol,
                        style = TextStyle(
                            color = ColorProvider(PgColors.TextPrimary),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                }
                Text(
                    text = scoreText,
                    style = TextStyle(
                        color = ColorProvider(scoreColor),
                        fontSize = 10.sp,
                        fontWeight = if (isAnomaly) FontWeight.Bold else FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
            }
            Spacer(modifier = GlanceModifier.height(3.dp))
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = if (hasPrice) Formatters.formatPrice(token.priceUsd) else "--",
                    modifier = GlanceModifier.defaultWeight(),
                    style = TextStyle(
                        color = ColorProvider(PgColors.TextPrimary),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                Spacer(modifier = GlanceModifier.width(4.dp))
                Text(
                    text = if (hasPrice) Formatters.formatPct(token.change24hPct) else "--",
                    style = TextStyle(
                        color = ColorProvider(changeColor),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
            }
            if (token.liquidityUsd > 0.0) {
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = "Liq ${Formatters.formatCompactUsd(token.liquidityUsd)}",
                    style = TextStyle(
                        color = ColorProvider(PgColors.TextSecondary),
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Normal,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}
