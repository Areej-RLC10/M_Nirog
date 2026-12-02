package com.example.m_nirog.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.m_nirog.core.PdfHelper
import com.example.m_nirog.core.PdfPreviewDialog
import com.example.m_nirog.core.SecureScreenEffect
import com.example.m_nirog.models.ResultFlag
import com.example.m_nirog.ui.components.BiomarkerRangeBar
import com.example.m_nirog.ui.components.ClinicalSpotIllustration
import com.example.m_nirog.ui.components.SpotArtKind
import com.example.m_nirog.ui.components.ErrorText
import com.example.m_nirog.ui.components.InfoCard
import com.example.m_nirog.ui.components.LoadingSkeletonCard
import com.example.m_nirog.ui.components.MetadataPill
import com.example.m_nirog.ui.components.NirogIcons
import com.example.m_nirog.ui.components.NirogScaffold
import com.example.m_nirog.ui.components.PrimaryButton
import com.example.m_nirog.ui.components.SecondaryButton
import com.example.m_nirog.ui.design.NirogTokens
import com.example.m_nirog.ui.viewmodels.ReportViewModel

@Composable
fun ReportAndAdviceScreen(
    bookingId: String,
    vm: ReportViewModel,
    onBack: () -> Unit,
) {
    SecureScreenEffect()

    val context = LocalContext.current
    val s by vm.state.collectAsState()
    val report = s.report
    var previewUri by remember { mutableStateOf<Uri?>(null) }
    var showPreview by remember { mutableStateOf(false) }

    LaunchedEffect(bookingId) { vm.load(bookingId) }

    NirogScaffold("Your report", onBack = onBack) {
        ErrorText(s.error)
        if (s.busy && report == null) {
            LoadingSkeletonCard()
            LoadingSkeletonCard()
        } else {
            InfoCard(containerColor = NirogTokens.HeroMint) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ClinicalSpotIllustration(
                        kind = SpotArtKind.REPORT_READY,
                        modifier = Modifier.size(48.dp),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            report?.packageName ?: "Lab Report",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            listOfNotNull(
                                report?.dateLabel?.takeIf { it.isNotBlank() },
                                report?.doctorName?.takeIf { it.isNotBlank() }?.let { "Signed by Dr. $it" },
                            ).joinToString(" · ").ifBlank { "Clinical summary & biomarker ranges" },
                            style = MaterialTheme.typography.bodySmall,
                            color = NirogTokens.SecondaryText,
                        )
                    }
                }
            }
            InfoCard {
                Text("Lab results", style = MaterialTheme.typography.titleSmall)
                val vals = report?.values.orEmpty()
                vals.forEachIndexed { idx, v ->
                    val (bg, fg) = when (v.flag) {
                        ResultFlag.NORMAL -> NirogTokens.SuccessContainer to NirogTokens.Success
                        ResultFlag.LOW, ResultFlag.HIGH -> NirogTokens.WarningContainer to NirogTokens.Warning
                        ResultFlag.CRITICAL -> NirogTokens.UrgentContainer to NirogTokens.Urgent
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(v.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("${v.value} ${v.unit}", fontWeight = FontWeight.SemiBold)
                                MetadataPill(v.flag.label, containerColor = bg, contentColor = fg)
                            }
                        }
                        BiomarkerRangeBar(
                            valueText = v.value,
                            refLowText = v.referenceLow,
                            refHighText = v.referenceHigh,
                            isCritical = v.flag == ResultFlag.CRITICAL,
                        )
                    }
                    if (idx < vals.lastIndex) {
                        HorizontalDivider(color = NirogTokens.CardBorder)
                    }
                }
            }
            InfoCard(containerColor = NirogTokens.HeroMint) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetadataPill(
                        text = "Doctor's suggestions",
                        containerColor = NirogTokens.MintSurface,
                        contentColor = NirogTokens.Primary,
                        icon = NirogIcons.MedicalBag,
                    )
                }
                Text(
                    report?.doctorNote ?: "Doctor review in progress.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (!report?.doctorName.isNullOrBlank()) {
                    Text(
                        "Dr. ${report?.doctorName} · NMC ${report?.doctorNmcNumber.orEmpty()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = NirogTokens.SecondaryText,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Text(
                "This report summary is not a substitute for emergency care.",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = NirogTokens.SecondaryText,
            )
            PrimaryButton(
                "Download & view PDF",
                onClick = {
                    val uri = previewUri ?: PdfHelper.downloadAndGetUri(context, report, showToast = true)
                    if (uri != null) {
                        previewUri = uri
                        showPreview = true
                    }
                },
            )
            SecondaryButton(
                "Share report PDF",
                onClick = { PdfHelper.shareReportPdf(context, report) },
            )
            if (previewUri != null) {
                SecondaryButton(
                    "Open in external PDF app",
                    onClick = { previewUri?.let { PdfHelper.openContentUri(context, it, "application/pdf") } },
                )
            }
        }
    }

    val activeUri = previewUri
    if (showPreview && activeUri != null) {
        PdfPreviewDialog(
            uri = activeUri,
            title = "${report?.packageName ?: "Lab"} Report PDF",
            onDismiss = { showPreview = false },
        )
    }
}
