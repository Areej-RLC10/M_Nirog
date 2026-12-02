package com.example.m_nirog.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
    LaunchedEffect(s.loggedIn) { if (s.loggedIn) onLoggedIn() }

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
    }
}
