package com.example.m_nirog.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.m_nirog.models.BookingStatus
import com.example.m_nirog.models.isPaymentConfirmed
import com.example.m_nirog.ui.components.ErrorText
import com.example.m_nirog.ui.components.InfoCard
import com.example.m_nirog.ui.components.NirogIcons
import com.example.m_nirog.ui.components.NirogScaffold
import com.example.m_nirog.ui.components.SecondaryButton
import com.example.m_nirog.ui.design.NirogTokens
import com.example.m_nirog.ui.viewmodels.BookingViewModel
import kotlinx.coroutines.delay

@Composable
fun VerifyingPaymentScreen(
    vm: BookingViewModel,
    onRefresh: () -> Unit,
    onPaid: () -> Unit,
    onPaymentFailed: () -> Unit,
) {
    val s by vm.state.collectAsState()
    val status = s.booking?.status
    var verifyStage by remember { mutableIntStateOf(0) }

    LaunchedEffect(status, s.paymentFailed) {
        if (status?.isPaymentConfirmed == true) onPaid()
        else if (s.paymentFailed || status == BookingStatus.EXPIRED) onPaymentFailed()
    }

    LaunchedEffect(s.busy) {
        if (verifyStage < 2) {
            delay(850)
            verifyStage = 1
            delay(950)
            verifyStage = 2
        }
    }

    val stages = listOf(
        "Connecting to Khalti gateway",
        "Verifying payment signature on server",
        "Locking your home pickup slot",
    )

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
                if (s.busy || verifyStage < 2) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.2.dp,
                        color = NirogTokens.Primary,
                    )
                }
                Text("Securing your booking...", fontWeight = FontWeight.Bold)
            }
            Text(
                s.paymentStatusMessage
                    ?: "We verify your payment directly with Khalti before confirming your slot.",
                style = MaterialTheme.typography.bodyMedium,
                color = NirogTokens.SecondaryText,
            )
            stages.forEachIndexed { idx, label ->
                val done = idx < verifyStage || (status?.isPaymentConfirmed == true)
                val active = idx == verifyStage
                val dotColor by animateColorAsState(
                    targetValue = when {
                        done -> NirogTokens.Primary
                        active -> NirogTokens.MintSurface
                        else -> Color.White
                    },
                    animationSpec = tween(250),
                    label = "verifyStageDot",
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (done) {
                            Icon(
                                imageVector = NirogIcons.CheckMark,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(12.dp),
                            )
                        } else if (active) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(NirogTokens.Primary),
                            )
                        }
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (active || done) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active || done) NirogTokens.DeepText else NirogTokens.SecondaryText,
                    )
                }
            }
        }
        ErrorText(s.error, onRetry = onRefresh)
        SecondaryButton("Refresh status", onClick = onRefresh, enabled = !s.busy)
    }
}
