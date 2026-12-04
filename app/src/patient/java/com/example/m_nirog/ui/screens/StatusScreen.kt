package com.example.m_nirog.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.m_nirog.core.SupportHelper
import com.example.m_nirog.models.Booking
import com.example.m_nirog.models.BookingStatus
import com.example.m_nirog.models.TimelineSteps
import com.example.m_nirog.models.isFinal
import com.example.m_nirog.models.timelineAnchor
import com.example.m_nirog.ui.components.AnimatedNprText
import com.example.m_nirog.ui.components.ErrorText
import com.example.m_nirog.ui.components.HoldCountdownCard
import com.example.m_nirog.ui.components.InfoCard
import com.example.m_nirog.ui.components.KhaltiWebViewDialog
import com.example.m_nirog.ui.components.MetadataPill
import com.example.m_nirog.ui.components.NirogIcons
import com.example.m_nirog.ui.components.NirogScaffold
import com.example.m_nirog.ui.components.PrimaryButton
import com.example.m_nirog.ui.components.SecondaryButton
import com.example.m_nirog.ui.components.SummaryRow
import com.example.m_nirog.ui.components.rememberAnimationsEnabled
import com.example.m_nirog.ui.design.NirogTokens
import com.example.m_nirog.ui.viewmodels.BookingViewModel
import kotlinx.coroutines.delay
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import com.example.m_nirog.core.NepalTime
import com.example.m_nirog.models.City
import com.example.m_nirog.models.SlotDay
import com.example.m_nirog.models.TimeSlot
import com.example.m_nirog.models.isPaymentConfirmed
import com.example.m_nirog.ui.components.SelectionPill
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Spacer

private data class StatusNotice(val title: String, val message: String)

@Composable
private fun RescheduleChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = if (selected) NirogTokens.Primary else Color.White,
        shape = RoundedCornerShape(NirogTokens.InputRadius),
        border = if (selected) null else BorderStroke(1.dp, NirogTokens.CardBorder),
        modifier = modifier
            .clip(RoundedCornerShape(NirogTokens.InputRadius))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected) {
                Icon(
                    imageVector = NirogIcons.CheckMark,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else NirogTokens.DeepText,
            )
        }
    }
}

@Composable
private fun RescheduleSlotChip(
    slot: TimeSlot,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = !slot.isFull
    val bg = when {
        !enabled -> NirogTokens.MutedCard
        selected -> NirogTokens.Primary
        else -> Color.White
    }
    val fg = when {
        !enabled -> NirogTokens.SecondaryText.copy(alpha = 0.6f)
        selected -> Color.White
        else -> NirogTokens.DeepText
    }
    val subFg = when {
        !enabled -> NirogTokens.SecondaryText.copy(alpha = 0.6f)
        selected -> Color.White.copy(alpha = 0.85f)
        else -> NirogTokens.SecondaryText
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(NirogTokens.InputRadius),
        border = when {
            !enabled -> BorderStroke(1.dp, Color(0xFFE0E8E6))
            selected -> null
            else -> BorderStroke(1.dp, NirogTokens.CardBorder)
        },
        modifier = modifier
            .clip(RoundedCornerShape(NirogTokens.InputRadius))
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = slot.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = fg,
            )
            Text(
                text = if (slot.isFull) "Full" else "${slot.remaining} left",
                style = MaterialTheme.typography.labelSmall,
                color = subFg,
            )
        }
    }
}

private fun Booking.notice(): StatusNotice? = when (status) {
    BookingStatus.CANCELLED -> when {
        refundInitiated -> StatusNotice(
            "Booking cancelled · Refund initiated",
            "Your slot has been released and a full Khalti refund has been requested.",
        )
        !recollectionReason.isNullOrBlank() -> StatusNotice("This booking was cancelled", recollectionReason)
        else -> StatusNotice(
            "This booking was cancelled",
            "Your slot has been released. If you had paid, your refund has been requested.",
        )
    }
    BookingStatus.EXPIRED -> StatusNotice(
        "Your booking expired",
        "The payment was not completed in time, so the slot was released. You were not charged.",
    )
    BookingStatus.PATIENT_NO_SHOW -> StatusNotice(
        "Pickup missed",
        "The collector waited 15 minutes at your address but could not collect the sample. " +
            "This booking is closed and cannot be refunded.",
    )
    BookingStatus.RECOLLECTION_REQUIRED -> StatusNotice(
        "New sample needed",
        if (!recollectionReason.isNullOrBlank()) {
            "Reason: $recollectionReason. A new pickup is free of charge. We will confirm a new time shortly."
        } else {
            "The lab could not use your sample. A new pickup is free of charge. We will confirm a new time shortly."
        },
    )
    BookingStatus.CORRECTION_REQUIRED -> StatusNotice(
        "Correction in progress",
        "You flagged a value. The lab is checking it and we will ask you to verify again.",
    )
    BookingStatus.COMPLETED -> if (isUrgent) {
        StatusNotice(
            "Urgent lab result",
            "A critical value was flagged in your report. Please open your report right away.",
        )
    } else null
    BookingStatus.UNKNOWN -> StatusNotice(
        "Updating",
        "We are updating your booking status. Please check again in a moment.",
    )
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusScreen(
    vm: BookingViewModel,
    onBack: () -> Unit = {},
    onVerifyingPayment: () -> Unit = {},
    onVerifyResults: (String) -> Unit = {},
    onViewReport: (String) -> Unit = {},
    onNewSampleNeeded: () -> Unit = {},
    onUrgentResult: (String) -> Unit = {},
    onBookAgain: () -> Unit,
) {
    val context = LocalContext.current
    val s by vm.state.collectAsState()
    val booking = s.booking ?: return
    var showConfirm by remember { mutableStateOf(false) }
    var showReceipt by remember { mutableStateOf(false) }
    var showReschedule by remember { mutableStateOf(false) }
    var reschCity by remember(booking.id, booking.cityCode) {
        mutableStateOf(if (booking.cityCode == "PKR") City.PKR else City.KTM)
    }
    var reschDay by remember { mutableStateOf<SlotDay?>(null) }
    var reschSlot by remember { mutableStateOf<TimeSlot?>(null) }
    var reschAddress by remember(booking.id, booking.address) { mutableStateOf(booking.address) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val status = booking.status
    val showReceiptAction = booking.paymentTransactionId != null || status.isPaymentConfirmed || booking.refundInitiated
    val canReschedule = status == BookingStatus.PENDING_PAYMENT ||
        status == BookingStatus.PAID ||
        status == BookingStatus.PICKER_ASSIGNED ||
        status == BookingStatus.RECOLLECTION_REQUIRED
    val notice = booking.notice()
    val holdLeft = ((booking.holdExpiresAtMillis - now) / 1000).coerceAtLeast(0L)
    val holdOver = status == BookingStatus.PENDING_PAYMENT && holdLeft == 0L

    LaunchedEffect(booking.id, status) {
        if (status == BookingStatus.PENDING_PAYMENT) {
            while (true) {
                now = System.currentTimeMillis()
                delay(1000)
            }
        }
    }
    LaunchedEffect(holdOver) {
        if (holdOver) vm.expire()
    }

    val khaltiSession = s.khaltiSession
    if (khaltiSession != null) {
        KhaltiWebViewDialog(
            session = khaltiSession,
            onCallback = { pidx, statusStr ->
                vm.onKhaltiRedirect(pidx, statusStr)
                onVerifyingPayment()
            },
            onDismiss = vm::dismissKhaltiCheckout,
        )
    }

    val dialPicker: (String) -> Unit = { phone ->
        runCatching {
            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
        }
    }

    NirogScaffold(
        title = "${booking.packageName} · ${booking.dateLabel}",
        onBack = onBack,
        isRefreshing = s.busy,
        onRefresh = vm::refresh,
    ) {
        InfoCard(containerColor = NirogTokens.HeroMint) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = NirogIcons.Receipt,
                        contentDescription = null,
                        tint = NirogTokens.Primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text("Booking summary", fontWeight = FontWeight.Bold)
                }
                MetadataPill(status.patientLabel)
            }
            SummaryRow("Time slot", booking.slotLabel)
            SummaryRow("Address", booking.address)
            SummaryRow("Total") { AnimatedNprText(pricePaisa = booking.pricePaisa) }
            if (showReceiptAction) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showReceipt = true }
                        .padding(top = 4.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "View payment receipt",
                        style = MaterialTheme.typography.labelLarge,
                        color = NirogTokens.Primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Icon(
                        imageVector = NirogIcons.ChevronRight,
                        contentDescription = null,
                        tint = NirogTokens.Primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        if (status == BookingStatus.PENDING_PAYMENT) {
            HoldCountdownCard(
                heldText = stringResource(R.string.slot_held_for, (holdLeft / 60).toInt(), (holdLeft % 60).toInt()),
                holdLeftSeconds = holdLeft,
                hintText = stringResource(R.string.slot_hold_hint),
            )
            PrimaryButton(
                text = "Pay with Khalti",
                onClick = vm::payWithKhalti,
                enabled = holdLeft > 0,
                loading = s.busy,
                khalti = true,
            )
        }
        if (notice != null) {
            val container = when {
                status == BookingStatus.CANCELLED && booking.refundInitiated -> NirogTokens.SuccessContainer
                status == BookingStatus.COMPLETED && booking.isUrgent -> NirogTokens.UrgentContainer
                status == BookingStatus.EXPIRED || status == BookingStatus.PATIENT_NO_SHOW -> NirogTokens.WarningContainer
                else -> MaterialTheme.colorScheme.surface
            }
            InfoCard(containerColor = container) {
                Text(notice.title, fontWeight = FontWeight.Bold)
                Text(notice.message)
                if (status == BookingStatus.COMPLETED && booking.isUrgent) {
                    SecondaryButton("Open urgent alert", onClick = { onUrgentResult(booking.id) }, urgent = true)
                }
            }
        }
        when {
            status == BookingStatus.COMPLETED -> {
                InfoCard {
                    Text("Checkup progress", style = MaterialTheme.typography.titleSmall)
                    Timeline(booking = booking, onCallPicker = dialPicker)
                }
                PrimaryButton(stringResource(R.string.view_report), onClick = { onViewReport(booking.id) })
                SecondaryButton(stringResource(R.string.book_another), onClick = { vm.reset(); onBookAgain() })
            }
            status.isFinal -> {
                PrimaryButton(
                    if (status == BookingStatus.PATIENT_NO_SHOW) stringResource(R.string.book_again)
                    else stringResource(R.string.book_another),
                    onClick = { vm.reset(); onBookAgain() },
                )
                if (status == BookingStatus.PATIENT_NO_SHOW) {
                    SecondaryButton(
                        stringResource(R.string.contact_support),
                        onClick = { SupportHelper.contactSupport(context) },
                    )
                }
            }
            else -> {
                InfoCard {
                    Text("Checkup progress", style = MaterialTheme.typography.titleSmall)
                    Timeline(booking = booking, onCallPicker = dialPicker)
                }
                if (status == BookingStatus.AWAITING_VERIFICATION) {
                    PrimaryButton(stringResource(R.string.verify_results), onClick = { onVerifyResults(booking.id) })
                }
                if (status == BookingStatus.RECOLLECTION_REQUIRED) {
                    PrimaryButton(stringResource(R.string.view_recollection_details), onClick = onNewSampleNeeded)
                }
                if (canReschedule) {
                    SecondaryButton(
                        "Reschedule pickup",
                        onClick = {
                            reschCity = if (booking.cityCode == "PKR") City.PKR else City.KTM
                            reschAddress = booking.address
                            reschDay = s.days.firstOrNull()
                            reschSlot = null
                            vm.loadRescheduleDays()
                            reschDay?.let { vm.loadRescheduleSlots(reschCity, it.isoDate) }
                            showReschedule = true
                        },
                    )
                }
                CancelSection(
                    status = status,
                    onCancel = { showConfirm = true },
                    onCallSupport = { SupportHelper.contactSupport(context) },
                )
            }
        }
        ErrorText(s.error)
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("Cancel this booking?") },
            text = { Text("Your slot will be released. If you paid, a full refund is started.") },
            confirmButton = {
                TextButton(onClick = { showConfirm = false; vm.cancel() }) { Text("Yes, cancel") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) { Text("Keep booking") }
            },
        )
    }

    if (showReceipt) {
        val methodLabel = when (booking.paymentProvider?.uppercase()) {
            "DEV_KHALTI" -> "Khalti (Test)"
            "KHALTI", "KHALTI_SANDBOX", null -> "Khalti"
            else -> booking.paymentProvider
        }
        val (payStatusLabel, pillBg, pillFg) = when {
            booking.refundInitiated || booking.paymentStatus == "REFUND_REQUESTED" ->
                Triple("Refund requested", NirogTokens.WarningContainer, NirogTokens.Warning)
            booking.paymentStatus == "REFUNDED" ->
                Triple("Refunded", NirogTokens.WarningContainer, NirogTokens.Warning)
            else -> Triple("Paid", NirogTokens.SuccessContainer, NirogTokens.Success)
        }
        val receiptSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showReceipt = false },
            sheetState = receiptSheetState,
            containerColor = NirogTokens.DialogSurface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(NirogTokens.MintSurface),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = NirogIcons.Receipt,
                                contentDescription = null,
                                tint = NirogTokens.Primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column {
                            Text("Payment receipt", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Booking #${booking.id.take(8).uppercase()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = NirogTokens.SecondaryText,
                            )
                        }
                    }
                    MetadataPill(payStatusLabel, containerColor = pillBg, contentColor = pillFg)
                }

                InfoCard(containerColor = NirogTokens.HeroMint) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Total paid", style = MaterialTheme.typography.bodySmall, color = NirogTokens.SecondaryText)
                            Text(booking.packageName, fontWeight = FontWeight.SemiBold)
                        }
                        AnimatedNprText(
                            pricePaisa = booking.pricePaisa,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = NirogTokens.PrimaryDeep,
                        )
                    }
                }

                InfoCard {
                    SummaryRow("Method", methodLabel)
                    SummaryRow(
                        "Transaction ID",
                        booking.paymentTransactionId?.takeIf { it.isNotBlank() } ?: "Confirmed via Khalti",
                    )
                    if (booking.paidAtMillis != null && booking.paidAtMillis > 0L) {
                        SummaryRow("Paid on", NepalTime.formatDateTime(booking.paidAtMillis))
                    }
                    HorizontalDivider(color = NirogTokens.CardBorder)
                    SummaryRow("Pickup", "${booking.dateLabel} · ${booking.slotLabel}")
                    SummaryRow("Address", booking.address)
                }

                PrimaryButton("Done", onClick = { showReceipt = false })
                Spacer(Modifier.height(6.dp))
            }
        }
    }

    if (showReschedule) {
        LaunchedEffect(showReschedule, s.days.size) {
            if (showReschedule) {
                if (s.days.isEmpty()) {
                    vm.loadRescheduleDays()
                } else if (reschDay == null) {
                    val first = s.days.first()
                    reschDay = first
                    vm.loadRescheduleSlots(reschCity, first.isoDate)
                }
            }
        }
        val reschSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { if (!s.busy) showReschedule = false },
            sheetState = reschSheetState,
            containerColor = NirogTokens.DialogSurface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Reschedule pickup", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "Pick a new date, time slot, or home address at no extra cost.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NirogTokens.SecondaryText,
                    )
                }

                Text("City", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    City.entries.forEach { c ->
                        RescheduleChoiceChip(
                            label = c.label,
                            selected = reschCity == c,
                            onClick = {
                                reschCity = c
                                reschSlot = null
                                reschDay?.let { vm.loadRescheduleSlots(c, it.isoDate) }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Text("Date", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    s.days.forEach { d ->
                        SelectionPill(
                            label = d.label,
                            selected = reschDay?.isoDate == d.isoDate,
                            onClick = {
                                reschDay = d
                                reschSlot = null
                                vm.loadRescheduleSlots(reschCity, d.isoDate)
                            },
                        )
                    }
                }

                Text("Time slot", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    s.rescheduleSlots.forEach { slot ->
                        RescheduleSlotChip(
                            slot = slot,
                            selected = reschSlot?.id == slot.id,
                            onClick = { reschSlot = slot },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                OutlinedTextField(
                    value = reschAddress,
                    onValueChange = { reschAddress = it },
                    label = { Text("Home pickup address") },
                    singleLine = true,
                    shape = RoundedCornerShape(NirogTokens.InputRadius),
                    modifier = Modifier.fillMaxWidth(),
                )

                ErrorText(s.error)

                PrimaryButton(
                    text = "Confirm new pickup",
                    enabled = !s.busy && reschDay != null && reschSlot != null && reschAddress.isNotBlank(),
                    loading = s.busy,
                    onClick = {
                        val d = reschDay ?: return@PrimaryButton
                        val sl = reschSlot ?: return@PrimaryButton
                        vm.rescheduleBooking(reschCity, d, sl, reschAddress) {
                            showReschedule = false
                        }
                    },
                )
                SecondaryButton(
                    text = "Keep current slot",
                    enabled = !s.busy,
                    onClick = { showReschedule = false },
                )
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun CancelSection(
    status: BookingStatus,
    onCancel: () -> Unit,
    onCallSupport: () -> Unit,
) {
    var showSupportDialog by remember { mutableStateOf(false) }
    if (showSupportDialog) {
        AlertDialog(
            onDismissRequest = { showSupportDialog = false },
            title = { Text("Need to cancel?") },
            text = {
                Text(
                    "A sample collector has already been assigned to your booking. Call support and our team will help cancel or reschedule.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSupportDialog = false
                        onCallSupport()
                    },
                ) {
                    Text("Call support", color = NirogTokens.Primary, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSupportDialog = false }) {
                    Text("Keep booking", color = NirogTokens.SecondaryText)
                }
            },
        )
    }
    when (status) {
        BookingStatus.PENDING_PAYMENT, BookingStatus.PAID -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TextButton(onClick = onCancel) {
                    Text(
                        "Cancel booking",
                        color = NirogTokens.Urgent,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Text(
                    "Free cancellation until a sample collector is assigned.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NirogTokens.SecondaryText,
                )
            }
        }
        BookingStatus.PICKER_ASSIGNED, BookingStatus.SAMPLE_COLLECTED, BookingStatus.AT_LAB, BookingStatus.TESTING -> {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                TextButton(onClick = { showSupportDialog = true }) {
                    Text(
                        "Need to cancel? Contact support",
                        color = NirogTokens.SecondaryText,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        else -> Unit
    }
}

@Composable
private fun Timeline(
    booking: Booking,
    onCallPicker: (String) -> Unit,
) {
    var expanded by remember(booking.id) { mutableStateOf(false) }
    val currentIndex = TimelineSteps.indexOf(booking.status.timelineAnchor)
    val allDone = booking.status == BookingStatus.COMPLETED
    val canCollapse = !allDone && currentIndex in TimelineSteps.indices && TimelineSteps.size > 2
    val visibleIndices = if (canCollapse && !expanded) {
        listOfNotNull(
            currentIndex,
            (currentIndex + 1).takeIf { it < TimelineSteps.size },
        )
    } else {
        TimelineSteps.indices.toList()
    }
    Column(modifier = Modifier.animateContentSize()) {
        if (canCollapse) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (expanded) {
                        "Full journey (${TimelineSteps.size} steps)"
                    } else {
                        "Now & next · Step ${currentIndex + 1} of ${TimelineSteps.size}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = NirogTokens.SecondaryText,
                )
                TextButton(onClick = { expanded = !expanded }) {
                    Text(
                        text = if (expanded) "Show less" else "Show all steps",
                        color = NirogTokens.Primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        visibleIndices.forEachIndexed { pos, i ->
            val step = TimelineSteps[i]
            val state = when {
                allDone -> StepState.Done
                currentIndex < 0 -> StepState.Todo
                i < currentIndex -> StepState.Done
                i == currentIndex -> StepState.Current
                else -> StepState.Todo
            }
            val nextDone = allDone || (currentIndex >= 0 && i < currentIndex)
            val isPickerStep = step == BookingStatus.PICKER_ASSIGNED && !booking.pickerName.isNullOrBlank()
            StepRow(
                label = step.patientLabel,
                pickerName = if (isPickerStep) booking.pickerName else null,
                pickerPhone = if (isPickerStep) booking.pickerPhone else null,
                state = state,
                showConnector = pos < visibleIndices.lastIndex,
                connectorCompleted = nextDone,
                onCallPicker = onCallPicker,
            )
        }
    }
}

private enum class StepState { Done, Current, Todo }

@Composable
private fun StepRow(
    label: String,
    pickerName: String?,
    pickerPhone: String?,
    state: StepState,
    showConnector: Boolean,
    connectorCompleted: Boolean,
    onCallPicker: (String) -> Unit,
) {
    val primary = NirogTokens.Primary
    val connectorColor by animateColorAsState(
        targetValue = if (connectorCompleted) primary else Color(0xFFD5E2DF),
        animationSpec = tween(300),
        label = "timelineConnector",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier
                .width(24.dp)
                .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (state) {
                StepState.Done -> Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = NirogIcons.CheckMark,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp),
                    )
                }
                StepState.Current -> {
                    val animationsEnabled = rememberAnimationsEnabled()
                    val haloScale: Float
                    val haloAlpha: Float
                    if (animationsEnabled) {
                        val pulse = rememberInfiniteTransition(label = "stepPulse")
                        haloScale = pulse.animateFloat(
                            initialValue = 1f,
                            targetValue = 1.45f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1400),
                                repeatMode = RepeatMode.Restart,
                            ),
                            label = "haloScale",
                        ).value
                        haloAlpha = pulse.animateFloat(
                            initialValue = 0.45f,
                            targetValue = 0f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1400),
                                repeatMode = RepeatMode.Restart,
                            ),
                            label = "haloAlpha",
                        ).value
                    } else {
                        haloScale = 1f
                        haloAlpha = 0f
                    }
                    Box(
                        modifier = Modifier.size(22.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    scaleX = haloScale
                                    scaleY = haloScale
                                    alpha = haloAlpha
                                }
                                .clip(CircleShape)
                                .background(primary),
                        )
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(NirogTokens.MintSurface)
                                .border(BorderStroke(3.dp, primary), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(primary),
                            )
                        }
                    }
                }
                StepState.Todo -> Box(
                    modifier = Modifier
                        .size(22.dp)
                        .border(BorderStroke(2.dp, Color(0xFFB5C7C3)), CircleShape),
                )
            }
            if (showConnector) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .weight(1f)
                        .background(connectorColor),
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (showConnector) 16.dp else 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                fontWeight = if (state == StepState.Current) FontWeight.Bold else FontWeight.Medium,
                color = if (state == StepState.Todo) NirogTokens.SecondaryText else NirogTokens.DeepText,
            )
            if (!pickerName.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = listOfNotNull(pickerName, pickerPhone?.takeIf { it.isNotBlank() }).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = NirogTokens.SecondaryText,
                        modifier = Modifier.weight(1f),
                    )
                    if (!pickerPhone.isNullOrBlank()) {
                        Surface(
                            color = NirogTokens.MintSurface,
                            shape = CircleShape,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onCallPicker(pickerPhone) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = NirogIcons.Phone,
                                    contentDescription = "Call collector",
                                    tint = primary,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    "Call",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
