package com.example.m_nirog.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.m_nirog.ui.components.InfoCard
import com.example.m_nirog.ui.components.NirogIcons
import com.example.m_nirog.ui.components.NirogScaffold
import com.example.m_nirog.ui.components.PrimaryButton
import com.example.m_nirog.ui.components.SecondaryButton
import com.example.m_nirog.ui.design.NirogTokens

@Composable
fun NewSampleNeededScreen(
    labReason: String,
    onBack: () -> Unit,
    onViewBooking: () -> Unit,
) {
    NirogScaffold("New sample needed", onBack = onBack) {
        InfoCard(containerColor = NirogTokens.WarningContainer) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                Icon(NirogIcons.Warning, contentDescription = null, tint = NirogTokens.Warning, modifier = Modifier.size(20.dp))
            }
            Text("The lab could not use your sample", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Reason: $labReason. A new pickup is free. We will confirm a new time shortly.")
        }
        PrimaryButton("View booking", onViewBooking)
        Text(
            "If a second sample is also rejected, you get a full refund.",
            style = MaterialTheme.typography.bodySmall,
            color = NirogTokens.SecondaryText,
        )
    }
}

@Composable
fun PickupMissedScreen(
    onBack: () -> Unit,
    onBookAgain: () -> Unit,
    onContactSupport: () -> Unit,
) {
    NirogScaffold("Pickup missed", onBack = onBack) {
        InfoCard(containerColor = NirogTokens.WarningContainer) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                Icon(NirogIcons.Warning, contentDescription = null, tint = NirogTokens.Warning, modifier = Modifier.size(20.dp))
            }
            Text("We could not collect your sample", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("The sample collector waited 15 minutes at your address. This booking is closed and cannot be refunded.")
        }
        PrimaryButton("Book again", onBookAgain)
        SecondaryButton("Call support", onContactSupport)
    }
}

@Composable
fun UrgentResultScreen(
    onCallSupport: () -> Unit,
    onOpenReport: () -> Unit,
    onDismiss: (() -> Unit)? = null,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = NirogTokens.Background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(NirogTokens.UrgentContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = NirogIcons.Warning,
                    contentDescription = null,
                    tint = NirogTokens.Urgent,
                    modifier = Modifier.size(34.dp),
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = "One result needs urgent attention",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = NirogTokens.DeepText,
            )
            Spacer(Modifier.height(10.dp))
            InfoCard(containerColor = Color.White) {
                Text(
                    text = "A critical value was flagged in your latest lab report. Our care team is also reaching out to you by phone.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = NirogTokens.DeepText,
                )
                Text(
                    text = "Please call support right away or open your report now. If you feel unwell, seek emergency medical care immediately.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = NirogTokens.SecondaryText,
                )
            }
            Spacer(Modifier.height(20.dp))
            PrimaryButton(
                text = "Call support now",
                onClick = onCallSupport,
                urgent = true,
            )
            Spacer(Modifier.height(10.dp))
            SecondaryButton(
                text = "Open report",
                onClick = onOpenReport,
            )
            if (onDismiss != null) {
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onDismiss) {
                    Text("Close", color = NirogTokens.SecondaryText)
                }
            }
        }
    }
}
