package com.pocketguard_seeker.ui.screens

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.pocketguard_seeker.data.ApiProof
import com.pocketguard_seeker.data.Formatters
import com.pocketguard_seeker.data.PocketGuardConstants
import com.pocketguard_seeker.data.RiskGrade
import com.pocketguard_seeker.data.TokenAudit
import com.pocketguard_seeker.ui.components.NeutralTag
import com.pocketguard_seeker.ui.components.PgOutlineButton
import com.pocketguard_seeker.ui.components.PgSolidButton
import com.pocketguard_seeker.ui.components.PinnedAttributionFooter
import com.pocketguard_seeker.ui.components.RiskScoreRing
import com.pocketguard_seeker.ui.components.ShimmerBox
import com.pocketguard_seeker.ui.components.TokenAvatar
import com.pocketguard_seeker.ui.components.ZxingCameraPreview
import com.pocketguard_seeker.ui.components.pgAnimateContentSize
import com.pocketguard_seeker.ui.components.pgClickable
import com.pocketguard_seeker.ui.theme.MonoCodeStyle
import com.pocketguard_seeker.ui.theme.PgColors
import com.pocketguard_seeker.ui.theme.TabularNumberStyle
import com.pocketguard_seeker.wallet.SolanaTxUtils

data class ScanUiState(
    val inputMint: String = "",
    val sharedBanner: String? = null,
    val isScanning: Boolean = false,
    val audit: TokenAudit? = null,
    val proofs: List<ApiProof> = emptyList(),
    val error: String? = null,
)

@Composable
fun ScanScreen(
    state: ScanUiState,
    onInputChange: (String) -> Unit,
    onRunAudit: (String) -> Unit,
    onAddGuard: (TokenAudit) -> Unit,
    onSwapViaMwa: (TokenAudit) -> Unit,
    onOpenFullDetail: (TokenAudit) -> Unit,
    onOpenProofs: (List<ApiProof>) -> Unit,
) {
    val context = LocalContext.current
    var cameraEnabled by remember { mutableStateOf(false) }
    var isInputFocused by remember { mutableStateOf(false) }
    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPerm = granted
        if (granted) cameraEnabled = true
    }

    fun pasteAndAudit() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        val extracted = Formatters.extractSolanaMint(clip) ?: clip.trim()
        if (extracted.isNotBlank()) {
            onInputChange(extracted)
            onRunAudit(extracted)
        }
    }

    fun toggleQrScanner() {
        if (hasCameraPerm) {
            cameraEnabled = !cameraEnabled
        } else {
            permLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val hasResult = state.audit != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PgColors.BgCanvas),
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (hasResult) 12.dp else 14.dp),
        ) {
            // 1. Header (automatically tightens when audit result is displayed)
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (hasResult) "Token Audit" else "Scan Before You Buy",
                            style = MaterialTheme.typography.titleLarge,
                            color = PgColors.TextPrimary,
                        )
                        if (!hasResult) {
                            Text(
                                "4-point CoinGecko & Solana RPC verification",
                                style = MaterialTheme.typography.bodySmall,
                                color = PgColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .pgClickable(targetScale = 0.96f) { toggleQrScanner() },
                        color = if (cameraEnabled) PgColors.SurfaceElevated else PgColors.Surface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (cameraEnabled) PgColors.BorderStrong else PgColors.Border),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = if (cameraEnabled) Icons.Outlined.CameraAlt else Icons.Outlined.QrCodeScanner,
                                contentDescription = null,
                                tint = if (cameraEnabled) PgColors.SeekerMintText else PgColors.TextPrimary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = if (cameraEnabled) "Hide QR" else "Scan QR",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 12.sp,
                                    color = PgColors.TextPrimary,
                                ),
                            )
                        }
                    }
                }
            }

            if (!state.sharedBanner.isNullOrBlank()) {
                item(key = "shared_banner") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(PgColors.Surface)
                            .border(1.dp, PgColors.Border, RoundedCornerShape(9.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, tint = PgColors.SeekerMint, modifier = Modifier.size(14.dp))
                        Text(
                            text = state.sharedBanner,
                            style = MaterialTheme.typography.bodySmall.copy(color = PgColors.TextPrimary),
                        )
                    }
                }
            }

            if (cameraEnabled && hasCameraPerm) {
                item(key = "camera_qr") {
                    ZxingCameraPreview(
                        onMintScanned = { mint ->
                            cameraEnabled = false
                            onInputChange(mint)
                            onRunAudit(mint)
                        },
                    )
                }
            }

            // 2. Compact Integrated Mint Input + Paste + Audit Action Bar
            item(key = "input_panel") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pgAnimateContentSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(PgColors.Surface)
                            .border(
                                1.dp,
                                if (isInputFocused) PgColors.BorderStrong else PgColors.Border,
                                RoundedCornerShape(10.dp),
                            )
                            .padding(start = 12.dp, end = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (state.inputMint.isEmpty()) {
                                Text(
                                    text = "Paste Solana mint or X/DEX link…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = PgColors.TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = state.inputMint,
                                onValueChange = onInputChange,
                                singleLine = true,
                                textStyle = MonoCodeStyle.copy(fontSize = 12.5.sp, color = PgColors.TextPrimary),
                                cursorBrush = SolidColor(PgColors.TextPrimary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { isInputFocused = it.isFocused },
                            )
                        }

                        if (state.inputMint.isNotBlank()) {
                            IconButton(
                                onClick = { onInputChange("") },
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = "Clear",
                                    tint = PgColors.TextMuted,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        } else {
                            IconButton(
                                onClick = { pasteAndAudit() },
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.ContentPaste,
                                    contentDescription = "Paste",
                                    tint = PgColors.TextSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        PgSolidButton(
                            onClick = { onRunAudit(state.inputMint) },
                            enabled = state.inputMint.isNotBlank() && !state.isScanning,
                            modifier = Modifier.height(34.dp),
                            containerColor = if (hasResult) PgColors.SurfaceElevated else PgColors.TextPrimary,
                            contentColor = if (hasResult) PgColors.TextPrimary else PgColors.BgCanvas,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        ) {
                            if (state.isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    color = if (hasResult) PgColors.TextPrimary else PgColors.BgCanvas,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Text("Audit", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    // Compact quick-pick presets
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Quick:",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, color = PgColors.TextMuted),
                        )
                        listOf(
                            "SKR" to PocketGuardConstants.SKR_MINT,
                            "JUP" to PocketGuardConstants.JUP_MINT,
                            "BONK" to PocketGuardConstants.BONK_MINT,
                            "SOL" to PocketGuardConstants.SOL_MINT,
                        ).forEach { (sym, mint) ->
                            val isActive = state.inputMint == mint
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .pgClickable(targetScale = 0.95f) {
                                        onInputChange(mint)
                                        onRunAudit(mint)
                                    },
                                color = if (isActive) PgColors.SurfaceElevated else PgColors.Surface,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, if (isActive) PgColors.BorderStrong else PgColors.Border),
                            ) {
                                Text(
                                    text = sym,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    style = MonoCodeStyle.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (isActive) PgColors.TextPrimary else PgColors.TextSecondary,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            if (!state.error.isNullOrBlank()) {
                item(key = "error") {
                    Surface(
                        color = PgColors.CriticalSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, PgColors.CriticalRed.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = state.error,
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall.copy(color = PgColors.CriticalRed),
                        )
                    }
                }
            }

            // Loading Skeleton when auditing without prior result
            if (state.isScanning && state.audit == null) {
                item(key = "scan_skeleton") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ShimmerBox(modifier = Modifier.fillMaxWidth().height(152.dp), shape = RoundedCornerShape(12.dp))
                        ShimmerBox(modifier = Modifier.fillMaxWidth().height(142.dp), shape = RoundedCornerShape(12.dp))
                    }
                }
            }

            // Audit Result
            val audit = state.audit
            if (audit != null) {
                item(key = "result_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pgAnimateContentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(PgColors.Surface)
                            .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                TokenAvatar(
                                    symbol = audit.symbol,
                                    imageUrl = audit.imageUrl,
                                    mint = audit.mint,
                                    isSeekerNative = audit.isSeekerNative,
                                    size = 38.dp,
                                )
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(audit.symbol, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                                        if (audit.isSeekerNative) NeutralTag("Seeker")
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = Formatters.formatPrice(audit.priceUsd),
                                            style = TabularNumberStyle.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = PgColors.TextPrimary),
                                        )
                                        Text(
                                            text = Formatters.formatPct(audit.change24hPct),
                                            style = TabularNumberStyle.copy(
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = if (audit.change24hPct >= 0) PgColors.SafeGreen else PgColors.CriticalRed,
                                            ),
                                        )
                                    }
                                    val subline = buildString {
                                        if (!audit.isSeekerNative && audit.name.isNotBlank() && !audit.name.equals(audit.symbol, ignoreCase = true)) {
                                            append(audit.name)
                                            append(" · ")
                                        }
                                        val dex = Formatters.formatDexName(audit.primaryPool?.dex ?: "")
                                        append(dex)
                                        if (audit.poolsCount > 0) {
                                            append(" · ${audit.poolsCount} pools")
                                        }
                                    }
                                    Text(
                                        text = subline,
                                        style = MonoCodeStyle.copy(fontSize = 10.5.sp, color = PgColors.TextMuted),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (!audit.resolvedFromPool.isNullOrBlank()) {
                                        Text(
                                            text = "Resolved from pool ${SolanaTxUtils.truncateAddress(audit.resolvedFromPool, 4, 4)}",
                                            style = MonoCodeStyle.copy(fontSize = 10.sp, color = PgColors.SeekerMintText),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                RiskScoreRing(score = audit.riskScore, grade = audit.riskGrade, size = 78.dp)
                                Text(
                                    text = "4-Point Audit",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, color = PgColors.TextMuted),
                                )
                            }
                        }

                        if (audit.recommendedAction.isNotBlank()) {
                            Text(
                                text = audit.recommendedAction,
                                style = MaterialTheme.typography.bodySmall,
                                color = PgColors.TextSecondary,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PgOutlineButton(
                                onClick = { onAddGuard(audit) },
                                modifier = Modifier.weight(1f).height(40.dp),
                                borderColor = PgColors.BorderStrong,
                                contentPadding = PaddingValues(horizontal = 8.dp),
                            ) {
                                Icon(Icons.Outlined.Shield, contentDescription = null, tint = PgColors.TextSecondary, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Add Guard", color = PgColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                            val isUrgent = audit.riskGrade == RiskGrade.CRITICAL || audit.riskGrade == RiskGrade.ALERT_ACTIVE
                            PgSolidButton(
                                onClick = { onSwapViaMwa(audit) },
                                modifier = Modifier.weight(1f).height(40.dp),
                                containerColor = if (isUrgent) PgColors.CriticalRed else PgColors.TextPrimary,
                                contentColor = if (isUrgent) PgColors.TextPrimary else PgColors.BgCanvas,
                                contentPadding = PaddingValues(horizontal = 8.dp),
                            ) {
                                Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Swap via MWA", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }

                        HorizontalDivider(color = PgColors.Divider)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .pgClickable(targetScale = 0.985f) { onOpenFullDetail(audit) }
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Open OHLCV Chart & Top Holders",
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, color = PgColors.TextPrimary),
                            )
                            Text(
                                text = "→",
                                style = MonoCodeStyle.copy(fontSize = 13.sp, color = PgColors.TextSecondary),
                            )
                        }
                    }
                }

                item(key = "dimensions") {
                    AuditDimensionsGrid(audit = audit)
                }

                if (audit.findings.isNotEmpty()) {
                    item(key = "findings") {
                        AuditFindingsPanel(findings = audit.findings)
                    }
                }
            } else if (!state.isScanning) {
                // High-craft 3-way Empty State Guide (QR / Clipboard / System Share Sheet)
                item(key = "empty_guide") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(PgColors.Surface)
                            .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp)),
                    ) {
                        Text(
                            text = "THREE WAYS TO AUDIT BEFORE SWAPPING",
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                            style = MonoCodeStyle.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.6.sp,
                                color = PgColors.TextMuted,
                            ),
                        )
                        HorizontalDivider(color = PgColors.Divider)
                        ScanGuideRow(
                            icon = Icons.Outlined.QrCodeScanner,
                            title = "CameraX QR Scanner",
                            subtitle = "Scan a token mint or solana: QR code offline via ZXing.",
                            actionLabel = "Open",
                            onClick = { toggleQrScanner() },
                        )
                        HorizontalDivider(color = PgColors.Divider)
                        ScanGuideRow(
                            icon = Icons.Outlined.ContentPaste,
                            title = "Paste from Clipboard",
                            subtitle = "Auto-extracts Solana mints and pool URLs from DexScreener, GeckoTerminal, Pump.fun, Birdeye, or Solscan.",
                            actionLabel = "Paste",
                            onClick = { pasteAndAudit() },
                        )
                        HorizontalDivider(color = PgColors.Divider)
                        ScanGuideRow(
                            icon = Icons.Outlined.Share,
                            title = "Android System Share Sheet",
                            subtitle = "Share any post or token link from X or Telegram directly into PocketGuard.",
                            actionLabel = null,
                            onClick = null,
                        )
                    }
                }
            }
        }

        PinnedAttributionFooter(
            proofCount = state.proofs.size,
            onOpenProofs = { onOpenProofs(state.proofs) },
        )
    }
}

@Composable
private fun ScanGuideRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String?,
    onClick: (() -> Unit)?,
) {
    val rowModifier = if (onClick != null) {
        Modifier
            .fillMaxWidth()
            .pgClickable(targetScale = 0.99f, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp)
    }

    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(PgColors.SurfaceElevated)
                .border(1.dp, PgColors.Border, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = PgColors.TextPrimary, modifier = Modifier.size(16.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                color = PgColors.TextPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = PgColors.TextSecondary,
            )
        }
        if (!actionLabel.isNullOrBlank()) {
            Surface(
                color = PgColors.SurfaceElevated,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, PgColors.Border),
            ) {
                Text(
                    text = actionLabel,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium, color = PgColors.TextPrimary),
                )
            }
        }
    }
}
