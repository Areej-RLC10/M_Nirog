package com.example.m_nirog.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.m_nirog.ui.components.InfoCard
import com.example.m_nirog.ui.components.NirogIcons
import com.example.m_nirog.ui.components.NirogScaffold
import com.example.m_nirog.ui.components.PrimaryButton
import com.example.m_nirog.ui.components.SecondaryButton
import com.example.m_nirog.ui.design.NirogTokens
import com.example.m_nirog.ui.viewmodels.BookingViewModel
import kotlinx.coroutines.delay

@Composable
fun PaymentFailedScreen(
    vm: BookingViewModel,
    onTryAgain: () -> Unit,
    onChooseAnotherSlot: () -> Unit,
) {
    val s by vm.state.collectAsState()
    val booking = s.booking
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val holdLeft = if (booking == null) 0L else ((booking.holdExpiresAtMillis - now) / 1000).coerceAtLeast(0)

    LaunchedEffect(booking?.id) {
        while (true) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }

    NirogScaffold("Payment not completed") {
        InfoCard(containerColor = NirogTokens.WarningContainer) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = NirogIcons.Warning,
                        contentDescription = null,
                        tint = NirogTokens.Warning,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    "Your payment did not go through",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (!s.paymentStatusMessage.isNullOrBlank()) {
                Text(s.paymentStatusMessage!!, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                if (holdLeft > 0) "You were not charged. Your slot is held for %d:%02d before it is released.".format(holdLeft / 60, holdLeft % 60)
                else "Your slot hold has expired and the slot has been released.",
                style = MaterialTheme.typography.bodyMedium,
                color = NirogTokens.SecondaryText,
            )
        }
        if (holdLeft > 0) {
            PrimaryButton("Try again", onClick = onTryAgain, loading = s.busy)
        }
        SecondaryButton("Choose another slot", onClick = { vm.startOver(); onChooseAnotherSlot() })
        Text(
            "If money left your account, it is confirmed or refunded automatically.",
            style = MaterialTheme.typography.bodySmall,
            color = NirogTokens.SecondaryText,
        )
    }
}
