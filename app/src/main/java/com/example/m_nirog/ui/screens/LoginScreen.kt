package com.example.m_nirog.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.m_nirog.BuildConfig
import com.example.m_nirog.R
import com.example.m_nirog.core.DevConfig
import com.example.m_nirog.ui.components.ErrorText
import com.example.m_nirog.ui.components.HimalayanRidgeBackdrop
import com.example.m_nirog.ui.components.MNirogBrandHeader
import com.example.m_nirog.ui.components.NirogScaffold
import com.example.m_nirog.ui.components.PrimaryButton
import com.example.m_nirog.ui.components.SecondaryButton
import com.example.m_nirog.ui.design.NirogTokens
import com.example.m_nirog.ui.viewmodels.AuthViewModel

@Composable
fun LoginScreen(vm: AuthViewModel, onLoggedIn: () -> Unit) {
    val s by vm.state.collectAsState()
    var legalDialog by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(s.loggedIn) { if (s.loggedIn) onLoggedIn() }

    if (legalDialog != null) {
        val isTerms = legalDialog == "terms"
        AlertDialog(
            onDismissRequest = { legalDialog = null },
            title = { Text(if (isTerms) "Terms of Service" else "Privacy Policy") },
            text = {
                Text(
                    if (isTerms) {
                        "By signing in to M-Nirog, you agree to provide accurate contact and address details for home sample collection and diagnostic reporting. Lab findings and doctor suggestions are for clinical follow-up; seek emergency care immediately for urgent symptoms."
                    } else {
                        "M-Nirog collects only the phone number, pickup address, and booking details needed to coordinate sample collection, verify Khalti payments, and deliver physician-reviewed reports. Records are accessible only to authorized clinical staff involved in your care."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = NirogTokens.SecondaryText,
                )
            },
            confirmButton = {
                TextButton(onClick = { legalDialog = null }) {
                    Text("Close", color = NirogTokens.Primary, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }

    val brandSubtitle = if (BuildConfig.IS_STAFF_APP) {
        "M-Nirog Staff · Internal Operations"
    } else {
        "एम-निरोग · Kathmandu & Pokhara"
    }
    val heroTitle = if (BuildConfig.IS_STAFF_APP) {
        "Staff operations sign-in."
    } else {
        "Your health checkup, at your doorstep."
    }
    val heroBody = if (BuildConfig.IS_STAFF_APP) {
        "Authorized access for Pickers, Dispatchers, Lab Technicians, Doctors, and Admins."
    } else {
        "Book at home. Track every step. Read your licensed doctor's suggestions."
    }

    NirogScaffold(stringResource(R.string.login_title), showBrand = true) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(NirogTokens.CardRadius))
                .background(NirogTokens.HeroMint),
        ) {
            HimalayanRidgeBackdrop(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .align(Alignment.BottomCenter),
            )
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MNirogBrandHeader(subtitle = brandSubtitle)
                Text(
                    heroTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    heroBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = NirogTokens.SecondaryText,
                )
            }
        }

        OutlinedTextField(
            value = s.phone,
            onValueChange = vm::onPhone,
            label = { Text(stringResource(R.string.phone_number)) },
            prefix = { Text("+977 ") },
            singleLine = true,
            shape = RoundedCornerShape(NirogTokens.InputRadius),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth(),
        )
        if (!s.otpSent) {
            Text(
                if (BuildConfig.IS_STAFF_APP) {
                    "Enter your registered 10-digit staff mobile number."
                } else {
                    "Enter any 10-digit mobile number starting with 9."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ErrorText(s.error)
            PrimaryButton(stringResource(R.string.send_otp), onClick = vm::sendOtp, enabled = !s.busy, loading = s.busy)
        } else {
            OutlinedTextField(
                value = s.otp,
                onValueChange = vm::onOtp,
                label = { Text(stringResource(R.string.otp_code)) },
                singleLine = true,
                shape = RoundedCornerShape(NirogTokens.InputRadius),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth(),
            )
            if (DevConfig.ENABLED) {
                val otpText = s.devOtp?.let { "Dev OTP from server: $it" }
                    ?: stringResource(R.string.dev_otp_hint)
                Text(otpText, style = MaterialTheme.typography.bodySmall, color = NirogTokens.Primary)
            }
            ErrorText(s.error)
            PrimaryButton(stringResource(R.string.verify_continue), onClick = vm::verify, enabled = !s.busy, loading = s.busy)
            SecondaryButton("Use a different number", onClick = vm::changePhone, enabled = !s.busy)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "By continuing, you agree to M-Nirog's",
                style = MaterialTheme.typography.bodySmall,
                color = NirogTokens.SecondaryText,
                textAlign = TextAlign.Center,
            )
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { legalDialog = "terms" }) {
                    Text(
                        "Terms of Service",
                        style = MaterialTheme.typography.bodySmall,
                        color = NirogTokens.Primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text("·", style = MaterialTheme.typography.bodySmall, color = NirogTokens.SecondaryText)
                TextButton(onClick = { legalDialog = "privacy" }) {
                    Text(
                        "Privacy Policy",
                        style = MaterialTheme.typography.bodySmall,
                        color = NirogTokens.Primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
