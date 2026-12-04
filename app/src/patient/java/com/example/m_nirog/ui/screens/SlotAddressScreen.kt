package com.example.m_nirog.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.m_nirog.models.City
import com.example.m_nirog.ui.components.AnimatedNprText
import com.example.m_nirog.ui.components.BookingStepProgress
import com.example.m_nirog.ui.components.ErrorText
import com.example.m_nirog.ui.components.NirogScaffold
import com.example.m_nirog.ui.components.PrimaryButton
import com.example.m_nirog.ui.components.SelectionPill
import com.example.m_nirog.ui.components.StickyActionBar
import com.example.m_nirog.ui.design.NirogTokens
import com.example.m_nirog.ui.viewmodels.BookingViewModel
import com.example.m_nirog.ui.viewmodels.ProfileViewModel

@Composable
fun SlotAddressScreen(
    vm: BookingViewModel,
    profileVm: ProfileViewModel,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    val s by vm.state.collectAsState()
    val profileState by profileVm.state.collectAsState()

    LaunchedEffect(Unit) {
        vm.loadDays()
        profileVm.load()
    }

    val allSaved = profileState.profile.addresses
    val matchingSaved = if (s.city != null) {
        allSaved.filter { it.city == s.city }
    } else {
        allSaved
    }

    val pkg = s.selectedPackage
    val slotSummary = listOfNotNull(
        s.city?.label,
        s.day?.label,
        s.slot?.label,
    ).joinToString(" · ")

    NirogScaffold(
        title = "Date, time and address",
        onBack = onBack,
        bottomBar = {
            StickyActionBar {
                ErrorText(s.error, onRetry = { vm.loadDays() })
                if (pkg != null || slotSummary.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            if (pkg != null) {
                                Text(
                                    pkg.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = NirogTokens.DeepText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = slotSummary.ifBlank { "Select city, date & time slot" },
                                style = MaterialTheme.typography.bodySmall,
                                color = NirogTokens.SecondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (pkg != null) {
                            AnimatedNprText(pricePaisa = pkg.pricePaisa)
                        }
                    }
                }
                PrimaryButton("Continue", onContinue, enabled = s.canContinue)
            }
        },
    ) {
        BookingStepProgress(step = 2, label = "Date, slot & address")
        Text("City", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            City.entries.forEach { c ->
                SelectionPill(
                    label = c.label,
                    selected = s.city == c,
                    onClick = { vm.setCity(c) },
                )
            }
        }

        Text("Date", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            s.days.forEach { d ->
                SelectionPill(
                    label = d.label,
                    selected = s.day == d,
                    onClick = { vm.setDay(d) },
                )
            }
        }

        Text("Time slot", style = MaterialTheme.typography.titleSmall)
        if (s.city == null || s.day == null) {
            Text(
                "Choose a city and date first.",
                style = MaterialTheme.typography.bodySmall,
                color = NirogTokens.SecondaryText,
            )
        } else {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                s.slots.forEach { slot ->
                    SelectionPill(
                        label = if (slot.isFull) "${slot.label} · Full" else slot.label,
                        selected = s.slot?.id == slot.id,
                        enabled = !slot.isFull,
                        onClick = { vm.setSlot(slot) },
                    )
                }
            }
        }

        if (allSaved.isNotEmpty()) {
            Text("Saved addresses", style = MaterialTheme.typography.titleSmall)
            if (matchingSaved.isEmpty() && s.city != null) {
                Text(
                    "No saved addresses for ${s.city!!.label} yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NirogTokens.SecondaryText,
                )
            } else {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    matchingSaved.forEach { addr ->
                        val isSelected = s.city == addr.city && s.address.trim() == addr.street.trim()
                        val chipLabel = if (s.city == null) "${addr.city.label} · ${addr.street}" else addr.street
                        SelectionPill(
                            label = chipLabel,
                            selected = isSelected,
                            onClick = {
                                if (s.city != addr.city) {
                                    vm.setCity(addr.city)
                                }
                                vm.setAddress(addr.street)
                            },
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = s.address,
            onValueChange = vm::setAddress,
            label = { Text("Home pickup address") },
            placeholder = { Text("Street, area, landmark") },
            shape = RoundedCornerShape(NirogTokens.InputRadius),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
