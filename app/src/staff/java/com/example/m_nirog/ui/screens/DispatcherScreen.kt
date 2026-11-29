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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.m_nirog.models.DispatcherBooking
import com.example.m_nirog.ui.components.ErrorText
import com.example.m_nirog.ui.components.InfoCard
import com.example.m_nirog.ui.components.MetadataPill
import com.example.m_nirog.ui.components.NirogIcons
import com.example.m_nirog.ui.components.NirogScaffold
import com.example.m_nirog.ui.components.PrimaryButton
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
    var assignTarget by remember { mutableStateOf<DispatcherBooking?>(null) }
    var recollectTarget by remember { mutableStateOf<DispatcherBooking?>(null) }

    LaunchedEffect(Unit) { vm.load() }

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

        ErrorText(s.error)
        if (!s.message.isNullOrBlank()) {
            InfoCard(containerColor = NirogTokens.HeroMint) {
                Text(s.message!!, color = NirogTokens.Primary, fontWeight = FontWeight.SemiBold)
            }
        }

        InfoCard(containerColor = NirogTokens.HeroMint) {
            Text("Active Pickers", fontWeight = FontWeight.Bold)
            if (s.overview.pickers.isEmpty()) {
                Text("No active pickers found for this filter.", style = MaterialTheme.typography.bodySmall)
            } else {
                s.overview.pickers.forEach { p ->
                    SummaryRow("${p.fullName} (${p.city.ifBlank { "All" }})", "${p.activePickups} open")
                }
            }
        }

        val visibleList = when (tab) {
            0 -> s.overview.unassignedBookings
            1 -> s.overview.activePickups
            else -> s.overview.noShowQueue
        }

        if (visibleList.isEmpty()) {
            InfoCard {
                Text("No bookings in this queue right now.", color = NirogTokens.SecondaryText)
            }
        } else {
            visibleList.forEach { b ->
                InfoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(b.patientName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        MetadataPill(
                            text = b.status,
                            containerColor = if (b.status == "PATIENT_NO_SHOW") NirogTokens.UrgentContainer else NirogTokens.MintSurface,
                            contentColor = if (b.status == "PATIENT_NO_SHOW") NirogTokens.Urgent else NirogTokens.Primary,
                        )
                    }
                    SummaryRow("Package", b.packageName)
                    SummaryRow("Slot", "${b.dateLabel} · ${b.slotLabel}")
                    SummaryRow("City & Address", "${b.city} · ${b.addressLine}")
                    if (!b.pickerName.isNullOrBlank()) {
                        SummaryRow("Assigned Picker", "${b.pickerName} (${b.pickupStatus ?: ""})")
                    }
                    if (!b.recollectionReason.isNullOrBlank()) {
                        Text("Note: ${b.recollectionReason}", color = NirogTokens.Warning, style = MaterialTheme.typography.bodySmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SecondaryButton(
                            text = "Call Patient",
                            onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${b.patientPhone}"))) }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        if (b.hasPhotoProof && !b.pickupId.isNullOrBlank()) {
                            SecondaryButton(
                                text = "Doorway Photo",
                                onClick = { vm.openNoShowPhoto(b.pickupId) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    if (tab == 2) {
                        PrimaryButton(
                            text = "Approve Free Recollection",
                            onClick = { recollectTarget = b },
                            loading = s.busy,
                        )
                        SecondaryButton(
                            text = "Reassign Picker",
                            onClick = { assignTarget = b },
                        )
                    } else {
                        PrimaryButton(
                            text = if (b.pickerId == null) "Assign Picker" else "Reassign Picker",
                            onClick = { assignTarget = b },
                            loading = s.busy,
                        )
                    }
                }
            }
        }
    }

    assignTarget?.let { booking ->
        val isReassign = booking.pickerId != null || booking.status in setOf("PICKER_ASSIGNED", "PATIENT_NO_SHOW")
        val cityPickers = s.overview.pickers.filter { it.city.isBlank() || it.city.equals(booking.city, ignoreCase = true) }
        var selectedPickerId by remember(booking.bookingId) { mutableStateOf(cityPickers.firstOrNull { it.id != booking.pickerId }?.id ?: cityPickers.firstOrNull()?.id.orEmpty()) }
        var reason by remember(booking.bookingId) { mutableStateOf("") }

        Dialog(onDismissRequest = { assignTarget = null }) {
            Surface(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (isReassign) "Reassign Picker" else "Assign Picker", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("${booking.patientName} · ${booking.city} (${booking.slotLabel})", style = MaterialTheme.typography.bodySmall)
                    if (cityPickers.isEmpty()) {
                        Text("No active pickers available in ${booking.city}.", color = NirogTokens.Urgent)
                    } else {
                        cityPickers.forEach { p ->
                            SelectionPill(
                                label = "${p.fullName} (${p.activePickups} active)",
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
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SecondaryButton("Cancel", { assignTarget = null }, modifier = Modifier.weight(1f))
                        PrimaryButton(
                            text = "Confirm",
                            enabled = selectedPickerId.isNotBlank() && (!isReassign || reason.isNotBlank()),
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
            title = { Text("Approve Recollection", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Note shown to patient") },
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
            title = "Doorway Photo Proof",
            bytes = s.photoBytes,
            loading = s.photoLoading,
            onDismiss = vm::closePhotoDialog,
        )
    }
}
