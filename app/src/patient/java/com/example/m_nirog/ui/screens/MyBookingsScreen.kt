package com.example.m_nirog.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.m_nirog.R
import com.example.m_nirog.core.PdfHelper
import com.example.m_nirog.core.PdfPreviewDialog
import com.example.m_nirog.models.BookingStatus
import com.example.m_nirog.ui.components.ErrorText
import com.example.m_nirog.ui.components.HimalayanRidgeBackdrop
import com.example.m_nirog.ui.components.InfoCard
import com.example.m_nirog.ui.components.LoadingSkeletonCard
import com.example.m_nirog.ui.components.MetadataPill
import com.example.m_nirog.ui.components.NirogIcons
import com.example.m_nirog.ui.components.NirogScaffold
import com.example.m_nirog.ui.components.PrimaryButton
import com.example.m_nirog.ui.components.SecondaryButton
import com.example.m_nirog.ui.components.SummaryRow
import com.example.m_nirog.ui.design.NirogTokens
import com.example.m_nirog.ui.viewmodels.BookingsViewModel
import com.example.m_nirog.ui.viewmodels.ProfileViewModel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import com.example.m_nirog.models.HealthRecord

@Composable
fun MyBookingsScreen(
    vm: BookingsViewModel,
    profileVm: ProfileViewModel,
    onBookCheckup: () -> Unit,
    onOpenBooking: (String) -> Unit,
    onAddRecord: () -> Unit,
) {
    val context = LocalContext.current
    val bookingsState by vm.state.collectAsState()
    val profileState by profileVm.state.collectAsState()
    var selectedSegment by rememberSaveable { mutableIntStateOf(0) }
    var previewPdfUri by remember { mutableStateOf<Uri?>(null) }
    var recordToDelete by remember { mutableStateOf<HealthRecord?>(null) }

    LaunchedEffect(selectedSegment) {
        if (selectedSegment == 0) vm.load() else profileVm.load()
    }

    NirogScaffold(
        title = stringResource(R.string.my_bookings_title),
        isRefreshing = if (selectedSegment == 0) bookingsState.busy else profileState.refreshing,
        onRefresh = {
            if (selectedSegment == 0) vm.load() else profileVm.load()
        },
    ) {
        BookingsSectionSwitch(
            selectedIndex = selectedSegment,
            onSelect = { selectedSegment = it },
        )

        AnimatedContent(
            targetState = selectedSegment,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            label = "bookingsSegment",
        ) { segment ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (segment == 0) {
            ErrorText(bookingsState.error)
            if (bookingsState.busy && bookingsState.items.isEmpty()) {
                LoadingSkeletonCard()
                LoadingSkeletonCard()
            } else if (bookingsState.items.isEmpty()) {
                InfoCard(containerColor = NirogTokens.HeroMint) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(NirogTokens.InputRadius))
                            .background(NirogTokens.HeroMint),
                    ) {
                        HimalayanRidgeBackdrop(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(68.dp)
                                .align(Alignment.BottomCenter),
                        )
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(NirogTokens.MintSurface),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    NirogIcons.Calendar,
                                    contentDescription = null,
                                    tint = NirogTokens.Primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Text(
                                stringResource(R.string.no_bookings_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(stringResource(R.string.no_bookings_body), color = NirogTokens.SecondaryText)
                        }
                    }
                    PrimaryButton(stringResource(R.string.book_a_checkup), onBookCheckup)
                }
            } else {
                bookingsState.items.forEach { item ->
                    val (chipBg, chipFg) = when (item.status) {
                        BookingStatus.COMPLETED -> NirogTokens.SuccessContainer to NirogTokens.Success
                        BookingStatus.CANCELLED, BookingStatus.EXPIRED, BookingStatus.PATIENT_NO_SHOW ->
                            NirogTokens.UrgentContainer to NirogTokens.Urgent
                        BookingStatus.AWAITING_VERIFICATION, BookingStatus.RECOLLECTION_REQUIRED, BookingStatus.CORRECTION_REQUIRED ->
                            NirogTokens.WarningContainer to NirogTokens.Warning
                        else -> NirogTokens.MintSurface to NirogTokens.Primary
                    }
                    InfoCard(
                        modifier = Modifier
                            .clip(RoundedCornerShape(NirogTokens.CardRadius))
                            .clickable { onOpenBooking(item.id) },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                item.packageName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            MetadataPill(item.status.patientLabel, containerColor = chipBg, contentColor = chipFg)
                        }
                        SummaryRow("Date", item.dateLabel)
                        SummaryRow("Slot", item.slotLabel)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                item.lastUpdatedLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = NirogTokens.SecondaryText,
                            )
                            Icon(
                                imageVector = NirogIcons.ChevronRight,
                                contentDescription = null,
                                tint = NirogTokens.SecondaryText,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        } else {
            ErrorText(profileState.error)
            PrimaryButton("Add record", onClick = onAddRecord)
            if (profileState.refreshing && profileState.records.isEmpty()) {
                LoadingSkeletonCard()
            } else if (profileState.records.isEmpty()) {
                InfoCard(containerColor = NirogTokens.HeroMint) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(NirogTokens.InputRadius))
                            .background(NirogTokens.HeroMint),
                    ) {
                        HimalayanRidgeBackdrop(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .align(Alignment.BottomCenter),
                        )
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(NirogTokens.MintSurface),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    NirogIcons.DocumentScan,
                                    contentDescription = null,
                                    tint = NirogTokens.Primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Text(
                                "No health records yet",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "Scan or upload past lab reports and prescriptions to keep everything in one place.",
                                color = NirogTokens.SecondaryText,
                            )
                        }
                    }
                }
            } else {
                profileState.records.forEach { rec ->
                    InfoCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(rec.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                MetadataPill(rec.type.label)
                                IconButton(
                                    onClick = { recordToDelete = rec },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        imageVector = NirogIcons.Trash,
                                        contentDescription = "Delete record",
                                        tint = NirogTokens.Urgent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                        SummaryRow("Date", rec.dateLabel)
                        SecondaryButton(
                            "Open record",
                            onClick = {
                                if (rec.fileUrl.isNullOrBlank()) {
                                    Toast.makeText(context, "No file attached to this record.", Toast.LENGTH_SHORT).show()
                                } else {
                                    profileVm.openRecordFile(rec) { uri, mime ->
                                        val opened = PdfHelper.openContentUri(context, uri, mime)
                                        if (!opened && mime.contains("pdf", ignoreCase = true)) {
                                            previewPdfUri = uri
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
            }
        }
    }

    val activeUri = previewPdfUri
    if (activeUri != null) {
        PdfPreviewDialog(
            uri = activeUri,
            title = "Health Record PDF",
            onDismiss = { previewPdfUri = null },
        )
    }

    val deleting = recordToDelete
    if (deleting != null) {
        AlertDialog(
            onDismissRequest = { recordToDelete = null },
            title = { Text("Delete health record?") },
            text = { Text("Delete \"${deleting.title}\"? This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        profileVm.deleteRecord(deleting.id)
                        recordToDelete = null
                    },
                ) { Text("Delete", color = NirogTokens.Urgent) }
            },
            dismissButton = {
                TextButton(onClick = { recordToDelete = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun BookingsSectionSwitch(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Surface(
        color = NirogTokens.MintSurface,
        shape = CircleShape,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf("Checkups", "Records").forEachIndexed { idx, label ->
                val selected = selectedIndex == idx
                val tabBg by animateColorAsState(
                    targetValue = if (selected) Color.White else Color.Transparent,
                    animationSpec = tween(200),
                    label = "segBg",
                )
                val tabFg by animateColorAsState(
                    targetValue = if (selected) NirogTokens.Primary else NirogTokens.SecondaryText,
                    animationSpec = tween(200),
                    label = "segFg",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(tabBg)
                        .clickable { onSelect(idx) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = tabFg,
                    )
                }
            }
        }
    }
}
