package com.example.m_nirog.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.example.m_nirog.ui.components.StaffLiveSyncEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.m_nirog.models.DispatcherBooking
import com.example.m_nirog.ui.components.EmptyStateCard
import com.example.m_nirog.ui.components.ErrorText
import com.example.m_nirog.ui.components.InfoCard
import com.example.m_nirog.ui.components.LoadingSkeletonCard
import com.example.m_nirog.ui.components.SuccessBanner
import com.example.m_nirog.ui.components.MetadataPill
import com.example.m_nirog.ui.components.NirogIcons
import com.example.m_nirog.ui.components.NirogScaffold
import com.example.m_nirog.ui.components.PrimaryButton
import com.example.m_nirog.ui.components.SearchFilterBar
import com.example.m_nirog.ui.components.SecondaryButton
import com.example.m_nirog.ui.components.SelectionPill
import com.example.m_nirog.ui.components.StaffImageBytesDialog
import com.example.m_nirog.ui.components.SummaryRow
import com.example.m_nirog.ui.design.NirogTokens
import com.example.m_nirog.ui.viewmodels.DispatcherViewModel

@Composable
fun DispatcherScreen(
    vm: DispatcherViewModel,
    onBack: (() -> Unit)? = null,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val s by vm.state.collectAsState()
    var tab by remember { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var assignTarget by remember { mutableStateOf<DispatcherBooking?>(null) }
    var recollectTarget by remember { mutableStateOf<DispatcherBooking?>(null) }

    LaunchedEffect(Unit) { vm.load() }
    StaffLiveSyncEffect { vm.load(silent = true) }

    NirogScaffold(
        title = "Dispatch Console",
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
        if (s.lockedCity.isBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SelectionPill("All Cities", s.selectedCity == "", { vm.setCityFilter("") })
                SelectionPill("Kathmandu", s.selectedCity == "KTM", { vm.setCityFilter("KTM") })
                SelectionPill("Pokhara", s.selectedCity == "PKR", { vm.setCityFilter("PKR") })
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SelectionPill("Unassigned (${s.overview.unassignedBookings.size})", tab == 0, { tab = 0 })
            SelectionPill("Active (${s.overview.activePickups.size})", tab == 1, { tab = 1 })
            SelectionPill("No-Show (${s.overview.noShowQueue.size})", tab == 2, { tab = 2 })
        }

        SearchFilterBar(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            placeholder = "Search patient, phone, area, or picker",
        )

        ErrorText(s.error, onRetry = vm::load)
        SuccessBanner(s.message, onDismiss = vm::clearFeedback)

        InfoCard(containerColor = NirogTokens.HeroMint) {
            Text("Active pickers", fontWeight = FontWeight.Bold)
            if (s.overview.pickers.isEmpty()) {
                Text("No active pickers found for this filter.", style = MaterialTheme.typography.bodySmall, color = NirogTokens.SecondaryText)
            } else {
                s.overview.pickers.forEach { p ->
                    SummaryRow("${p.fullName} (${p.city.ifBlank { "All" }})", "${p.activePickups} open")
                }
            }
        }

        val rawList = when (tab) {
            0 -> s.overview.unassignedBookings
            1 -> s.overview.activePickups
            else -> s.overview.noShowQueue
        }
        val q = searchQuery.trim().lowercase()
        val visibleList = if (q.isEmpty()) {
            rawList
        } else {
            rawList.filter { b ->
                b.patientName.lowercase().contains(q) ||
                    b.patientPhone.lowercase().contains(q) ||
                    b.addressLine.lowercase().contains(q) ||
                    b.packageName.lowercase().contains(q) ||
                    b.pickerName.orEmpty().lowercase().contains(q)
            }
        }

        if (s.busy && visibleList.isEmpty()) {
            LoadingSkeletonCard()
            LoadingSkeletonCard()
        } else if (visibleList.isEmpty()) {
            EmptyStateCard(
                icon = NirogIcons.Calendar,
                title = if (searchQuery.isNotBlank()) "No matching bookings" else "Queue is clear",
                body = if (searchQuery.isNotBlank()) {
                    "No bookings match \"$searchQuery\" in this tab."
                } else {
                    "No bookings in this queue right now. Switch tabs or refresh to check for new dispatches."
                },
                actionLabel = when {
                    searchQuery.isNotBlank() -> "Clear search"
                    tab != 0 -> "View unassigned"
                    else -> "Refresh queue"
                },
                onAction = {
                    when {
                        searchQuery.isNotBlank() -> searchQuery = ""
                        tab != 0 -> tab = 0
                        else -> vm.load()
                    }
                },
            )
        } else {
            Text(
                "${visibleList.size} booking(s) · Pull down to refresh",
                style = MaterialTheme.typography.bodySmall,
                color = NirogTokens.SecondaryText,
            )
            visibleList.forEach { b ->
                val (statusLabel, pillBg, pillFg) = formatBookingStatus(b.status)
                val assignedPicker = s.overview.pickers.firstOrNull { it.id == b.pickerId }
                val cityMismatch = assignedPicker != null &&
                    assignedPicker.city.isNotBlank() &&
                    !assignedPicker.city.equals(b.city, ignoreCase = true)

                InfoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = b.patientName,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        MetadataPill(
                            text = statusLabel,
                            containerColor = pillBg,
                            contentColor = pillFg,
                        )
                    }
                    SummaryRow("Package", b.packageName)
                    SummaryRow("Schedule", "${b.dateLabel} · ${b.slotLabel}")
                    SummaryRow("Address", "${b.addressLine}, ${b.city}")
                    if (!b.pickerName.isNullOrBlank()) {
                        val pickupLabel = formatPickupStatus(b.pickupStatus)
                        val pickerValue = if (pickupLabel.isNotBlank()) "${b.pickerName} ($pickupLabel)" else b.pickerName!!
                        SummaryRow("Assigned picker", pickerValue)
                    }
                    if (cityMismatch) {
                        Text(
                            "Cross-city assignment: picker is in ${assignedPicker!!.city}, booking is in ${b.city}.",
                            color = NirogTokens.Warning,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (!b.recollectionReason.isNullOrBlank()) {
                        Text("Note: ${b.recollectionReason}", color = NirogTokens.Warning, style = MaterialTheme.typography.bodySmall)
                    }

                    if (tab == 2) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            SecondaryButton(
                                text = "Call",
                                onClick = {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${b.patientPhone}"))) }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            if (b.hasPhotoProof && !b.pickupId.isNullOrBlank()) {
                                SecondaryButton(
                                    text = "Doorway photo",
                                    onClick = { vm.openNoShowPhoto(b.pickupId) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            SecondaryButton(
                                text = "Reassign",
                                onClick = { assignTarget = b },
                                modifier = Modifier.weight(1f),
                            )
                            PrimaryButton(
                                text = "Approve recollect",
                                onClick = { recollectTarget = b },
                                loading = s.busy,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            SecondaryButton(
                                text = "Call",
                                onClick = {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${b.patientPhone}"))) }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            PrimaryButton(
                                text = if (b.pickerId == null) "Assign picker" else "Reassign",
                                onClick = { assignTarget = b },
                                loading = s.busy,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }

    assignTarget?.let { booking ->
        val isReassign = booking.pickerId != null || booking.status in setOf("PICKER_ASSIGNED", "PATIENT_NO_SHOW")
        val cityPickers = s.overview.pickers.filter { it.city.isBlank() || it.city.equals(booking.city, ignoreCase = true) }
        var selectedPickerId by remember(booking.bookingId) {
            mutableStateOf(
                cityPickers.firstOrNull { it.id != booking.pickerId }?.id
                    ?: cityPickers.firstOrNull()?.id.orEmpty()
            )
        }
        var reason by remember(booking.bookingId) { mutableStateOf("") }

        Dialog(onDismissRequest = { assignTarget = null }) {
            Surface(shape = RoundedCornerShape(NirogTokens.DialogRadius), color = NirogTokens.DialogSurface) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (isReassign) "Reassign picker" else "Assign picker", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("${booking.patientName} · ${booking.city} (${booking.slotLabel})", style = MaterialTheme.typography.bodySmall, color = NirogTokens.SecondaryText)
                    if (cityPickers.isEmpty()) {
                        Text("No active pickers available in ${booking.city}.", color = NirogTokens.Urgent)
                    } else {
                        cityPickers.forEach { p ->
                            val isCurrent = p.id == booking.pickerId
                            val label = if (isCurrent) "${p.fullName} (${p.activePickups} open · Current)" else "${p.fullName} (${p.activePickups} open)"
                            SelectionPill(
                                label = label,
                                selected = selectedPickerId == p.id,
                                onClick = { selectedPickerId = p.id },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    if (isReassign) {
                        OutlinedTextField(
                            value = reason,
                            onValueChange = { reason = it },
                            label = { Text("Reason for reassignment") },
                            shape = RoundedCornerShape(NirogTokens.SmallRadius),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    val samePickerBlocked = isReassign &&
                        booking.status != "PATIENT_NO_SHOW" &&
                        selectedPickerId == booking.pickerId
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SecondaryButton("Cancel", { assignTarget = null }, modifier = Modifier.weight(1f))
                        PrimaryButton(
                            text = "Confirm",
                            enabled = selectedPickerId.isNotBlank() && !samePickerBlocked && (!isReassign || reason.isNotBlank()),
                            onClick = {
                                vm.assignPicker(booking.bookingId, selectedPickerId, reason.takeIf { isReassign })
                                assignTarget = null
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }

    recollectTarget?.let { booking ->
        var reason by remember(booking.bookingId) { mutableStateOf("Patient unavailable; complimentary recollection approved") }
        AlertDialog(
            onDismissRequest = { recollectTarget = null },
            containerColor = NirogTokens.DialogSurface,
            title = { Text("Approve recollection", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Note shown to patient") },
                    shape = RoundedCornerShape(NirogTokens.SmallRadius),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = reason.isNotBlank(),
                    onClick = {
                        vm.approveNoShowRecollect(booking.bookingId, reason)
                        recollectTarget = null
                    },
                ) { Text("Approve") }
            },
            dismissButton = {
                TextButton(onClick = { recollectTarget = null }) { Text("Cancel") }
            },
        )
    }

    if (s.showPhotoDialog) {
        StaffImageBytesDialog(
            title = "Doorway photo proof",
            bytes = s.photoBytes,
            loading = s.photoLoading,
            onDismiss = vm::closePhotoDialog,
        )
    }
}

private fun formatBookingStatus(status: String): Triple<String, Color, Color> = when (status) {
    "PAID" -> Triple("Needs picker", NirogTokens.MarigoldContainer, NirogTokens.Warning)
    "PICKER_ASSIGNED" -> Triple("Picker assigned", NirogTokens.MintSurface, NirogTokens.Primary)
    "PICKER_ARRIVED", "AT_ADDRESS" -> Triple("At address", NirogTokens.WarningContainer, NirogTokens.Warning)
    "SAMPLE_COLLECTED" -> Triple("Sample collected", NirogTokens.SuccessContainer, NirogTokens.Success)
    "PATIENT_NO_SHOW" -> Triple("Patient no-show", NirogTokens.UrgentContainer, NirogTokens.Urgent)
    "RECOLLECTION_APPROVED" -> Triple("Recollection approved", NirogTokens.MintSurface, NirogTokens.Primary)
    else -> Triple(
        status.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() },
        NirogTokens.MintSurface,
        NirogTokens.Primary,
    )
}

private fun formatPickupStatus(status: String?): String = when (status) {
    null, "" -> ""
    "ASSIGNED" -> "Assigned"
    "ARRIVED" -> "At address"
    "COLLECTED" -> "Collected"
    "NO_SHOW" -> "No-show"
    else -> status.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
}
