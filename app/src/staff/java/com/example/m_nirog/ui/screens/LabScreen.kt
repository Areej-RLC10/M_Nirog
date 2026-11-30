package com.example.m_nirog.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.m_nirog.models.LabQueueItem
import com.example.m_nirog.models.StaffLabValue
import com.example.m_nirog.ui.components.BarcodeScannerDialog
import com.example.m_nirog.ui.components.ErrorText
import com.example.m_nirog.ui.components.InfoCard
import com.example.m_nirog.ui.components.MetadataPill
import com.example.m_nirog.ui.components.NirogIcons
import com.example.m_nirog.ui.components.NirogScaffold
import com.example.m_nirog.ui.components.PrimaryButton
import com.example.m_nirog.ui.components.SecondaryButton
import com.example.m_nirog.ui.components.SelectionPill
import com.example.m_nirog.ui.components.StaffPdfViewerDialog
import com.example.m_nirog.ui.components.SummaryRow
import com.example.m_nirog.ui.design.NirogTokens
import com.example.m_nirog.ui.viewmodels.LabViewModel

@Composable
fun LabScreen(
    vm: LabViewModel,
    onOpenEditor: (String) -> Unit,
    onBack: (() -> Unit)? = null,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val s by vm.state.collectAsState()
    var filterTab by remember { mutableIntStateOf(0) }
    var receiveTarget by remember { mutableStateOf<LabQueueItem?>(null) }
    var rejectTarget by remember { mutableStateOf<LabQueueItem?>(null) }
    var barcodeText by remember { mutableStateOf("") }
    var showScanner by remember { mutableStateOf(false) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) showScanner = true
        else Toast.makeText(context, "Camera permission required for barcode scan.", Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(Unit) { vm.load() }

    val visible = when (filterTab) {
        1 -> s.queue.filter { it.status in setOf("SAMPLE_COLLECTED", "AT_LAB") }
        2 -> s.queue.filter { it.status == "TESTING" }
        3 -> s.queue.filter { it.status == "CORRECTION_REQUIRED" }
        else -> s.queue
    }

    NirogScaffold(
        title = "Lab Workbench",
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
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SelectionPill("All (${s.queue.size})", filterTab == 0, { filterTab = 0 })
            SelectionPill("Intake (${s.queue.count { it.status in setOf("SAMPLE_COLLECTED", "AT_LAB") }})", filterTab == 1, { filterTab = 1 })
            SelectionPill("Testing (${s.queue.count { it.status == "TESTING" }})", filterTab == 2, { filterTab = 2 })
            SelectionPill("Correction (${s.queue.count { it.status == "CORRECTION_REQUIRED" }})", filterTab == 3, { filterTab = 3 })
        }

        ErrorText(s.error)
        if (!s.message.isNullOrBlank()) {
            InfoCard(containerColor = NirogTokens.HeroMint) {
                Text(s.message!!, color = NirogTokens.Primary, fontWeight = FontWeight.SemiBold)
            }
        }

        if (visible.isEmpty()) {
            InfoCard {
                Text("No samples in this lab queue.", color = NirogTokens.SecondaryText)
            }
        } else {
            Text(
                "${visible.size} sample(s) · Pull down to refresh",
                style = MaterialTheme.typography.bodySmall,
                color = NirogTokens.SecondaryText,
            )
            visible.forEach { item ->
                val (statusLabel, pillBg, pillFg) = formatLabStatus(item.status)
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
                        MetadataPill(text = statusLabel, containerColor = pillBg, contentColor = pillFg)
                    }
                    SummaryRow("Package", item.packageName)
                    SummaryRow("Slot", "${item.city} · ${item.dateLabel} (${item.slotLabel})")
                    if (!item.sampleBarcode.isNullOrBlank()) {
                        SummaryRow("Tube Barcode", item.sampleBarcode)
                    }
                    if (!item.flaggedReason.isNullOrBlank()) {
                        InfoCard(containerColor = NirogTokens.UrgentContainer) {
                            Text("Flagged: ${item.flaggedReason}", color = NirogTokens.UrgentDeep, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (item.recollectionCount >= 1) {
                        Text(
                            "1 prior rejection · next rejection auto-cancels & refunds",
                            color = NirogTokens.Urgent,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SecondaryButton(
                            text = if (item.recollectionCount >= 1) "Reject (2nd)" else "Reject",
                            urgent = true,
                            onClick = { rejectTarget = item },
                            modifier = Modifier.weight(1f),
                        )
                        when (item.status) {
                            "SAMPLE_COLLECTED" -> PrimaryButton(
                                text = "Receive tube",
                                onClick = {
                                    barcodeText = item.sampleBarcode.orEmpty()
                                    receiveTarget = item
                                },
                                loading = s.busy,
                                modifier = Modifier.weight(1f),
                            )
                            "AT_LAB" -> PrimaryButton(
                                text = "Start testing",
                                onClick = { vm.startTesting(item.bookingId) },
                                loading = s.busy,
                                modifier = Modifier.weight(1f),
                            )
                            "TESTING", "CORRECTION_REQUIRED" -> PrimaryButton(
                                text = "Enter results",
                                onClick = { vm.clearFeedback(); onOpenEditor(item.bookingId) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }

    receiveTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { receiveTarget = null },
            containerColor = Color.White,
            title = { Text("Verify Sample Tube", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Scan or confirm tube barcode for ${target.patientName}.")
                    OutlinedTextField(
                        value = barcodeText,
                        onValueChange = { barcodeText = it },
                        label = { Text("Sample Barcode") },
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SecondaryButton(
                        text = "Scan Barcode",
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                showScanner = true
                            } else {
                                cameraLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = barcodeText.trim().length >= 4,
                    onClick = {
                        vm.receiveSample(target.bookingId, barcodeText)
                        receiveTarget = null
                    },
                ) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { receiveTarget = null }) { Text("Cancel") }
            },
        )
    }

    rejectTarget?.let { target ->
        var reason by remember(target.bookingId) { mutableStateOf("Hemolyzed or insufficient sample volume") }
        AlertDialog(
            onDismissRequest = { rejectTarget = null },
            containerColor = Color.White,
            title = { Text("Reject Sample", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (target.recollectionCount >= 1) {
                        Text("Warning: This is rejection #2. The booking will be auto-cancelled with a refund.", color = NirogTokens.Urgent)
                    }
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Rejection reason") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = reason.isNotBlank(),
                    onClick = {
                        vm.rejectSample(target.bookingId, reason)
                        rejectTarget = null
                    },
                ) { Text("Reject") }
            },
            dismissButton = {
                TextButton(onClick = { rejectTarget = null }) { Text("Cancel") }
            },
        )
    }

    if (showScanner) {
        BarcodeScannerDialog(
            onScanned = { code ->
                barcodeText = code
                showScanner = false
            },
            onDismiss = { showScanner = false },
        )
    }
}

@Composable
fun LabReportEditorScreen(
    bookingId: String,
    vm: LabViewModel,
    onBack: () -> Unit,
) {
    val s by vm.state.collectAsState()
    val item = s.find(bookingId)
    if (item == null) {
        NirogScaffold("Upload Report", onBack = onBack) {
            InfoCard { Text("Case no longer in lab queue.") }
        }
        return
    }

    val rows = remember(item.bookingId) {
        mutableStateListOf<StaffLabValue>().apply {
            if (item.values.isNotEmpty()) {
                addAll(item.values)
            } else {
                addAll(defaultBiomarkersForPackage(item.includedTests))
            }
        }
    }
    var selectedPdfUri by remember(item.bookingId) { mutableStateOf<Uri?>(null) }
    var urgent by remember(item.bookingId) { mutableStateOf(item.isUrgent) }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) selectedPdfUri = uri
    }

    NirogScaffold(title = "Lab Results Entry", onBack = onBack) {
        InfoCard {
            SummaryRow("Patient", item.patientName)
            SummaryRow("Package", item.packageName)
            SummaryRow("Status", formatLabStatus(item.status).first)
            if (!item.flaggedReason.isNullOrBlank()) {
                Text("Correction Note: ${item.flaggedReason}", color = NirogTokens.Urgent, fontWeight = FontWeight.SemiBold)
            }
        }

        ErrorText(s.error)

        rows.forEachIndexed { idx, row ->
            InfoCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Biomarker #${idx + 1}", fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (row.flaggedByPatient) {
                            MetadataPill("Patient Flagged", NirogTokens.UrgentContainer, NirogTokens.Urgent)
                        }
                        if (rows.size > 1) {
                            IconButton(onClick = { rows.removeAt(idx) }) {
                                Icon(NirogIcons.Trash, contentDescription = "Remove", tint = NirogTokens.Urgent)
                            }
                        }
                    }
                }
                if (!row.patientNote.isNullOrBlank()) {
                    Text("Patient note: ${row.patientNote}", color = NirogTokens.Urgent, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = row.name,
                    onValueChange = { rows[idx] = row.copy(name = it) },
                    label = { Text("Test Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = row.value,
                        onValueChange = { rows[idx] = row.copy(value = it) },
                        label = { Text("Measured Value") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = row.unit,
                        onValueChange = { rows[idx] = row.copy(unit = it) },
                        label = { Text("Unit") },
                        singleLine = true,
                        modifier = Modifier.weight(0.7f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = row.referenceLow,
                        onValueChange = { rows[idx] = row.copy(referenceLow = it) },
                        label = { Text("Ref Low") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = row.referenceHigh,
                        onValueChange = { rows[idx] = row.copy(referenceHigh = it) },
                        label = { Text("Ref High") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectionPill("Auto Flag", row.flag != "CRITICAL", { rows[idx] = row.copy(flag = "NORMAL") })
                    SelectionPill("Mark Critical", row.flag == "CRITICAL", { rows[idx] = row.copy(flag = "CRITICAL") })
                }
            }
        }

        SecondaryButton(
            text = "+ Add Biomarker Row",
            onClick = {
                rows.add(StaffLabValue(id = "v-${rows.size + 1}", name = "", value = "", unit = "", referenceLow = "", referenceHigh = ""))
            },
        )

        InfoCard {
            Text("Lab PDF & Urgency", fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Urgent / Critical Alert", fontWeight = FontWeight.SemiBold)
                    Text("Sends high-priority notification to patient and doctor.", style = MaterialTheme.typography.bodySmall, color = NirogTokens.SecondaryText)
                }
                Switch(checked = urgent, onCheckedChange = { urgent = it })
            }
            SecondaryButton(
                text = if (selectedPdfUri == null) "Attach Lab Report PDF" else "PDF attached · Tap to change",
                onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
            )
            if (item.hasPdf) {
                SecondaryButton("Preview Existing Server PDF", onClick = { vm.openPdf(item.bookingId) })
            }
        }

        PrimaryButton(
            text = "Submit Draft for Verification",
            loading = s.busy,
            enabled = rows.isNotEmpty() && rows.all { it.name.isNotBlank() && it.value.isNotBlank() },
            onClick = { vm.uploadReport(item.bookingId, rows.toList(), selectedPdfUri, urgent, onBack) },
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

private fun defaultBiomarkersForPackage(tests: List<String>): List<StaffLabValue> {
    if (tests.isEmpty()) {
        return listOf(StaffLabValue(id = "v-1", name = "Hemoglobin", value = "", unit = "g/dL", referenceLow = "12.0", referenceHigh = "16.0"))
    }
    return tests.mapIndexed { idx, t ->
        val low = t.lowercase()
        when {
            "cbc" in low -> StaffLabValue("v-${idx + 1}", "Hemoglobin (CBC)", "", "g/dL", "12.0", "16.0")
            "sugar" in low -> StaffLabValue("v-${idx + 1}", "Fasting Blood Sugar", "", "mg/dL", "70", "99")
            "hba1c" in low -> StaffLabValue("v-${idx + 1}", "HbA1c", "", "%", "4.0", "5.6")
            "lipid" in low -> StaffLabValue("v-${idx + 1}", "Total Cholesterol", "", "mg/dL", "0", "200")
            "thyroid" in low -> StaffLabValue("v-${idx + 1}", "TSH", "", "mIU/L", "0.4", "4.2")
            "vitamin" in low -> StaffLabValue("v-${idx + 1}", "Vitamin D (25-OH)", "", "ng/mL", "30", "100")
            "liver" in low || "lft" in low -> StaffLabValue("v-${idx + 1}", "ALT (SGPT)", "", "U/L", "7", "56")
            "kidney" in low || "kft" in low -> StaffLabValue("v-${idx + 1}", "Serum Creatinine", "", "mg/dL", "0.6", "1.3")
            else -> StaffLabValue("v-${idx + 1}", t, "", "", "", "")
        }
    }
}

private fun formatLabStatus(status: String): Triple<String, Color, Color> = when (status) {
    "SAMPLE_COLLECTED" -> Triple("Sample collected", NirogTokens.MintSurface, NirogTokens.Primary)
    "AT_LAB" -> Triple("At lab", NirogTokens.MintSurface, NirogTokens.Primary)
    "TESTING" -> Triple("Testing", NirogTokens.WarningContainer, NirogTokens.Warning)
    "CORRECTION_REQUIRED" -> Triple("Correction required", NirogTokens.UrgentContainer, NirogTokens.Urgent)
    else -> Triple(
        status.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() },
        NirogTokens.MintSurface,
        NirogTokens.Primary,
    )
}
