package com.example.m_nirog.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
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
import com.example.m_nirog.ui.components.StaffLiveSyncEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.m_nirog.ui.components.EmptyStateCard
import com.example.m_nirog.ui.components.ErrorText
import com.example.m_nirog.ui.components.InfoCard
import com.example.m_nirog.ui.components.LoadingSkeletonCard
import com.example.m_nirog.ui.components.SelectionPill
import com.example.m_nirog.ui.components.SuccessBanner
import com.example.m_nirog.ui.components.MetadataPill
import com.example.m_nirog.ui.components.NirogIcons
import com.example.m_nirog.ui.components.NirogScaffold
import com.example.m_nirog.ui.components.BiomarkerRangeBar
import com.example.m_nirog.ui.components.PrimaryButton
import com.example.m_nirog.ui.components.SearchFilterBar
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
    var filterTab by rememberSaveable { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(Unit) { vm.load() }
    StaffLiveSyncEffect { vm.load(silent = true) }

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
        val canPracticeAsDoctor = s.session.role == "DOCTOR" && s.session.nmcNumber.isNotBlank()
        if (canPracticeAsDoctor) {
            InfoCard(containerColor = NirogTokens.HeroMint) {
                SummaryRow("Physician", s.session.fullName.ifBlank { s.session.phone })
                SummaryRow("NMC Reg No.", s.session.nmcNumber)
            }
        } else {
            InfoCard(containerColor = NirogTokens.WarningContainer) {
                Text(
                    "View-only Admin access — sign in with a verified Doctor account (NMC linked) to claim or sign off clinical reports.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NirogTokens.DeepText,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SelectionPill("All (${s.queue.size})", filterTab == 0, { filterTab = 0 })
            SelectionPill(
                "Ready (${s.queue.count { it.status == "DOCTOR_REVIEW" }})",
                filterTab == 1,
                { filterTab = 1 },
            )
            SelectionPill(
                "Urgent (${s.queue.count { it.isUrgent }})",
                filterTab == 2,
                { filterTab = 2 },
            )
            SelectionPill(
                "72h Wait (${s.queue.count { it.status == "AWAITING_VERIFICATION" }})",
                filterTab == 3,
                { filterTab = 3 },
            )
        }

        SearchFilterBar(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            placeholder = "Search patient, package, or city",
        )

        val rawVisible = when (filterTab) {
            1 -> s.queue.filter { it.status == "DOCTOR_REVIEW" }
            2 -> s.queue.filter { it.isUrgent }
            3 -> s.queue.filter { it.status == "AWAITING_VERIFICATION" }
            else -> s.queue
        }
        val q = searchQuery.trim().lowercase()
        val visible = if (q.isEmpty()) {
            rawVisible
        } else {
            rawVisible.filter { item ->
                item.patientName.lowercase().contains(q) ||
                    item.packageName.lowercase().contains(q) ||
                    item.city.lowercase().contains(q)
            }
        }

        ErrorText(s.error, onRetry = vm::load)
        SuccessBanner(s.message, onDismiss = vm::clearFeedback)
        if (s.busy && s.queue.isEmpty()) {
            LoadingSkeletonCard()
            LoadingSkeletonCard()
        } else if (visible.isEmpty()) {
            EmptyStateCard(
                icon = NirogIcons.MedicalBag,
                title = when {
                    searchQuery.isNotBlank() -> "No matching cases"
                    s.queue.isEmpty() -> "No reports waiting for review"
                    else -> "No cases in this filter"
                },
                body = when {
                    searchQuery.isNotBlank() -> "No clinical cases match \"$searchQuery\"."
                    s.queue.isEmpty() -> "Uploaded lab drafts will appear here for clinical review and sign-off."
                    else -> "Switch to All cases or pull down to refresh."
                },
                actionLabel = when {
                    searchQuery.isNotBlank() -> "Clear search"
                    filterTab != 0 -> "Show all cases"
                    else -> "Refresh queue"
                },
                onAction = {
                    when {
                        searchQuery.isNotBlank() -> searchQuery = ""
                        filterTab != 0 -> filterTab = 0
                        else -> vm.load()
                    }
                },
            )
        } else {
            Text(
                "${visible.size} case(s) · Pull down to refresh",
                style = MaterialTheme.typography.bodySmall,
                color = NirogTokens.SecondaryText,
            )
            visible.forEach { item ->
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
                    if (item.assignedDoctorId.isNullOrBlank() && canPracticeAsDoctor) {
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
                            text = if (canPracticeAsDoctor) "Open clinical review" else "View case (Read-only)",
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
    var showSignConfirm by remember { mutableStateOf(false) }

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
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                        BiomarkerRangeBar(
                            valueText = v.value,
                            refLowText = v.referenceLow,
                            refHighText = v.referenceHigh,
                            isCritical = v.flag == "CRITICAL",
                        )
                    }
                }
            }
        }

        val canPracticeAsDoctor = s.session.role == "DOCTOR" && s.session.nmcNumber.isNotBlank()
        if (!canPracticeAsDoctor) {
            InfoCard(containerColor = NirogTokens.WarningContainer) {
                Text("View-Only Admin Access", fontWeight = FontWeight.Bold, color = NirogTokens.DeepText)
                Text(
                    "Only a verified Doctor account with a linked NMC registration number can enter medical advice, return cases to the lab, or sign off reports.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NirogTokens.DeepText,
                )
            }
        } else {
            InfoCard {
                Text("Medical Advice & Signature", fontWeight = FontWeight.Bold)
                val nmcTrim = nmcNumber.trim()
                val nmcInvalid = nmcTrim.isBlank() || nmcTrim.any { !it.isDigit() } || nmcTrim.length < 3
                OutlinedTextField(
                    value = doctorName,
                    onValueChange = { doctorName = it },
                    label = { Text("Doctor Name") },
                    isError = doctorName.isBlank(),
                    supportingText = if (doctorName.isBlank()) ({ Text("Doctor name is required") }) else null,
                    singleLine = true,
                    shape = RoundedCornerShape(NirogTokens.InputRadius),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = nmcNumber,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("NMC Registration Number (Verified)") },
                    isError = nmcInvalid,
                    singleLine = true,
                    shape = RoundedCornerShape(NirogTokens.InputRadius),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = advice,
                    onValueChange = { advice = it },
                    label = { Text("Clinical Interpretation & Next Steps") },
                    isError = advice.isBlank(),
                    supportingText = if (advice.isBlank()) ({ Text("Clinical advice is required before sign-off") }) else null,
                    minLines = 3,
                    shape = RoundedCornerShape(NirogTokens.InputRadius),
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

            val nmcTrimSubmit = nmcNumber.trim()
            val canSign = item.status == "DOCTOR_REVIEW" &&
                doctorName.isNotBlank() &&
                advice.isNotBlank() &&
                nmcTrimSubmit.length >= 3 &&
                nmcTrimSubmit.all { it.isDigit() }

            PrimaryButton(
                text = "Sign & Complete Report",
                loading = s.busy,
                enabled = canSign,
                onClick = { showSignConfirm = true },
            )

            SecondaryButton(
                text = "Return to Lab for Correction",
                urgent = true,
                onClick = { showReturnDialog = true },
            )
        }
    }

    if (showSignConfirm) {
        val abnormalCount = item.values.count { it.flag != "NORMAL" }
        AlertDialog(
            onDismissRequest = { showSignConfirm = false },
            containerColor = NirogTokens.DialogSurface,
            title = { Text("Confirm Clinical Sign-Off", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Patient: ${item.patientName}")
                    Text("Signing physician: Dr. ${doctorName.trim()} (NMC ${nmcNumber.trim()})")
                    Text("Biomarkers: ${item.values.size} values ($abnormalCount flagged)")
                    if (urgent) {
                        Text(
                            "Marked URGENT: patient will receive an immediate critical alert.",
                            color = NirogTokens.Urgent,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignConfirm = false
                        vm.complete(item.bookingId, advice, nmcNumber, doctorName, urgent, onBack)
                    },
                ) { Text("Sign & Release") }
            },
            dismissButton = {
                TextButton(onClick = { showSignConfirm = false }) { Text("Review Again") }
            },
        )
    }

    if (showReturnDialog) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReturnDialog = false },
            containerColor = NirogTokens.DialogSurface,
            title = { Text("Return to Lab", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Correction reason for lab") },
                    shape = RoundedCornerShape(NirogTokens.SmallRadius),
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
