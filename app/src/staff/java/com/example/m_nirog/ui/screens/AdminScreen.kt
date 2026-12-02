package com.example.m_nirog.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.m_nirog.models.AdminBookingItem
import com.example.m_nirog.models.AdminSlotItem
import com.example.m_nirog.models.AdminUserItem
import com.example.m_nirog.ui.components.ErrorText
import com.example.m_nirog.ui.components.InfoCard
import com.example.m_nirog.ui.components.LoadingSkeletonCard
import com.example.m_nirog.ui.components.SuccessBanner
import com.example.m_nirog.ui.components.MetadataPill
import com.example.m_nirog.ui.components.NirogScaffold
import com.example.m_nirog.ui.components.PrimaryButton
import com.example.m_nirog.ui.components.SearchFilterBar
import com.example.m_nirog.ui.components.SecondaryButton
import com.example.m_nirog.ui.components.SelectionPill
import com.example.m_nirog.ui.components.StaffPdfViewerDialog
import com.example.m_nirog.ui.components.SummaryRow
import com.example.m_nirog.ui.design.NirogTokens
import com.example.m_nirog.ui.viewmodels.AdminPackageItem
import com.example.m_nirog.ui.viewmodels.AdminUiState
import com.example.m_nirog.ui.viewmodels.AdminViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminScreen(
    vm: AdminViewModel,
    onOpenWorkspace: (String) -> Unit,
    onSignOut: () -> Unit,
) {
    val s by vm.state.collectAsState()
    var tab by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) { vm.loadAll() }

    NirogScaffold(
        title = "Admin Control",
        showBrand = true,
        isRefreshing = s.busy,
        onRefresh = vm::loadAll,
        actions = {
            TextButton(onClick = onSignOut) { Text("Sign out") }
        },
    ) {
        InfoCard(containerColor = NirogTokens.HeroMint) {
            Text("Operations Workspaces", fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("PICKER", "DISPATCHER", "LAB", "DOCTOR").forEach { role ->
                    SelectionPill(formatAdminLabel(role), selected = false, onClick = { onOpenWorkspace(role) })
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SelectionPill("Staff (${s.users.size})", tab == 0, { tab = 0 })
            SelectionPill("Bookings (${s.bookings.size})", tab == 1, { tab = 1 })
            SelectionPill("Refunds (${s.refunds.count { it.paymentStatus == "REFUND_REQUESTED" }})", tab == 2, { tab = 2 })
            SelectionPill("Catalog & Slots", tab == 3, { tab = 3 })
            SelectionPill("Audit Logs", tab == 4, { tab = 4 })
        }

        ErrorText(s.error, onRetry = vm::loadAll)
        SuccessBanner(s.message, onDismiss = vm::clearFeedback)

        if (s.busy && s.users.isEmpty() && s.bookings.isEmpty() && s.refunds.isEmpty()) {
            LoadingSkeletonCard()
            LoadingSkeletonCard()
        } else {
            when (tab) {
                0 -> AdminStaffTab(s, vm)
                1 -> AdminBookingsTab(s, vm)
                2 -> AdminRefundsTab(s, vm)
                3 -> AdminCatalogTab(s, vm)
                else -> AdminAuditTab(s)
            }
        }
    }

    s.reportPreview?.let { rep ->
        Dialog(onDismissRequest = vm::closeReportPreview) {
            Surface(shape = RoundedCornerShape(NirogTokens.DialogRadius), color = NirogTokens.DialogSurface) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("${rep.packageName} · Audited View", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("Date: ${rep.dateLabel}", style = MaterialTheme.typography.bodySmall, color = NirogTokens.SecondaryText)
                    rep.values.forEach { v ->
                        SummaryRow(v.name, "${v.value} ${v.unit} (${v.flag})".trim())
                    }
                    if (!rep.doctorNote.isNullOrBlank()) {
                        Text("Doctor (${rep.doctorName ?: ""} NMC ${rep.doctorNmcNumber ?: ""}): ${rep.doctorNote}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (rep.hasPdf) {
                        SecondaryButton("View Audited PDF", onClick = { vm.openAuditedPdf(rep.bookingId, s.lastReportReason) })
                    }
                    PrimaryButton("Close", onClick = vm::closeReportPreview)
                }
            }
        }
    }

    if (s.showPdfDialog) {
        StaffPdfViewerDialog(
            title = "Audited Report PDF",
            pdfBytes = s.pdfBytes,
            loading = s.pdfLoading,
            onDismiss = vm::closePdfDialog,
        )
    }
}

@Composable
private fun AdminStaffTab(s: AdminUiState, vm: AdminViewModel) {
    var showCreate by remember { mutableStateOf(false) }
    var toggleTarget by remember { mutableStateOf<AdminUserItem?>(null) }
    var query by rememberSaveable { mutableStateOf("") }

    PrimaryButton("+ Add Staff Account", onClick = { showCreate = true })
    SearchFilterBar(
        query = query,
        onQueryChange = { query = it },
        placeholder = "Search staff by name, phone, or role",
    )

    val q = query.trim().lowercase()
    val filteredUsers = if (q.isEmpty()) {
        s.users
    } else {
        s.users.filter { u ->
            u.fullName.lowercase().contains(q) ||
                u.phone.lowercase().contains(q) ||
                u.role.lowercase().contains(q) ||
                u.city.lowercase().contains(q) ||
                u.nmcNumber.lowercase().contains(q)
        }
    }

    filteredUsers.forEach { u ->
        InfoCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    u.fullName.ifBlank { u.phone },
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (u.isOwner) MetadataPill("Owner", NirogTokens.MarigoldContainer, NirogTokens.DeepText)
                    MetadataPill(
                        text = if (u.isActive) formatAdminLabel(u.role) else "Deactivated",
                        containerColor = if (u.isActive) NirogTokens.MintSurface else NirogTokens.UrgentContainer,
                        contentColor = if (u.isActive) NirogTokens.Primary else NirogTokens.Urgent,
                    )
                }
            }
            SummaryRow("Phone", u.phone)
            if (u.city.isNotBlank()) SummaryRow("City", u.city)
            if (u.nmcNumber.isNotBlank()) SummaryRow("NMC", u.nmcNumber)
            val canToggle = u.id != s.session.userId && !u.isOwner && (u.role != "ADMIN" || s.session.isOwner)
            if (canToggle && u.role != "PATIENT") {
                SecondaryButton(
                    text = if (u.isActive) "Deactivate Account" else "Reactivate Account",
                    urgent = u.isActive,
                    onClick = { toggleTarget = u },
                )
            }
        }
    }

    if (showCreate) {
        var phone by remember { mutableStateOf("+97798") }
        var fullName by remember { mutableStateOf("") }
        var role by remember { mutableStateOf("PICKER") }
        var city by remember { mutableStateOf("KTM") }
        var nmc by remember { mutableStateOf("") }
        val roles = if (s.session.isOwner) listOf("PICKER", "DISPATCHER", "LAB", "DOCTOR", "ADMIN") else listOf("PICKER", "DISPATCHER", "LAB", "DOCTOR")

        Dialog(onDismissRequest = { showCreate = false }) {
            Surface(shape = RoundedCornerShape(NirogTokens.DialogRadius), color = NirogTokens.DialogSurface) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val phoneDigits = phone.filter { it.isDigit() }
                    val phoneValid = (phoneDigits.length == 10 && (phoneDigits.startsWith("98") || phoneDigits.startsWith("97"))) ||
                        (phoneDigits.length == 13 && phoneDigits.startsWith("9779") && (phoneDigits[4] == '8' || phoneDigits[4] == '7'))
                    val nmcTrim = nmc.trim()
                    val nmcInvalid = role == "DOCTOR" && (nmcTrim.length < 3 || nmcTrim.any { !it.isDigit() })
                    Text("Create Staff User", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        phone,
                        { phone = it },
                        label = { Text("Phone (+977...)") },
                        isError = phone.isNotBlank() && !phoneValid,
                        supportingText = if (phone.isNotBlank() && !phoneValid) ({ Text("Enter valid 10-digit Nepal mobile") }) else null,
                        singleLine = true,
                        shape = RoundedCornerShape(NirogTokens.InputRadius),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        fullName,
                        { fullName = it },
                        label = { Text("Full Name") },
                        isError = fullName.isBlank(),
                        singleLine = true,
                        shape = RoundedCornerShape(NirogTokens.InputRadius),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        roles.forEach { r -> SelectionPill(r, role == r, { role = r }) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("KTM", "PKR", "").forEach { c ->
                            SelectionPill(c.ifBlank { "All" }, city == c, { city = c })
                        }
                    }
                    if (role == "DOCTOR") {
                        OutlinedTextField(
                            nmc,
                            { nmc = it },
                            label = { Text("NMC Registration No.") },
                            isError = nmcInvalid,
                            supportingText = if (nmcInvalid) ({ Text("Enter numeric NMC number") }) else null,
                            singleLine = true,
                            shape = RoundedCornerShape(NirogTokens.InputRadius),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SecondaryButton("Cancel", { showCreate = false }, modifier = Modifier.weight(1f))
                        PrimaryButton(
                            text = "Create",
                            enabled = phoneValid && fullName.isNotBlank() && !nmcInvalid,
                            onClick = {
                                vm.createStaff(phone, fullName, role, city, nmc)
                                showCreate = false
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }

    toggleTarget?.let { target ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { toggleTarget = null },
            containerColor = NirogTokens.DialogSurface,
            title = { Text(if (target.isActive) "Deactivate ${target.fullName}" else "Reactivate ${target.fullName}", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(reason, { reason = it }, label = { Text("Audit reason") }, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                TextButton(onClick = { vm.toggleUserActive(target.id, !target.isActive, reason); toggleTarget = null }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { toggleTarget = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AdminBookingsTab(s: AdminUiState, vm: AdminViewModel) {
    var reportTarget by remember { mutableStateOf<AdminBookingItem?>(null) }
    var reassignTarget by remember { mutableStateOf<AdminBookingItem?>(null) }
    var reasonTarget by remember { mutableStateOf<Pair<AdminBookingItem, String>?>(null) }
    var query by rememberSaveable { mutableStateOf("") }

    SearchFilterBar(
        query = query,
        onQueryChange = { query = it },
        placeholder = "Search bookings by patient, phone, or city",
    )

    val q = query.trim().lowercase()
    val filteredBookings = if (q.isEmpty()) {
        s.bookings
    } else {
        s.bookings.filter { b ->
            b.patientName.lowercase().contains(q) ||
                b.patientPhone.lowercase().contains(q) ||
                b.packageName.lowercase().contains(q) ||
                b.city.lowercase().contains(q) ||
                b.pickerName.orEmpty().lowercase().contains(q)
        }
    }

    filteredBookings.forEach { b ->
        InfoCard {
            val (statusLabel, pillBg, pillFg) = formatAdminBookingStatus(b.status)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    b.patientName,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                MetadataPill(statusLabel, pillBg, pillFg)
            }
            SummaryRow("Package & Total", "${b.packageName} · NPR ${b.totalNpr}")
            SummaryRow("Slot", "${b.city} · ${b.dateLabel} (${b.slotLabel})")
            if (!b.pickerName.isNullOrBlank()) SummaryRow("Picker", b.pickerName)
            if (!b.paymentStatus.isNullOrBlank()) SummaryRow("Payment", "${b.paymentProvider ?: ""} ${formatAdminLabel(b.paymentStatus.orEmpty())}".trim())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SecondaryButton("Audited Report", { reportTarget = b }, modifier = Modifier.weight(1f))
                SecondaryButton("Reassign", { reassignTarget = b }, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SecondaryButton("Force Recollect", { reasonTarget = b to "RECOLLECT" }, modifier = Modifier.weight(1f))
                SecondaryButton("Cancel & Refund", { reasonTarget = b to "REFUND" }, urgent = true, modifier = Modifier.weight(1f))
            }
        }
    }

    reportTarget?.let { b ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reportTarget = null },
            containerColor = NirogTokens.DialogSurface,
            title = { Text("Audited Medical Record Access", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(reason, { reason = it }, label = { Text("Reason logged to audit trail") }, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                TextButton(enabled = reason.isNotBlank(), onClick = { vm.openAuditedReport(b.id, reason); reportTarget = null }) { Text("Open") }
            },
            dismissButton = { TextButton(onClick = { reportTarget = null }) { Text("Cancel") } },
        )
    }

    reassignTarget?.let { b ->
        val pickers = s.activePickers.filter { it.city.isBlank() || it.city.equals(b.city, ignoreCase = true) }
        var pickerId by remember(b.id) { mutableStateOf(pickers.firstOrNull()?.id.orEmpty()) }
        var reason by remember(b.id) { mutableStateOf("") }
        Dialog(onDismissRequest = { reassignTarget = null }) {
            Surface(shape = RoundedCornerShape(NirogTokens.DialogRadius), color = NirogTokens.DialogSurface) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Override Reassign Picker", fontWeight = FontWeight.Bold)
                    pickers.forEach { p -> SelectionPill("${p.fullName} (${p.city})", pickerId == p.id, { pickerId = p.id }, modifier = Modifier.fillMaxWidth()) }
                    OutlinedTextField(reason, { reason = it }, label = { Text("Override reason") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SecondaryButton("Cancel", { reassignTarget = null }, modifier = Modifier.weight(1f))
                        PrimaryButton("Apply", enabled = pickerId.isNotBlank() && reason.isNotBlank(), onClick = { vm.overrideReassign(b.id, pickerId, reason); reassignTarget = null }, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }

    reasonTarget?.let { (b, action) ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reasonTarget = null },
            containerColor = NirogTokens.DialogSurface,
            title = { Text(if (action == "REFUND") "Override Cancel & Refund" else "Override Force Recollection", fontWeight = FontWeight.Bold) },
            text = { OutlinedTextField(reason, { reason = it }, label = { Text("Override reason") }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(enabled = reason.isNotBlank(), onClick = {
                    if (action == "REFUND") vm.overrideRefund(b.id, reason) else vm.overrideRecollection(b.id, reason)
                    reasonTarget = null
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { reasonTarget = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AdminRefundsTab(s: AdminUiState, vm: AdminViewModel) {
    if (s.refunds.isEmpty()) {
        InfoCard { Text("No refund requests or settled refunds.", color = NirogTokens.SecondaryText) }
        return
    }
    s.refunds.forEach { r ->
        InfoCard {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(r.patientName, fontWeight = FontWeight.Bold)
                MetadataPill(
                    text = formatAdminLabel(r.paymentStatus),
                    containerColor = if (r.paymentStatus == "REFUNDED") NirogTokens.SuccessContainer else NirogTokens.WarningContainer,
                    contentColor = if (r.paymentStatus == "REFUNDED") NirogTokens.Success else NirogTokens.Warning,
                )
            }
            SummaryRow("Package & Amount", "${r.packageName} · NPR ${r.amountPaisa / 100}")
            SummaryRow("Provider", r.provider)
            if (!r.refundReason.isNullOrBlank()) Text("Reason: ${r.refundReason}", style = MaterialTheme.typography.bodySmall)
            if (r.paymentStatus == "REFUND_REQUESTED") {
                PrimaryButton("Mark Refunded", onClick = { vm.settleRefund(r.paymentId, "Settled via admin console") }, loading = s.busy)
            }
        }
    }
}

@Composable
private fun AdminCatalogTab(s: AdminUiState, vm: AdminViewModel) {
    var editingPkg by remember { mutableStateOf<AdminPackageItem?>(null) }
    var creatingPkg by remember { mutableStateOf(false) }
    var editingSlot by remember { mutableStateOf<AdminSlotItem?>(null) }

    PrimaryButton("+ Create Package", onClick = { creatingPkg = true })
    s.packages.forEach { pkg ->
        InfoCard {
            SummaryRow(pkg.name, "NPR ${pkg.priceNpr}")
            Text("Fasting: ${pkg.fastingHours}h · ${pkg.includedTests.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
            SecondaryButton("Edit Package", onClick = { editingPkg = pkg })
        }
    }

    Text("Upcoming Slot Capacities", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    s.slots.take(18).forEach { slot ->
        InfoCard {
            SummaryRow("${slot.city} · ${slot.dateIso} (${slot.label})", "${slot.bookedCount}/${slot.capacity} booked")
            SecondaryButton("Update Capacity", onClick = { editingSlot = slot })
        }
    }

    if (creatingPkg || editingPkg != null) {
        val existing = editingPkg
        var id by remember(existing?.id) { mutableStateOf(existing?.id ?: "p-custom") }
        var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
        var price by remember(existing?.id) { mutableStateOf(existing?.priceNpr?.toString() ?: "5000") }
        var fasting by remember(existing?.id) { mutableStateOf(existing?.fastingHours?.toString() ?: "8") }
        var desc by remember(existing?.id) { mutableStateOf(existing?.description.orEmpty()) }
        var tests by remember(existing?.id) { mutableStateOf(existing?.includedTests?.joinToString(", ").orEmpty()) }

        Dialog(onDismissRequest = { creatingPkg = false; editingPkg = null }) {
            Surface(shape = RoundedCornerShape(NirogTokens.DialogRadius), color = NirogTokens.DialogSurface) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (existing == null) "Create Package" else "Edit Package", fontWeight = FontWeight.Bold)
                    if (existing == null) OutlinedTextField(id, { id = it }, label = { Text("Package ID (e.g. p-heart)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(price, { price = it.filter(Char::isDigit) }, label = { Text("NPR") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                        OutlinedTextField(fasting, { fasting = it.filter(Char::isDigit) }, label = { Text("Fasting hrs") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(desc, { desc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(tests, { tests = it }, label = { Text("Tests (comma-separated)") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SecondaryButton("Cancel", { creatingPkg = false; editingPkg = null }, modifier = Modifier.weight(1f))
                        PrimaryButton("Save", enabled = name.isNotBlank() && (price.toIntOrNull() ?: 0) > 0 && tests.isNotBlank(), onClick = {
                            vm.savePackage(id, existing == null, name, price.toInt(), fasting.toIntOrNull() ?: 0, desc, tests)
                            creatingPkg = false; editingPkg = null
                        }, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }

    editingSlot?.let { slot ->
        var cap by remember(slot.id) { mutableStateOf(slot.capacity.toString()) }
        AlertDialog(
            onDismissRequest = { editingSlot = null },
            containerColor = NirogTokens.DialogSurface,
            title = { Text("${slot.city} ${slot.dateIso} ${slot.label}", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(cap, { cap = it.filter(Char::isDigit) }, label = { Text("Capacity (min ${slot.bookedCount})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            },
            confirmButton = {
                TextButton(enabled = (cap.toIntOrNull() ?: 0) >= slot.bookedCount.coerceAtLeast(1), onClick = {
                    vm.updateSlotCapacity(slot.id, cap.toInt())
                    editingSlot = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingSlot = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AdminAuditTab(s: AdminUiState) {
    val fmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.US) }
    if (s.auditLogs.isEmpty()) {
        InfoCard { Text("No audit events recorded yet.", color = NirogTokens.SecondaryText) }
        return
    }
    s.auditLogs.forEach { log ->
        InfoCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    formatAdminLabel(log.action),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Text(fmt.format(Date(log.createdAtMs)), style = MaterialTheme.typography.bodySmall, color = NirogTokens.SecondaryText)
            }
            SummaryRow("Actor", "${log.actorName ?: "System"} (${log.actorRole})")
            SummaryRow("Target", "${log.targetType}:${log.targetId.take(12)}")
            if (log.reason.isNotBlank()) Text("Reason: ${log.reason}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun formatAdminLabel(raw: String): String =
    raw.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }

private fun formatAdminBookingStatus(status: String): Triple<String, Color, Color> = when (status) {
    "PAID" -> Triple("Needs picker", NirogTokens.MarigoldContainer, NirogTokens.Warning)
    "PICKER_ASSIGNED" -> Triple("Picker assigned", NirogTokens.MintSurface, NirogTokens.Primary)
    "SAMPLE_COLLECTED", "AT_LAB" -> Triple(formatAdminLabel(status), NirogTokens.MintSurface, NirogTokens.Primary)
    "TESTING", "AWAITING_VERIFICATION" -> Triple(formatAdminLabel(status), NirogTokens.WarningContainer, NirogTokens.Warning)
    "DOCTOR_REVIEW", "COMPLETED" -> Triple(formatAdminLabel(status), NirogTokens.SuccessContainer, NirogTokens.Success)
    "PATIENT_NO_SHOW", "CORRECTION_REQUIRED", "CANCELLED" -> Triple(formatAdminLabel(status), NirogTokens.UrgentContainer, NirogTokens.Urgent)
    else -> Triple(formatAdminLabel(status), NirogTokens.MintSurface, NirogTokens.Primary)
}
