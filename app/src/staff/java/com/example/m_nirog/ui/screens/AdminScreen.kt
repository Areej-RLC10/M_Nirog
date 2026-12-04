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
import androidx.compose.foundation.background
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.m_nirog.models.AdminBookingItem
import com.example.m_nirog.models.AdminSlotItem
import com.example.m_nirog.models.AdminUserItem
import com.example.m_nirog.models.AdminRefundItem
import com.example.m_nirog.ui.components.AnimatedNprText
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
import androidx.core.content.FileProvider
import com.example.m_nirog.ui.components.StaffLiveSyncEffect
import com.example.m_nirog.ui.components.StaffPdfViewerDialog
import com.example.m_nirog.ui.components.SummaryRow
import com.example.m_nirog.ui.design.NirogTokens
import com.example.m_nirog.ui.viewmodels.AdminPackageItem
import com.example.m_nirog.ui.viewmodels.AdminUiState
import com.example.m_nirog.ui.viewmodels.AdminViewModel
import java.io.File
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
    StaffLiveSyncEffect { vm.loadAll(silent = true) }

    NirogScaffold(
        title = "Admin Control",
        showBrand = true,
        isRefreshing = s.busy,
        onRefresh = vm::loadAll,
        actions = {
            TextButton(onClick = onSignOut) { Text("Sign out") }
        },
    ) {
        AdminKpiSummaryCard(s)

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
private fun AdminKpiSummaryCard(s: AdminUiState) {
    val activeBookings = s.bookings.count {
        it.status !in setOf("COMPLETED", "CANCELLED", "EXPIRED", "PATIENT_NO_SHOW")
    }
    val settledNpr = s.bookings.filter { it.paymentStatus == "COMPLETED" }.sumOf { it.totalNpr }
    val pendingRefunds = s.refunds.count { it.paymentStatus == "REFUND_REQUESTED" }
    val unassignedPaid = s.bookings.count { it.status == "PAID" }

    InfoCard {
        Text("Operations Overview", fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KpiTile(
                label = "Active Queue",
                valueText = "$activeBookings / ${s.bookings.size}",
                modifier = Modifier.weight(1f),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(NirogTokens.SmallRadius))
                    .background(NirogTokens.HeroMint)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text("Paid Revenue", style = MaterialTheme.typography.labelSmall, color = NirogTokens.SecondaryText)
                AnimatedNprText(
                    pricePaisa = settledNpr * 100,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = NirogTokens.PrimaryDeep,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KpiTile(
                label = "Pending Refunds",
                valueText = pendingRefunds.toString(),
                highlight = pendingRefunds > 0,
                modifier = Modifier.weight(1f),
            )
            KpiTile(
                label = "Needs Picker",
                valueText = unassignedPaid.toString(),
                highlight = unassignedPaid > 0,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun KpiTile(
    label: String,
    valueText: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(NirogTokens.SmallRadius))
            .background(if (highlight) NirogTokens.MarigoldContainer else NirogTokens.HeroMint)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = NirogTokens.SecondaryText)
        Text(
            text = valueText,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = if (highlight) NirogTokens.Warning else NirogTokens.DeepText,
        )
    }
}

@Composable
private fun AdminStaffTab(s: AdminUiState, vm: AdminViewModel) {
    var showCreate by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<AdminUserItem?>(null) }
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
            if (u.role != "PATIENT") SummaryRow("City", u.city.ifBlank { "All Cities" })
            if (u.nmcNumber.isNotBlank()) SummaryRow("NMC", u.nmcNumber)
            val canEdit = u.role != "PATIENT" && (u.role != "ADMIN" || s.session.isOwner || u.id == s.session.userId)
            val canToggle = u.id != s.session.userId && !u.isOwner && (u.role != "ADMIN" || s.session.isOwner)
            if (canEdit && canToggle) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    SecondaryButton("Edit Details", { editTarget = u }, modifier = Modifier.weight(1f))
                    SecondaryButton(
                        text = if (u.isActive) "Deactivate" else "Reactivate",
                        urgent = u.isActive,
                        onClick = { toggleTarget = u },
                        modifier = Modifier.weight(1f),
                    )
                }
            } else if (canEdit) {
                SecondaryButton("Edit Details", { editTarget = u })
            } else if (canToggle && u.role != "PATIENT") {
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
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        roles.chunked(3).forEach { rowRoles ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                rowRoles.forEach { r -> SelectionPill(r, role == r, { role = r }) }
                            }
                        }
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

    editTarget?.let { target ->
        var fullName by remember(target.id) { mutableStateOf(target.fullName) }
        var role by remember(target.id) { mutableStateOf(target.role) }
        var city by remember(target.id) { mutableStateOf(target.city) }
        var nmc by remember(target.id) { mutableStateOf(target.nmcNumber) }
        val canEditRole = !target.isOwner && (target.role != "ADMIN" || s.session.isOwner)
        val roles = if (s.session.isOwner) listOf("PICKER", "DISPATCHER", "LAB", "DOCTOR", "ADMIN") else listOf("PICKER", "DISPATCHER", "LAB", "DOCTOR")
        val nmcTrim = nmc.trim()
        val nmcInvalid = role == "DOCTOR" && (nmcTrim.length < 3 || nmcTrim.any { !it.isDigit() })

        Dialog(onDismissRequest = { editTarget = null }) {
            Surface(shape = RoundedCornerShape(NirogTokens.DialogRadius), color = NirogTokens.DialogSurface) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Edit Staff User", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(target.phone, style = MaterialTheme.typography.bodySmall, color = NirogTokens.SecondaryText)
                    OutlinedTextField(
                        fullName,
                        { fullName = it },
                        label = { Text("Full Name") },
                        isError = fullName.isBlank(),
                        singleLine = true,
                        shape = RoundedCornerShape(NirogTokens.InputRadius),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (canEditRole) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            roles.chunked(3).forEach { rowRoles ->
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    rowRoles.forEach { r -> SelectionPill(r, role == r, { role = r }) }
                                }
                            }
                        }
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
                        SecondaryButton("Cancel", { editTarget = null }, modifier = Modifier.weight(1f))
                        PrimaryButton(
                            text = "Save",
                            enabled = fullName.isNotBlank() && !nmcInvalid,
                            onClick = {
                                vm.editStaff(target.id, fullName, role, city, nmc)
                                editTarget = null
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
    val context = LocalContext.current
    var reportTarget by remember { mutableStateOf<AdminBookingItem?>(null) }
    var reassignTarget by remember { mutableStateOf<AdminBookingItem?>(null) }
    var reasonTarget by remember { mutableStateOf<Pair<AdminBookingItem, String>?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf("ALL") }
    var cityFilter by rememberSaveable { mutableStateOf("ALL") }

    SearchFilterBar(
        query = query,
        onQueryChange = { query = it },
        placeholder = "Search by patient, phone, package, city, or ID",
    )

    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SelectionPill("All", statusFilter == "ALL", { statusFilter = "ALL" })
        SelectionPill("Needs Picker", statusFilter == "PAID", { statusFilter = "PAID" })
        SelectionPill("Active", statusFilter == "ACTIVE", { statusFilter = "ACTIVE" })
        SelectionPill("Completed", statusFilter == "COMPLETED", { statusFilter = "COMPLETED" })
        SelectionPill("Cancelled / Issues", statusFilter == "ISSUES", { statusFilter = "ISSUES" })
    }

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SelectionPill("All Cities", cityFilter == "ALL", { cityFilter = "ALL" })
        SelectionPill("Kathmandu", cityFilter == "KTM", { cityFilter = "KTM" })
        SelectionPill("Pokhara", cityFilter == "PKR", { cityFilter = "PKR" })
    }

    val q = query.trim().lowercase()
    val filteredBookings = s.bookings.filter { b ->
        val matchesStatus = when (statusFilter) {
            "PAID" -> b.status == "PAID"
            "ACTIVE" -> b.status !in setOf("COMPLETED", "CANCELLED", "EXPIRED", "PATIENT_NO_SHOW")
            "COMPLETED" -> b.status == "COMPLETED"
            "ISSUES" -> b.status in setOf("CANCELLED", "EXPIRED", "PATIENT_NO_SHOW", "RECOLLECTION_REQUIRED", "CORRECTION_REQUIRED")
            else -> true
        }
        val matchesCity = cityFilter == "ALL" || b.city.equals(cityFilter, ignoreCase = true)
        val matchesQuery = q.isEmpty() ||
            b.id.lowercase().contains(q) ||
            b.patientName.lowercase().contains(q) ||
            b.patientPhone.lowercase().contains(q) ||
            b.packageName.lowercase().contains(q) ||
            b.city.lowercase().contains(q) ||
            b.addressLine.lowercase().contains(q) ||
            b.pickerName.orEmpty().lowercase().contains(q)
        matchesStatus && matchesCity && matchesQuery
    }

    SecondaryButton(
        text = "Export CSV (${filteredBookings.size})",
        onClick = { exportBookingsCsv(context, filteredBookings) },
    )

    if (filteredBookings.isEmpty()) {
        InfoCard { Text("No matching bookings found.", color = NirogTokens.SecondaryText) }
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
            val canOverride = b.status !in setOf("COMPLETED", "CANCELLED", "EXPIRED", "PENDING_PAYMENT")
            if (canOverride) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    SecondaryButton("Audited Report", { reportTarget = b }, modifier = Modifier.weight(1f))
                    SecondaryButton("Reassign", { reassignTarget = b }, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    SecondaryButton("Force Recollect", { reasonTarget = b to "RECOLLECT" }, modifier = Modifier.weight(1f))
                    SecondaryButton("Cancel & Refund", { reasonTarget = b to "REFUND" }, urgent = true, modifier = Modifier.weight(1f))
                }
            } else if (b.status != "PENDING_PAYMENT") {
                SecondaryButton("Audited Report", { reportTarget = b })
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
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("ALL") }
    var settleTarget by remember { mutableStateOf<AdminRefundItem?>(null) }

    SearchFilterBar(
        query = query,
        onQueryChange = { query = it },
        placeholder = "Search refunds by patient, phone, pidx, or reason",
    )
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SelectionPill("All (${s.refunds.size})", filter == "ALL", { filter = "ALL" })
        SelectionPill("Pending (${s.refunds.count { it.paymentStatus == "REFUND_REQUESTED" }})", filter == "PENDING", { filter = "PENDING" })
        SelectionPill("Settled (${s.refunds.count { it.paymentStatus == "REFUNDED" }})", filter == "SETTLED", { filter = "SETTLED" })
    }

    val q = query.trim().lowercase()
    val filtered = s.refunds.filter { r ->
        val matchesStatus = when (filter) {
            "PENDING" -> r.paymentStatus == "REFUND_REQUESTED"
            "SETTLED" -> r.paymentStatus == "REFUNDED"
            else -> true
        }
        val matchesQuery = q.isEmpty() ||
            r.patientName.lowercase().contains(q) ||
            r.patientPhone.lowercase().contains(q) ||
            r.packageName.lowercase().contains(q) ||
            r.pidx.orEmpty().lowercase().contains(q) ||
            r.refundReason.orEmpty().lowercase().contains(q)
        matchesStatus && matchesQuery
    }

    if (filtered.isEmpty()) {
        InfoCard { Text("No refund requests or settled refunds.", color = NirogTokens.SecondaryText) }
    } else {
        filtered.forEach { r ->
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
                if (!r.pidx.isNullOrBlank()) SummaryRow("Khalti pidx", r.pidx)
                if (!r.refundReason.isNullOrBlank()) Text("Reason / Ref: ${r.refundReason}", style = MaterialTheme.typography.bodySmall)
                if (r.paymentStatus == "REFUND_REQUESTED") {
                    PrimaryButton("Mark Refunded", onClick = { settleTarget = r }, loading = s.busy)
                }
            }
        }
    }

    settleTarget?.let { r ->
        var note by remember(r.paymentId) { mutableStateOf("Settled via Khalti portal") }
        AlertDialog(
            onDismissRequest = { settleTarget = null },
            containerColor = NirogTokens.DialogSurface,
            title = { Text("Confirm Refund Settlement", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${r.patientName} · NPR ${r.amountPaisa / 100}", style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Khalti / Bank Reference or Note") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = note.isNotBlank(),
                    onClick = {
                        vm.settleRefund(r.paymentId, note)
                        settleTarget = null
                    },
                ) { Text("Mark Refunded") }
            },
            dismissButton = {
                TextButton(onClick = { settleTarget = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun AdminCatalogTab(s: AdminUiState, vm: AdminViewModel) {
    var editingPkg by remember { mutableStateOf<AdminPackageItem?>(null) }
    var creatingPkg by remember { mutableStateOf(false) }
    var editingSlot by remember { mutableStateOf<AdminSlotItem?>(null) }
    var slotCityFilter by rememberSaveable { mutableStateOf("ALL") }
    var slotQuery by rememberSaveable { mutableStateOf("") }
    var showAllSlots by rememberSaveable { mutableStateOf(false) }
    var showCloseDayDialog by remember { mutableStateOf(false) }
    var showGenerateSlotsDialog by remember { mutableStateOf(false) }

    PrimaryButton("+ Create Package", onClick = { creatingPkg = true })
    s.packages.forEach { pkg ->
        InfoCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(pkg.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(end = 8.dp))
                MetadataPill(
                    text = if (pkg.isActive) "Active" else "Hidden",
                    containerColor = if (pkg.isActive) NirogTokens.SuccessContainer else NirogTokens.MarigoldContainer,
                    contentColor = if (pkg.isActive) NirogTokens.Success else NirogTokens.DeepText,
                )
            }
            SummaryRow("Price", "NPR ${pkg.priceNpr}")
            Text("Fasting: ${pkg.fastingHours}h · ${pkg.includedTests.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SecondaryButton("Edit", onClick = { editingPkg = pkg }, modifier = Modifier.weight(1f))
                SecondaryButton(
                    text = if (pkg.isActive) "Hide" else "Activate",
                    urgent = pkg.isActive,
                    onClick = { vm.togglePackageActive(pkg.id, !pkg.isActive) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    Text("Upcoming Slot Capacities", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        SecondaryButton(
            text = "Close Full Day",
            urgent = true,
            onClick = { showCloseDayDialog = true },
            modifier = Modifier.weight(1f),
        )
        SecondaryButton(
            text = "Generate Slots",
            onClick = { showGenerateSlotsDialog = true },
            modifier = Modifier.weight(1f),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SelectionPill("All Cities", slotCityFilter == "ALL", { slotCityFilter = "ALL" })
        SelectionPill("Kathmandu", slotCityFilter == "KTM", { slotCityFilter = "KTM" })
        SelectionPill("Pokhara", slotCityFilter == "PKR", { slotCityFilter = "PKR" })
    }
    SearchFilterBar(
        query = slotQuery,
        onQueryChange = { slotQuery = it },
        placeholder = "Search slots by date (YYYY-MM-DD) or time",
    )
    val sq = slotQuery.trim().lowercase()
    val filteredSlots = s.slots.filter { slot ->
        (slotCityFilter == "ALL" || slot.city == slotCityFilter) &&
            (sq.isEmpty() || slot.dateIso.lowercase().contains(sq) || slot.label.lowercase().contains(sq))
    }
    val visibleSlots = if (showAllSlots || sq.isNotEmpty()) filteredSlots else filteredSlots.take(18)
    visibleSlots.forEach { slot ->
        InfoCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${slot.city} · ${slot.dateIso} (${slot.label})",
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                MetadataPill(
                    text = if (slot.capacity == 0) "Closed" else "${slot.bookedCount}/${slot.capacity} booked",
                    containerColor = if (slot.capacity == 0) NirogTokens.UrgentContainer else NirogTokens.MintSurface,
                    contentColor = if (slot.capacity == 0) NirogTokens.Urgent else NirogTokens.Primary,
                )
            }
            SecondaryButton("Update Capacity", onClick = { editingSlot = slot })
        }
    }
    if (sq.isEmpty() && filteredSlots.size > 18) {
        SecondaryButton(
            text = if (showAllSlots) "Show fewer slots" else "Show all ${filteredSlots.size} upcoming slots",
            onClick = { showAllSlots = !showAllSlots },
        )
    }

    if (creatingPkg || editingPkg != null) {
        val existing = editingPkg
        var id by remember(existing?.id) { mutableStateOf(existing?.id ?: "p-custom") }
        var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
        var price by remember(existing?.id) { mutableStateOf(existing?.priceNpr?.toString() ?: "5000") }
        var fasting by remember(existing?.id) { mutableStateOf(existing?.fastingHours?.toString() ?: "8") }
        var desc by remember(existing?.id) { mutableStateOf(existing?.description.orEmpty()) }
        var tests by remember(existing?.id) { mutableStateOf(existing?.includedTests?.joinToString(", ").orEmpty()) }
        var pkgActive by remember(existing?.id) { mutableStateOf(existing?.isActive ?: true) }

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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Visible & bookable by patients", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = pkgActive, onCheckedChange = { pkgActive = it })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SecondaryButton("Cancel", { creatingPkg = false; editingPkg = null }, modifier = Modifier.weight(1f))
                        PrimaryButton("Save", enabled = name.isNotBlank() && (price.toIntOrNull() ?: 0) > 0 && tests.isNotBlank(), onClick = {
                            vm.savePackage(id, existing == null, name, price.toInt(), fasting.toIntOrNull() ?: 0, desc, tests, pkgActive)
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
                TextButton(enabled = (cap.toIntOrNull() ?: -1) >= slot.bookedCount, onClick = {
                    vm.updateSlotCapacity(slot.id, cap.toInt())
                    editingSlot = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingSlot = null }) { Text("Cancel") } },
        )
    }

    if (showCloseDayDialog) {
        val tomorrowIso = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(System.currentTimeMillis() + 86_400_000L)) }
        var dateIso by remember { mutableStateOf(tomorrowIso) }
        var dayCity by remember { mutableStateOf("ALL") }
        var reason by remember { mutableStateOf("Public holiday") }
        val dateValid = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(dateIso.trim())
        Dialog(onDismissRequest = { showCloseDayDialog = false }) {
            Surface(shape = RoundedCornerShape(NirogTokens.DialogRadius), color = NirogTokens.DialogSurface) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Close Full Day / Holiday", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("Closes all 3 time windows for that date (existing bookings stay intact).", style = MaterialTheme.typography.bodySmall, color = NirogTokens.SecondaryText)
                    OutlinedTextField(
                        dateIso,
                        { dateIso = it },
                        label = { Text("Date (YYYY-MM-DD)") },
                        isError = !dateValid,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SelectionPill("All Cities", dayCity == "ALL", { dayCity = "ALL" })
                        SelectionPill("KTM", dayCity == "KTM", { dayCity = "KTM" })
                        SelectionPill("PKR", dayCity == "PKR", { dayCity = "PKR" })
                    }
                    OutlinedTextField(
                        reason,
                        { reason = it },
                        label = { Text("Audit Reason") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SecondaryButton("Cancel", { showCloseDayDialog = false }, modifier = Modifier.weight(1f))
                        PrimaryButton(
                            text = "Close Day",
                            enabled = dateValid && reason.isNotBlank(),
                            onClick = {
                                vm.closeDaySlots(dateIso, dayCity, reason)
                                showCloseDayDialog = false
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }

    if (showGenerateSlotsDialog) {
        val tomorrowIso = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(System.currentTimeMillis() + 86_400_000L)) }
        var startDateIso by remember { mutableStateOf(tomorrowIso) }
        var daysStr by remember { mutableStateOf("14") }
        var capStr by remember { mutableStateOf("6") }
        var genCity by remember { mutableStateOf("ALL") }
        val dateValid = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(startDateIso.trim())
        val daysVal = daysStr.toIntOrNull() ?: 0
        val capVal = capStr.toIntOrNull() ?: 0
        Dialog(onDismissRequest = { showGenerateSlotsDialog = false }) {
            Surface(shape = RoundedCornerShape(NirogTokens.DialogRadius), color = NirogTokens.DialogSurface) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Generate Upcoming Slots", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("Adds missing slots only; closed or edited slots are preserved.", style = MaterialTheme.typography.bodySmall, color = NirogTokens.SecondaryText)
                    OutlinedTextField(
                        startDateIso,
                        { startDateIso = it },
                        label = { Text("Start Date (YYYY-MM-DD)") },
                        isError = !dateValid,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            daysStr,
                            { daysStr = it.filter(Char::isDigit) },
                            label = { Text("Days (1-30)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            isError = daysVal !in 1..30,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            capStr,
                            { capStr = it.filter(Char::isDigit) },
                            label = { Text("Capacity") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            isError = capVal !in 1..50,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SelectionPill("All Cities", genCity == "ALL", { genCity = "ALL" })
                        SelectionPill("KTM", genCity == "KTM", { genCity = "KTM" })
                        SelectionPill("PKR", genCity == "PKR", { genCity = "PKR" })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SecondaryButton("Cancel", { showGenerateSlotsDialog = false }, modifier = Modifier.weight(1f))
                        PrimaryButton(
                            text = "Generate",
                            enabled = dateValid && daysVal in 1..30 && capVal in 1..50,
                            onClick = {
                                vm.generateSlots(startDateIso, daysVal, capVal, genCity)
                                showGenerateSlotsDialog = false
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

private fun exportBookingsCsv(context: Context, bookings: List<AdminBookingItem>) {
    if (bookings.isEmpty()) {
        Toast.makeText(context, "No matching bookings to export.", Toast.LENGTH_SHORT).show()
        return
    }
    val quoteChar = '"'
    fun csvCell(value: String): String = "$quoteChar${value.replace(quoteChar.toString(), "$quoteChar$quoteChar")}$quoteChar"
    val sb = StringBuilder()
    sb.appendLine("Booking ID,Patient Name,Phone,Package,City,Date,Time Slot,Address,Total NPR,Status,Picker,Payment Provider,Payment Status,Recollections")
    bookings.forEach { b ->
        sb.appendLine(
            listOf(
                b.id,
                b.patientName,
                b.patientPhone,
                b.packageName,
                b.city,
                b.dateLabel,
                b.slotLabel,
                b.addressLine,
                b.totalNpr.toString(),
                b.status,
                b.pickerName.orEmpty(),
                b.paymentProvider.orEmpty(),
                b.paymentStatus.orEmpty(),
                b.recollectionCount.toString(),
            ).joinToString(",") { csvCell(it) },
        )
    }
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val file = File(context.cacheDir, "mnirog_bookings_$stamp.csv")
    file.writeText(sb.toString())
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val share = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_SUBJECT, "M-Nirog Bookings Export")
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(share, "Export Bookings CSV"))
}

@Composable
private fun AdminAuditTab(s: AdminUiState) {
    val fmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.US) }
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("ALL") }

    SearchFilterBar(
        query = query,
        onQueryChange = { query = it },
        placeholder = "Search logs by action, actor, target, or reason",
    )
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SelectionPill("All", category == "ALL", { category = "ALL" })
        SelectionPill("Staff", category == "USER", { category = "USER" })
        SelectionPill("Bookings", category == "BOOKING", { category = "BOOKING" })
        SelectionPill("Refunds", category == "PAYMENT", { category = "PAYMENT" })
        SelectionPill("Catalog", category == "CATALOG", { category = "CATALOG" })
    }

    val q = query.trim().lowercase()
    val filteredLogs = s.auditLogs.filter { log ->
        val matchesCategory = when (category) {
            "USER" -> log.targetType == "USER"
            "BOOKING" -> log.targetType in setOf("BOOKING", "REPORT")
            "PAYMENT" -> log.targetType == "PAYMENT" || "REFUND" in log.action
            "CATALOG" -> log.targetType in setOf("PACKAGE", "SLOT")
            else -> true
        }
        val matchesQuery = q.isEmpty() ||
            log.action.lowercase().contains(q) ||
            log.actorName.orEmpty().lowercase().contains(q) ||
            log.actorRole.lowercase().contains(q) ||
            log.targetType.lowercase().contains(q) ||
            log.targetId.lowercase().contains(q) ||
            log.reason.lowercase().contains(q)
        matchesCategory && matchesQuery
    }

    if (filteredLogs.isEmpty()) {
        InfoCard { Text("No matching audit events found.", color = NirogTokens.SecondaryText) }
        return
    }
    filteredLogs.forEach { log ->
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
