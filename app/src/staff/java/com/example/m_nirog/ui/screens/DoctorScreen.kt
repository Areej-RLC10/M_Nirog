package com.example.m_nirog.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.m_nirog.ui.components.ErrorText
import com.example.m_nirog.ui.components.InfoCard
import com.example.m_nirog.ui.components.MetadataPill
import com.example.m_nirog.ui.components.NirogScaffold
import com.example.m_nirog.ui.components.PrimaryButton
import com.example.m_nirog.ui.components.SecondaryButton
import com.example.m_nirog.ui.components.StaffPdfViewerDialog
import com.example.m_nirog.ui.components.SummaryRow
import com.example.m_nirog.ui.design.NirogTokens
import com.example.m_nirog.ui.viewmodels.DoctorViewModel

@Composable
fun DoctorScreen(
    vm: DoctorViewModel,
    onOpenReview: (String) -> Unit,
    onBack: (() -> Unit)? = null,
    onSignOut: () -> Unit,
) {
    val s by vm.state.collectAsState()

    LaunchedEffect(Unit) { vm.load() }

    NirogScaffold(
        title = "Doctor Review Queue",
        onBack = onBack,
        showBrand = onBack == null,
        isRefreshing = s.busy,
        onRefresh = vm::load,
        actions = {
            if (onBack == null) {
                TextButton(onClick = onSignOut) { Text("Sign out") }
            }
        },
    ) {
        if (s.session.nmcNumber.isNotBlank()) {
            InfoCard(containerColor = NirogTokens.HeroMint) {
                SummaryRow("Physician", s.session.fullName.ifBlank { s.session.phone })
                SummaryRow("NMC Reg No.", s.session.nmcNumber)
            }
        }
        ErrorText(s.error)
        if (!s.message.isNullOrBlank()) {
            InfoCard(containerColor = NirogTokens.HeroMint) {
                Text(s.message!!, color = NirogTokens.Primary, fontWeight = FontWeight.SemiBold)
            }
        }
        if (s.queue.isEmpty()) {
            InfoCard {
                Text("No reports waiting for doctor review.", color = NirogTokens.SecondaryText)
            }
        } else {
            Text(
                "${s.queue.size} case(s) · Pull down to refresh",
                style = MaterialTheme.typography.bodySmall,
                color = NirogTokens.SecondaryText,
            )
            s.queue.forEach { item ->
                InfoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = item.patientName,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (item.isUrgent) {
                                MetadataPill("Urgent", NirogTokens.UrgentContainer, NirogTokens.Urgent)
                            }
                            MetadataPill(
                                text = if (item.status == "DOCTOR_REVIEW") "Ready to sign" else "Patient 72h",
                                containerColor = if (item.status == "DOCTOR_REVIEW") NirogTokens.SuccessContainer else NirogTokens.WarningContainer,
                                contentColor = if (item.status == "DOCTOR_REVIEW") NirogTokens.Success else NirogTokens.Warning,
                            )
                        }
                    }
                    SummaryRow("Package", item.packageName)
                    SummaryRow("Date & City", "${item.dateLabel} · ${item.city}")
                    SummaryRow("Biomarkers", "${item.values.size} values (${item.values.count { it.flag != "NORMAL" }} abnormal)")
                    if (item.assignedDoctorId.isNullOrBlank()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            SecondaryButton(
                                text = "Claim case",
                                onClick = { vm.claim(item.bookingId) },
                                enabled = !s.busy,
                                modifier = Modifier.weight(1f),
                            )
                            PrimaryButton(
                                text = "Open review",
                                onClick = { vm.clearFeedback(); onOpenReview(item.bookingId) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        PrimaryButton(
                            text = "Open clinical review",
                            onClick = { vm.clearFeedback(); onOpenReview(item.bookingId) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DoctorReviewScreen(
    bookingId: String,
    vm: DoctorViewModel,
    onBack: () -> Unit,
) {
    val s by vm.state.collectAsState()
    val item = s.find(bookingId)
    if (item == null) {
        NirogScaffold("Clinical Review", onBack = onBack) {
            InfoCard { Text("Case no longer in review queue.") }
        }
        return
    }

    var advice by remember(item.bookingId) { mutableStateOf("") }
    var doctorName by remember(s.session.fullName) { mutableStateOf(s.session.fullName) }
    var nmcNumber by remember(s.session.nmcNumber) { mutableStateOf(s.session.nmcNumber) }
    var urgent by remember(item.bookingId) { mutableStateOf(item.isUrgent) }
    var showReturnDialog by remember { mutableStateOf(false) }

    NirogScaffold(title = "Clinical Sign-Off", onBack = onBack) {
        InfoCard {
            SummaryRow("Patient", item.patientName)
            SummaryRow("Demographics", "${item.patientGender.ifBlank { "N/A" }} · DOB ${item.patientDob.ifBlank { "N/A" }}")
            SummaryRow("Package", item.packageName)
            SummaryRow("Status", formatDoctorStatus(item.status))
        }

        if (item.status == "AWAITING_VERIFICATION") {
            InfoCard(containerColor = NirogTokens.WarningContainer) {
                Text(
                    "Waiting on 72-hour patient verification window. You can preview values, return to lab if an error is spotted, or wait until patient confirms before signing off.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NirogTokens.DeepText,
                )
            }
        }

        ErrorText(s.error)

        if (item.hasPdf) {
            SecondaryButton(
                text = "View Lab Report PDF",
                onClick = { vm.openPdf(item.bookingId) },
            )
        }

        InfoCard {
            Text("Biomarker Panel", fontWeight = FontWeight.Bold)
            if (item.values.isEmpty()) {
                Text("No structured values attached.", color = NirogTokens.SecondaryText)
            } else {
                item.values.forEach { v ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(v.name, fontWeight = FontWeight.SemiBold)
                            Text("Ref: ${v.referenceLow} - ${v.referenceHigh} ${v.unit}", style = MaterialTheme.typography.bodySmall, color = NirogTokens.SecondaryText)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${v.value} ${v.unit}".trim(), fontWeight = FontWeight.Bold)
                            if (v.flag != "NORMAL") {
                                MetadataPill(
                                    text = v.flag.lowercase().replaceFirstChar { it.uppercase() },
                                    containerColor = if (v.flag == "CRITICAL") NirogTokens.UrgentContainer else NirogTokens.WarningContainer,
                                    contentColor = if (v.flag == "CRITICAL") NirogTokens.Urgent else NirogTokens.Warning,
                                )
                            }
                        }
                    }
                }
            }
        }

        InfoCard {
            Text("Medical Advice & Signature", fontWeight = FontWeight.Bold)
            if (s.session.nmcNumber.isBlank()) {
                Text(
                    "No NMC registration is linked to this account. Enter a valid physician name and NMC number to sign off.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NirogTokens.SecondaryText,
                )
            }
            OutlinedTextField(
                value = doctorName,
                onValueChange = { doctorName = it },
                label = { Text("Doctor Name") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = nmcNumber,
                onValueChange = { nmcNumber = it },
                label = { Text("NMC Registration Number") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = advice,
                onValueChange = { advice = it },
                label = { Text("Clinical Interpretation & Next Steps") },
                minLines = 3,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Flag Report as Urgent", fontWeight = FontWeight.SemiBold)
                Switch(checked = urgent, onCheckedChange = { urgent = it })
            }
        }

        PrimaryButton(
            text = "Sign & Complete Report",
            loading = s.busy,
            enabled = item.status == "DOCTOR_REVIEW" && advice.isNotBlank() && nmcNumber.isNotBlank(),
            onClick = { vm.complete(item.bookingId, advice, nmcNumber, doctorName, urgent, onBack) },
        )

        SecondaryButton(
            text = "Return to Lab for Correction",
            urgent = true,
            onClick = { showReturnDialog = true },
        )
    }

    if (showReturnDialog) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReturnDialog = false },
            containerColor = Color.White,
            title = { Text("Return to Lab", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Correction reason for lab") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = reason.isNotBlank(),
                    onClick = {
                        showReturnDialog = false
                        vm.returnToLab(item.bookingId, reason, onBack)
                    },
                ) { Text("Return") }
            },
            dismissButton = {
                TextButton(onClick = { showReturnDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (s.showPdfDialog) {
        StaffPdfViewerDialog(
            title = "Lab Report PDF",
            pdfBytes = s.pdfBytes,
            loading = s.pdfLoading,
            onDismiss = vm::closePdfDialog,
        )
    }
}

private fun formatDoctorStatus(status: String): String = when (status) {
    "AWAITING_VERIFICATION" -> "Awaiting patient (72h)"
    "DOCTOR_REVIEW" -> "Ready for sign-off"
    "CORRECTION_REQUIRED" -> "Correction requested"
    "COMPLETED" -> "Completed"
    else -> status.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
}
