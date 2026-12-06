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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.pocketguard_seeker.ui.components.TokenAvatar
import com.pocketguard_seeker.ui.components.ZxingCameraPreview
import com.pocketguard_seeker.ui.components.pgAnimateContentSize
import com.pocketguard_seeker.ui.components.pgClickable
import com.pocketguard_seeker.ui.theme.MonoCodeStyle
import com.pocketguard_seeker.ui.theme.PgColors
import com.pocketguard_seeker.ui.theme.TabularNumberStyle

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
    onOpenFullDetail: (String) -> Unit,
    onOpenProofs: (List<ApiProof>) -> Unit,
) {
    val context = LocalContext.current
    var cameraEnabled by remember { mutableStateOf(false) }
    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPerm = granted
        if (granted) cameraEnabled = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PgColors.BgCanvas),
    ) {
    LazyColumn(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Scan Before You Buy", style = MaterialTheme.typography.titleLarge, color = PgColors.TextPrimary)
                    Text(
                        "CameraX QR · Paste mint · Share Sheet",
                        style = MaterialTheme.typography.bodySmall,
                        color = PgColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .pgClickable(targetScale = 0.96f) {
                            if (hasCameraPerm) {
                                cameraEnabled = !cameraEnabled
                            } else {
                                permLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                    color = PgColors.SurfaceElevated,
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
                        .clip(RoundedCornerShape(10.dp))
                        .background(PgColors.Surface)
                        .border(1.dp, PgColors.Border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, tint = PgColors.SeekerMint, modifier = Modifier.size(15.dp))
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

        // Flat Input Panel + Quick Sample Chips (no outer card wrapper — eliminates nested borders)
        item(key = "input_panel") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pgAnimateContentSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = state.inputMint,
                    onValueChange = onInputChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MonoCodeStyle.copy(fontSize = 13.sp, color = PgColors.TextPrimary),
                    placeholder = {
                        Text("Paste Solana mint or X/Telegram link…", color = PgColors.TextMuted, fontSize = 13.sp)
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                val extracted = Formatters.extractSolanaMint(clip) ?: clip.trim()
                                if (extracted.isNotBlank()) {
                                    onInputChange(extracted)
                                    onRunAudit(extracted)
                                }
                            },
                        ) {
                            Icon(Icons.Outlined.ContentPaste, contentDescription = "Paste", tint = PgColors.TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PgColors.BorderStrong,
                        unfocusedBorderColor = PgColors.Border,
                        focusedContainerColor = PgColors.Surface,
                        unfocusedContainerColor = PgColors.Surface,
                        focusedTextColor = PgColors.TextPrimary,
                        unfocusedTextColor = PgColors.TextPrimary,
                    ),
                )

                val hasResult = state.audit != null
                if (hasResult) {
                    PgOutlineButton(
                        onClick = { onRunAudit(state.inputMint) },
                        enabled = state.inputMint.isNotBlank() && !state.isScanning,
                        modifier = Modifier.fillMaxWidth().height(40.dp),
                        borderColor = PgColors.BorderStrong,
                    ) {
                        if (state.isScanning) {
                            CircularProgressIndicator(modifier = Modifier.size(15.dp), color = PgColors.TextPrimary, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Scanning RPC + CoinGecko…", fontWeight = FontWeight.Medium)
                        } else {
                            Text("Audit Token Risk", fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    PgSolidButton(
                        onClick = { onRunAudit(state.inputMint) },
                        enabled = state.inputMint.isNotBlank() && !state.isScanning,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        containerColor = PgColors.TextPrimary,
                        contentColor = PgColors.BgCanvas,
                    ) {
                        if (state.isScanning) {
                            CircularProgressIndicator(modifier = Modifier.size(15.dp), color = PgColors.BgCanvas, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Scanning RPC + CoinGecko…", fontWeight = FontWeight.SemiBold)
                        } else {
                            Text("Audit Token Risk", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Quick-test token chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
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
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                style = MonoCodeStyle.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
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
                            TokenAvatar(symbol = audit.symbol, imageUrl = audit.imageUrl, isSeekerNative = audit.isSeekerNative, size = 36.dp)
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
                                Text(
                                    text = audit.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PgColors.TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        RiskScoreRing(score = audit.riskScore, grade = audit.riskGrade, size = 80.dp)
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
                            .pgClickable(targetScale = 0.985f) { onOpenFullDetail(audit.mint) }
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
            item(key = "share_tip") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PgColors.Surface)
                        .border(1.dp, PgColors.Border, RoundedCornerShape(12.dp))
                        .padding(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Share from X or Telegram", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                        Text(
                            "PocketGuard registers Android's system Share Sheet receiver. Share any Solana token link or mint address to run a 4-point CoinGecko and Solana RPC audit before buying.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PgColors.TextSecondary,
                        )
                    }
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
