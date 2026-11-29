package com.example.m_nirog.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.m_nirog.ui.design.NirogTokens

@Composable
fun SlotJustFilledCard() {
    InfoCard(containerColor = NirogTokens.WarningContainer) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(NirogIcons.Warning, contentDescription = null, tint = NirogTokens.Warning, modifier = Modifier.size(18.dp))
            Text("That slot just filled", fontWeight = FontWeight.SemiBold)
        }
        Text("Someone booked the last place. Please pick another time.")
    }
}

@Composable
fun CancelNotAllowedDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cannot cancel", fontWeight = FontWeight.SemiBold) },
        text = {
            Text("A picker has already arrived or collected your sample, so this booking can no longer be cancelled. Need help? Call support.")
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("OK") }
        },
    )
}

@Composable
fun NoConnectionCard(
    lastStatusLabel: String,
    lastUpdated: String,
    onRetry: () -> Unit,
) {
    InfoCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(NirogIcons.Warning, contentDescription = null, tint = NirogTokens.Warning, modifier = Modifier.size(18.dp))
            Text("No internet connection", fontWeight = FontWeight.SemiBold)
        }
        Text("Showing the last status we saved: $lastStatusLabel. It may be out of date.")
        Text("Last updated $lastUpdated", style = MaterialTheme.typography.bodySmall)
        PrimaryButton("Try again", onRetry)
    }
}
