package com.example.m_nirog.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.m_nirog.R
import com.example.m_nirog.models.BookingStatus
import com.example.m_nirog.models.isPaymentConfirmed
import com.example.m_nirog.ui.components.AnimatedNprText
import com.example.m_nirog.ui.components.BookingStepProgress
import com.example.m_nirog.ui.components.ErrorText
import com.example.m_nirog.ui.components.HoldCountdownCard
import com.example.m_nirog.ui.components.InfoCard
import com.example.m_nirog.ui.components.KhaltiWebViewDialog
import com.example.m_nirog.ui.components.NirogIcons
import com.example.m_nirog.ui.components.NirogScaffold
import com.example.m_nirog.ui.components.PrimaryButton
import com.example.m_nirog.ui.components.StickyActionBar
import com.example.m_nirog.ui.components.SummaryRow
import com.example.m_nirog.ui.design.NirogTokens
import com.example.m_nirog.ui.viewmodels.BookingViewModel
import kotlinx.coroutines.delay

@Composable
fun OrderSummaryScreen(
    vm: BookingViewModel,
    onBack: () -> Unit,
    onVerifyingPayment: () -> Unit = {},
    onPaid: () -> Unit,
) {
    val s by vm.state.collectAsState()
    val booking = s.booking
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val pending = booking?.status == BookingStatus.PENDING_PAYMENT
    val holdLeft = if (booking == null) 0L else ((booking.holdExpiresAtMillis - now) / 1000).coerceAtLeast(0)
    val holdOver = pending && holdLeft == 0L

    LaunchedEffect(booking?.id) {
        while (true) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(booking?.status) {
        if (booking?.status?.isPaymentConfirmed == true) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onPaid()
        }
    }
    LaunchedEffect(holdOver) { if (holdOver) vm.expire() }

    val khaltiSession = s.khaltiSession
    if (khaltiSession != null) {
        KhaltiWebViewDialog(
            session = khaltiSession,
            onCallback = { pidx, status ->
                vm.onKhaltiRedirect(pidx, status)
                onVerifyingPayment()
            },
            onDismiss = vm::dismissKhaltiCheckout,
        )
    }

    val showBottomBar = s.error != null ||
        booking?.status == null ||
        booking.status == BookingStatus.PENDING_PAYMENT ||
        booking.status == BookingStatus.EXPIRED

    NirogScaffold(
        title = stringResource(R.string.order_summary_title),
        onBack = if (booking == null) onBack else null,
        bottomBar = {
            if (showBottomBar) {
                StickyActionBar {
                    ErrorText(s.error)
                    when (booking?.status) {
                        null -> {
                            val pkg = s.selectedPackage
                            if (pkg != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "Total payable",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = NirogTokens.SecondaryText,
                                    )
                                    AnimatedNprText(pricePaisa = pkg.pricePaisa)
                                }
                            }
                            PrimaryButton(
                                stringResource(R.string.proceed_to_pay),
                                vm::createBooking,
                                loading = s.busy,
                            )
                        }
                        BookingStatus.PENDING_PAYMENT -> {
                            PrimaryButton(
                                text = "Pay with Khalti",
                                onClick = vm::payWithKhalti,
                                enabled = holdLeft > 0,
                                loading = s.busy,
                                khalti = true,
                            )
                            TextButton(
                                onClick = {
                                    vm.cancel()
                                    onBack()
                                },
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                            ) {
                                Text(
                                    "Cancel booking",
                                    color = NirogTokens.Urgent,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                        BookingStatus.EXPIRED -> {
                            PrimaryButton(
                                stringResource(R.string.choose_another_slot),
                                onClick = { vm.startOver(); onBack() },
                            )
                        }
                        else -> Unit
                    }
                }
            }
        },
    ) {
        BookingStepProgress(step = 3, label = "Review & pay")
        InfoCard(containerColor = NirogTokens.HeroMint) {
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
                Text("Checkup summary", fontWeight = FontWeight.Bold)
            }
            SummaryRow("Package", s.selectedPackage?.name.orEmpty())
            SummaryRow("Date", s.day?.label.orEmpty())
            SummaryRow("Slot", s.slot?.label.orEmpty())
            SummaryRow("Address", s.address)
            SummaryRow("Total") {
                val pkg = s.selectedPackage
                if (pkg != null) {
                    AnimatedNprText(pricePaisa = pkg.pricePaisa)
                } else {
                    Text("", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        when (booking?.status) {
            BookingStatus.PENDING_PAYMENT -> {
                HoldCountdownCard(
                    heldText = stringResource(R.string.slot_held_for, (holdLeft / 60).toInt(), (holdLeft % 60).toInt()),
                    holdLeftSeconds = holdLeft,
                    hintText = stringResource(R.string.slot_hold_hint),
                )
            }
            BookingStatus.EXPIRED -> {
                InfoCard(containerColor = NirogTokens.WarningContainer) {
                    Text(stringResource(R.string.slot_hold_expired_title), fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.slot_hold_expired_body))
                }
            }
            else -> Unit
        }
    }
}
