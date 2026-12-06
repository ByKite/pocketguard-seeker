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
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.pocketguard_seeker.data.TokenAudit
import com.pocketguard_seeker.ui.components.CoinGeckoAttributionBar
import com.pocketguard_seeker.ui.components.RiskScoreRing
import com.pocketguard_seeker.ui.components.StatusTag
import com.pocketguard_seeker.ui.components.TokenAvatar
import com.pocketguard_seeker.ui.components.ZxingCameraPreview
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PgColors.BgCanvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Scan Before You Buy", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "CameraX QR (ZXing) · Paste Mint · System Share Sheet",
                        style = MaterialTheme.typography.bodySmall,
                        color = PgColors.TextSecondary,
                    )
                }
                Surface(
                    modifier = Modifier.clickable {
                        if (hasCameraPerm) {
                            cameraEnabled = !cameraEnabled
                        } else {
                            permLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    color = if (cameraEnabled) PgColors.SeekerMintBg else PgColors.Surface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (cameraEnabled) PgColors.SeekerMint else PgColors.Border),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = if (cameraEnabled) Icons.Outlined.CameraAlt else Icons.Outlined.QrCodeScanner,
                            contentDescription = null,
                            tint = if (cameraEnabled) PgColors.SeekerMint else PgColors.TextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (cameraEnabled) "Hide QR" else "Scan QR",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = if (cameraEnabled) PgColors.SeekerMint else PgColors.TextPrimary,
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
                        .clip(RoundedCornerShape(8.dp))
                        .background(PgColors.SeekerMintBg)
                        .border(1.dp, PgColors.SeekerMint.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, tint = PgColors.SeekerMint, modifier = Modifier.size(16.dp))
                    Text(
                        text = state.sharedBanner,
                        style = MaterialTheme.typography.bodySmall.copy(color = PgColors.SeekerMint),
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

        // Paste / Input Box + Quick Sample Chips
        item(key = "input_panel") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(PgColors.Surface)
                    .border(1.dp, PgColors.Border, RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = state.inputMint,
                    onValueChange = onInputChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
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
                            Icon(Icons.Outlined.ContentPaste, contentDescription = "Paste", tint = PgColors.SeekerMint, modifier = Modifier.size(18.dp))
                        }
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PgColors.SeekerMint,
                        unfocusedBorderColor = PgColors.Border,
                        focusedContainerColor = PgColors.BgCanvas,
                        unfocusedContainerColor = PgColors.BgCanvas,
                        focusedTextColor = PgColors.TextPrimary,
                        unfocusedTextColor = PgColors.TextPrimary,
                    ),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = { onRunAudit(state.inputMint) },
                        enabled = state.inputMint.isNotBlank() && !state.isScanning,
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PgColors.SeekerMint, contentColor = PgColors.BgCanvas),
                    ) {
                        if (state.isScanning) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = PgColors.BgCanvas, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Scanning RPC + CoinGecko…", fontWeight = FontWeight.Bold)
                        } else {
                            Text("Audit Token Risk", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Quick-test chips for instant verification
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
                        Surface(
                            modifier = Modifier.clickable {
                                onInputChange(mint)
                                onRunAudit(mint)
                            },
                            color = PgColors.BgCanvas,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, PgColors.Border),
                        ) {
                            Text(
                                text = sym,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                style = MonoCodeStyle.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (sym == "SKR") PgColors.SeekerMint else PgColors.TextSecondary,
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
                    color = PgColors.CriticalBg,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, PgColors.CriticalRed.copy(alpha = 0.45f)),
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
                        .clip(RoundedCornerShape(10.dp))
                        .background(PgColors.Surface)
                        .border(1.dp, PgColors.forGrade(audit.riskGrade).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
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
                            TokenAvatar(symbol = audit.symbol, imageUrl = audit.imageUrl, isSeekerNative = audit.isSeekerNative, size = 38.dp)
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(audit.symbol, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                    if (audit.isSeekerNative) StatusTag("SEEKER", PgColors.SeekerMint)
                                }
                                Text(
                                    text = "${Formatters.formatPrice(audit.priceUsd)} · ${Formatters.formatPct(audit.change24hPct)}",
                                    style = TabularNumberStyle.copy(fontSize = 13.sp, color = PgColors.TextSecondary),
                                )
                                Text(
                                    text = audit.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PgColors.TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        RiskScoreRing(score = audit.riskScore, grade = audit.riskGrade, size = 82.dp)
                    }

                    if (audit.recommendedAction.isNotBlank()) {
                        Text(
                            text = audit.recommendedAction,
                            style = MaterialTheme.typography.bodySmall,
                            color = PgColors.TextPrimary,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onAddGuard(audit) },
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, PgColors.SeekerMint.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Icon(Icons.Outlined.Shield, contentDescription = null, tint = PgColors.SeekerMint, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Add Drain Guard", color = PgColors.SeekerMint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                        Button(
                            onClick = { onSwapViaMwa(audit) },
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PgColors.CriticalRed, contentColor = PgColors.TextPrimary),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Swap via MWA", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }

                    Text(
                        text = "Open Full OHLCV Chart & Top Holders →",
                        modifier = Modifier
                            .clickable { onOpenFullDetail(audit.mint) }
                            .padding(top = 2.dp),
                        style = MonoCodeStyle.copy(fontSize = 11.sp, color = PgColors.SeekerMint),
                    )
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
                        .clip(RoundedCornerShape(10.dp))
                        .background(PgColors.Surface)
                        .border(1.dp, PgColors.Border, RoundedCornerShape(10.dp))
                        .padding(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Tip: Share straight from X or Telegram", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "PocketGuard registers Android's system Share Sheet receiver. Share any Solana token link or mint address from another app to immediately run a 4-point CoinGecko + Solana RPC risk verdict before buying.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PgColors.TextSecondary,
                        )
                    }
                }
            }
        }

        item(key = "attribution") {
            CoinGeckoAttributionBar(
                proofCount = state.proofs.size,
                onOpenProofs = { onOpenProofs(state.proofs) },
            )
        }
    }
}
