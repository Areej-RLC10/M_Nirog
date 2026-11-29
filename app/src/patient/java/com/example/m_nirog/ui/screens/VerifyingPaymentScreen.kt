package com.example.m_nirog.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.m_nirog.models.BookingStatus
import com.example.m_nirog.models.isPaymentConfirmed
import com.example.m_nirog.ui.components.ErrorText
import com.example.m_nirog.ui.components.InfoCard
import com.example.m_nirog.ui.components.NirogScaffold
import com.example.m_nirog.ui.components.SecondaryButton
import com.example.m_nirog.ui.design.NirogTokens
import com.example.m_nirog.ui.viewmodels.BookingViewModel

@Composable
fun VerifyingPaymentScreen(
    vm: BookingViewModel,
    onRefresh: () -> Unit,
    onPaid: () -> Unit,
    onPaymentFailed: () -> Unit,
) {
    val s by vm.state.collectAsState()
    val status = s.booking?.status

    LaunchedEffect(status, s.paymentFailed) {
        if (status?.isPaymentConfirmed == true) onPaid()
        else if (s.paymentFailed || status == BookingStatus.EXPIRED) onPaymentFailed()
    }

    NirogScaffold("Verifying payment") {
        Text(
            "Please wait. Do not close the app.",
            style = MaterialTheme.typography.bodyMedium,
            color = NirogTokens.SecondaryText,
        )
        InfoCard(containerColor = NirogTokens.HeroMint) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (s.busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.2.dp,
                        color = NirogTokens.Primary,
                    )
                }
                Text("Checking with Khalti...", fontWeight = FontWeight.Bold)
            }
            Text(
                s.paymentStatusMessage
                    ?: "This usually takes a few seconds. We confirm your payment on our server before showing your booking.",
                style = MaterialTheme.typography.bodyMedium,
                color = NirogTokens.SecondaryText,
            )
        }
        ErrorText(s.error)
        SecondaryButton("Refresh status", onClick = onRefresh, enabled = !s.busy)
    }
}
