package com.example.m_nirog.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.m_nirog.R
import com.example.m_nirog.ui.components.InfoCard
import com.example.m_nirog.ui.components.NirogIcons
import com.example.m_nirog.ui.components.NirogScaffold
import com.example.m_nirog.ui.components.PrimaryButton
import com.example.m_nirog.ui.design.NirogTokens
import com.example.m_nirog.ui.viewmodels.AuthViewModel

@Composable
fun ConsentScreen(vm: AuthViewModel, onAccepted: () -> Unit) {
    var agreed by remember { mutableStateOf(false) }
    NirogScaffold(stringResource(R.string.consent_title), showBrand = true) {
        InfoCard(containerColor = NirogTokens.HeroMint) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = NirogIcons.LockShield,
                        contentDescription = null,
                        tint = NirogTokens.Primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "Your health data stays private",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "Used only for your checkups and reports",
                        style = MaterialTheme.typography.bodySmall,
                        color = NirogTokens.Primary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Text(
                "M-Nirog collects and stores your contact details, address, and lab results only to deliver home blood collection, doctor review, and your personal health record.",
                style = MaterialTheme.typography.bodyMedium,
                color = NirogTokens.DeepText,
            )
        }
        InfoCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(NirogTokens.SmallRadius))
                    .clickable { agreed = !agreed }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Checkbox(
                    checked = agreed,
                    onCheckedChange = { agreed = it },
                    colors = CheckboxDefaults.colors(checkedColor = NirogTokens.Primary),
                )
                Text(
                    stringResource(R.string.consent_checkbox),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        PrimaryButton(
            text = stringResource(R.string.continue_btn),
            onClick = { vm.acceptConsent(); onAccepted() },
            enabled = agreed,
        )
    }
}
