package com.example.m_nirog.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.m_nirog.models.LabValue
import com.example.m_nirog.models.ResultFlag
import com.example.m_nirog.ui.components.BiomarkerRangeBar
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
fun VerifyResultsScreen(
    bookingId: String,
    vm: ReportViewModel,
    onBack: () -> Unit,
    onDone: (confirmed: Boolean) -> Unit,
) {
    SecureScreenEffect()

    val context = LocalContext.current
    val s by vm.state.collectAsState()
    var flagging by remember { mutableStateOf<LabValue?>(null) }
    var note by remember { mutableStateOf("") }
    var previewUri by remember { mutableStateOf<Uri?>(null) }
    var showPdfDialog by remember { mutableStateOf(false) }

    LaunchedEffect(bookingId) { vm.load(bookingId) }
    LaunchedEffect(s.verifiedDone, s.flaggedDone) {
        if (s.verifiedDone) {
            vm.consumeDone()
            onDone(true)
        } else if (s.flaggedDone) {
            vm.consumeDone()
            onDone(false)
        }
    }

    NirogScaffold("Verify your results", onBack = onBack) {
        Text(
            "Please compare each value with your lab PDF before a doctor reviews them.",
            style = MaterialTheme.typography.bodyMedium,
            color = NirogTokens.SecondaryText,
        )
        if (s.busy && s.report == null) {
            LoadingSkeletonCard()
            LoadingSkeletonCard()
        }
        s.report?.values.orEmpty().forEach { v ->
            InfoCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(v.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    MetadataPill("${v.value} ${v.unit}")
                }
                Text(
                    "Reference: ${v.referenceLow} to ${v.referenceHigh}",
                    style = MaterialTheme.typography.bodySmall,
                    color = NirogTokens.SecondaryText,
                )
                BiomarkerRangeBar(
                    valueText = v.value,
                    refLowText = v.referenceLow,
                    refHighText = v.referenceHigh,
                    isCritical = v.flag == ResultFlag.CRITICAL,
                )
                if (v.flaggedByPatient && !v.patientNote.isNullOrBlank()) {
                    MetadataPill(
                        text = "Flagged: ${v.patientNote}",
                        containerColor = NirogTokens.WarningContainer,
                        contentColor = NirogTokens.Warning,
                        icon = NirogIcons.Warning,
                    )
                }
                SecondaryButton(
                    text = if (v.flaggedByPatient) "Update flag" else "Flag a typo",
                    urgent = v.flaggedByPatient,
                    onClick = { note = v.patientNote.orEmpty(); flagging = v },
                )
            }
        }
        ErrorText(s.error)
        SecondaryButton(
            "Open lab PDF",
            onClick = {
                val uri = previewUri ?: PdfHelper.downloadAndGetUri(context, s.report, showToast = false)
                if (uri != null) {
                    previewUri = uri
                    showPdfDialog = true
                } else {
                    PdfHelper.openReportPdf(context, s.report)
                }
            },
        )
        PrimaryButton("Confirm all values", onClick = vm::confirmAll, loading = s.busy)
        Text(
            "If you do nothing, results automatically go to the doctor after 72 hours.",
            style = MaterialTheme.typography.bodySmall,
            color = NirogTokens.SecondaryText,
        )
    }

    flagging?.let { item ->
        AlertDialog(
            onDismissRequest = { flagging = null },
            title = { Text("Flag ${item.name}") },
            text = {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("What looks wrong?") },
                )
            },
            confirmButton = {
                TextButton(
                    enabled = note.isNotBlank(),
                    onClick = {
                        vm.flagValue(item.id, note)
                        flagging = null
                    },
                ) { Text("Submit") }
            },
            dismissButton = {
                TextButton(onClick = { flagging = null }) { Text("Cancel") }
            },
        )
    }

    val activeUri = previewUri
    if (showPdfDialog && activeUri != null) {
        PdfPreviewDialog(
            uri = activeUri,
            title = "Lab PDF",
            onDismiss = { showPdfDialog = false },
        )
    }
}
