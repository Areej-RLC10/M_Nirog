package com.example.m_nirog.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.m_nirog.BuildConfig
import com.example.m_nirog.core.DevConfig
import com.example.m_nirog.R
import com.example.m_nirog.core.PdfHelper
import com.example.m_nirog.core.PdfPreviewDialog
import com.example.m_nirog.core.SupportHelper
import com.example.m_nirog.models.HealthRecord
import com.example.m_nirog.models.RecordType
import com.example.m_nirog.ui.components.ErrorText
import com.example.m_nirog.ui.components.InfoCard
import com.example.m_nirog.ui.components.MetadataPill
import com.example.m_nirog.ui.components.NirogIcons
import com.example.m_nirog.ui.components.NirogScaffold
import com.example.m_nirog.ui.components.PrimaryButton
import com.example.m_nirog.ui.components.SecondaryButton
import com.example.m_nirog.ui.components.SelectionPill
import com.example.m_nirog.ui.components.SummaryRow
import com.example.m_nirog.ui.design.NirogTokens
import com.example.m_nirog.ui.viewmodels.ProfileViewModel
import java.io.File
import androidx.compose.material3.IconButton

internal fun profileInitialsFor(fullName: String, phone: String): String {
    val words = fullName.trim().split(Regex("\\s+")).filter { token -> token.any { it.isLetter() } }
    return when {
        words.size >= 2 -> {
            val a = words.first().first { it.isLetter() }
            val b = words.last().first { it.isLetter() }
            "$a$b".uppercase()
        }
        words.size == 1 -> words.first().filter { it.isLetter() }.take(2).uppercase()
        phone.isNotBlank() -> phone.filter { it.isDigit() }.takeLast(2).ifBlank { "MN" }
        else -> "MN"
    }
}

@Composable
fun ProfileScreen(
    vm: ProfileViewModel,
    onSignOut: () -> Unit = {},
) {
    val context = LocalContext.current
    val s by vm.state.collectAsState()
    var showAddAddress by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var cityInput by remember { mutableStateOf("Kathmandu") }
    var streetInput by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { vm.load() }

    val savedAddr = s.profile.addresses.lastOrNull()

    NirogScaffold(
        title = stringResource(R.string.profile_title),
        isRefreshing = s.refreshing,
        onRefresh = vm::load,
    ) {
        InfoCard(containerColor = NirogTokens.HeroMint) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(NirogTokens.Primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        profileInitialsFor(s.profile.fullName, s.profile.phone),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        s.profile.fullName.ifBlank { "Patient account" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (s.profile.phone.isNotBlank()) {
                        Text(
                            s.profile.phone,
                            style = MaterialTheme.typography.bodyMedium,
                            color = NirogTokens.SecondaryText,
                        )
                    }
                    if (s.profile.email.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                s.profile.email,
                                style = MaterialTheme.typography.bodySmall,
                                color = NirogTokens.Primary,
                            )
                            if (s.profile.emailVerified) {
                                MetadataPill(
                                    text = "Verified",
                                    containerColor = NirogTokens.SuccessContainer,
                                    contentColor = NirogTokens.Success,
                                    icon = NirogIcons.CheckCircle,
                                )
                            } else {
                                MetadataPill(
                                    text = "Unverified",
                                    containerColor = NirogTokens.WarningContainer,
                                    contentColor = NirogTokens.Warning,
                                )
                            }
                        }
                    }
                }
            }
        }

        OutlinedTextField(
            value = s.profile.fullName,
            onValueChange = vm::onName,
            label = { Text("Full name") },
            singleLine = true,
            shape = RoundedCornerShape(NirogTokens.InputRadius),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = s.profile.email,
            onValueChange = vm::onEmail,
            label = { Text("Email (optional)") },
            placeholder = { Text("name@example.com") },
            supportingText = {
                Text(
                    if (s.profile.emailVerified && s.profile.email.isNotBlank()) {
                        "Verified email for Khalti receipts and report updates."
                    } else {
                        "Used for Khalti checkout receipts and report updates."
                    },
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(NirogTokens.InputRadius),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(),
        )
        if (s.profile.email.isNotBlank() && !s.profile.emailVerified) {
            InfoCard(containerColor = NirogTokens.HeroMint) {
                if (!s.emailOtpSent) {
                    Text(
                        "Verify your email to confirm receipt and report notifications.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NirogTokens.SecondaryText,
                    )
                    ErrorText(s.emailOtpError)
                    SecondaryButton(
                        text = if (s.emailOtpBusy) "Sending code..." else "Verify email address",
                        onClick = vm::sendEmailOtp,
                        enabled = !s.emailOtpBusy && !s.busy,
                    )
                } else {
                    OutlinedTextField(
                        value = s.emailOtpCode,
                        onValueChange = vm::onEmailOtpCode,
                        label = { Text("Email verification code") },
                        singleLine = true,
                        shape = RoundedCornerShape(NirogTokens.InputRadius),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (DevConfig.ENABLED && !s.emailDevOtp.isNullOrBlank()) {
                        Text(
                            "Dev email OTP: ${s.emailDevOtp}",
                            style = MaterialTheme.typography.bodySmall,
                            color = NirogTokens.Primary,
                        )
                    }
                    ErrorText(s.emailOtpError)
                    PrimaryButton(
                        text = "Confirm email code",
                        onClick = vm::verifyEmailOtp,
                        enabled = !s.emailOtpBusy,
                        loading = s.emailOtpBusy,
                    )
                    TextButton(
                        onClick = vm::sendEmailOtp,
                        enabled = !s.emailOtpBusy,
                    ) {
                        Text("Resend email code")
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = s.profile.dob,
                onValueChange = vm::onDob,
                label = { Text("Date of birth") },
                placeholder = { Text("DD/MM/YYYY") },
                singleLine = true,
                shape = RoundedCornerShape(NirogTokens.InputRadius),
                modifier = Modifier.weight(1.2f),
            )
            OutlinedTextField(
                value = s.profile.gender,
                onValueChange = vm::onGender,
                label = { Text("Gender") },
                singleLine = true,
                shape = RoundedCornerShape(NirogTokens.InputRadius),
                modifier = Modifier.weight(1f),
            )
        }
        ErrorText(s.error)
        PrimaryButton(stringResource(R.string.save_profile), vm::saveProfile, loading = s.busy)
        if (!s.statusMessage.isNullOrBlank()) {
            MetadataPill(
                text = s.statusMessage!!,
                containerColor = NirogTokens.SuccessContainer,
                contentColor = NirogTokens.Success,
                icon = NirogIcons.CheckCircle,
            )
        }

        Text("Saved address", style = MaterialTheme.typography.titleSmall)
        InfoCard(
            modifier = Modifier
                .clip(RoundedCornerShape(NirogTokens.CardRadius))
                .clickable {
                    cityInput = savedAddr?.city?.label ?: "Kathmandu"
                    streetInput = savedAddr?.street.orEmpty()
                    showAddAddress = true
                },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (savedAddr == null) {
                        Text("Tap to add home address", fontWeight = FontWeight.SemiBold)
                    } else {
                        Text("${savedAddr.street}, ${savedAddr.city.label}", fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        "Home collection across Kathmandu & Pokhara",
                        style = MaterialTheme.typography.bodySmall,
                        color = NirogTokens.SecondaryText,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(NirogTokens.MintSurface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = NirogIcons.Edit,
                        contentDescription = "Edit address",
                        tint = NirogTokens.Primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        Text("Settings & support", style = MaterialTheme.typography.titleSmall)
        InfoCard {
            SettingsRow(
                icon = NirogIcons.LockShield,
                title = "Privacy & data consent",
                subtitle = "How M-Nirog protects your reports",
                onClick = { showPrivacyDialog = true },
            )
            HorizontalDivider(color = NirogTokens.CardBorder)
            SettingsRow(
                icon = NirogIcons.Phone,
                title = "Help & support",
                subtitle = "Call M-Nirog patient support",
                onClick = { SupportHelper.contactSupport(context) },
            )
            HorizontalDivider(color = NirogTokens.CardBorder)
            SettingsRow(
                icon = NirogIcons.Info,
                title = "App version",
                trailing = "v${BuildConfig.VERSION_NAME}",
                onClick = null,
            )
        }

        SecondaryButton(
            text = "Sign out",
            urgent = true,
            onClick = { showSignOutConfirm = true },
        )
    }

    if (showAddAddress) {
        AlertDialog(
            onDismissRequest = { showAddAddress = false },
            title = { Text(if (savedAddr == null) "Add address" else "Update address") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = cityInput,
                        onValueChange = { cityInput = it },
                        label = { Text("City (Kathmandu or Pokhara)") },
                        singleLine = true,
                        shape = RoundedCornerShape(NirogTokens.InputRadius),
                    )
                    OutlinedTextField(
                        value = streetInput,
                        onValueChange = { streetInput = it },
                        label = { Text("Street, area, landmark") },
                        shape = RoundedCornerShape(NirogTokens.InputRadius),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.addAddress(cityInput, streetInput)
                        showAddAddress = false
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddAddress = false }) { Text("Cancel") }
            },
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy & data consent") },
            text = {
                Text(
                    "M-Nirog stores your contact details, pickup address, and lab results securely only to deliver home blood collection, doctor advice, and your personal health archive. Notifications never display lab values.",
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") }
            },
        )
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text("Sign out of M-Nirog?") },
            text = { Text("You can sign back in anytime with your phone number.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutConfirm = false
                        onSignOut()
                    },
                ) { Text("Sign out", color = NirogTokens.Urgent) }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailing: String? = null,
    onClick: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(NirogTokens.SmallRadius))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(NirogTokens.MintSurface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = NirogTokens.Primary, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = NirogTokens.SecondaryText)
            }
        }
        if (!trailing.isNullOrBlank()) {
            Text(trailing, style = MaterialTheme.typography.bodySmall, color = NirogTokens.SecondaryText)
        } else if (onClick != null) {
            Icon(
                imageVector = NirogIcons.ChevronRight,
                contentDescription = null,
                tint = NirogTokens.SecondaryText,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
fun HealthRecordsScreen(
    vm: ProfileViewModel,
    onBack: () -> Unit,
    onOpenRecord: (HealthRecord) -> Unit,
    onAddRecord: () -> Unit,
) {
    val context = LocalContext.current
    val s by vm.state.collectAsState()
    var previewPdfUri by remember { mutableStateOf<Uri?>(null) }
    var recordToDelete by remember { mutableStateOf<HealthRecord?>(null) }

    LaunchedEffect(Unit) { vm.load() }

    NirogScaffold(
        title = stringResource(R.string.health_records),
        onBack = onBack,
        isRefreshing = s.refreshing,
        onRefresh = vm::load,
    ) {
        ErrorText(s.error)
        if (s.records.isEmpty()) {
            InfoCard(containerColor = NirogTokens.HeroMint) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(NirogIcons.DocumentScan, contentDescription = null, tint = NirogTokens.Primary, modifier = Modifier.size(22.dp))
                    Text("No health records yet", fontWeight = FontWeight.Bold)
                }
                Text("Upload or scan your past lab reports and prescriptions.")
            }
        } else {
            s.records.forEach { rec ->
                InfoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(rec.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            MetadataPill(rec.type.label)
                            IconButton(
                                onClick = { recordToDelete = rec },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = NirogIcons.Trash,
                                    contentDescription = "Delete record",
                                    tint = NirogTokens.Urgent,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                    SummaryRow("Date", rec.dateLabel)
                    SecondaryButton(
                        "Open",
                        onClick = {
                            onOpenRecord(rec)
                            if (rec.fileUrl.isNullOrBlank()) {
                                Toast.makeText(context, "No file attached to this record.", Toast.LENGTH_SHORT).show()
                            } else {
                                vm.openRecordFile(rec) { uri, mime ->
                                    val opened = PdfHelper.openContentUri(context, uri, mime)
                                    if (!opened && mime.contains("pdf", ignoreCase = true)) {
                                        previewPdfUri = uri
                                    }
                                }
                            }
                        },
                    )
                }
            }
        }
        PrimaryButton("Add record", onAddRecord)
    }

    val activeUri = previewPdfUri
    if (activeUri != null) {
        PdfPreviewDialog(
            uri = activeUri,
            title = "Health Record PDF",
            onDismiss = { previewPdfUri = null },
        )
    }

    val deleting = recordToDelete
    if (deleting != null) {
        AlertDialog(
            onDismissRequest = { recordToDelete = null },
            title = { Text("Delete health record?") },
            text = { Text("Delete \"${deleting.title}\"? This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.deleteRecord(deleting.id)
                        recordToDelete = null
                    },
                ) { Text("Delete", color = NirogTokens.Urgent) }
            },
            dismissButton = {
                TextButton(onClick = { recordToDelete = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
fun AddRecordScreen(
    vm: ProfileViewModel,
    onBack: () -> Unit,
    onScanWithCamera: () -> Unit,
    onChooseFile: () -> Unit,
) {
    val context = LocalContext.current
    val s by vm.state.collectAsState()
    var title by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(RecordType.LAB_REPORT) }
    var date by remember { mutableStateOf("") }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            var name = "Selected document"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) {
                    name = cursor.getString(idx) ?: name
                }
            }
            vm.onFilePicked(name, uri.toString())
        }
    }

    var pendingScanUri by rememberSaveable { mutableStateOf<String?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingScanUri
        if (success && !uri.isNullOrBlank()) {
            vm.onFilePicked("Camera scan.jpg", uri)
        } else {
            Toast.makeText(context, "Camera scan cancelled. Tap the checkmark in Camera to save.", Toast.LENGTH_SHORT).show()
        }
    }

    fun launchCameraScan() {
        runCatching {
            val dir = File(context.cacheDir, "camera").apply { mkdirs() }
            val file = File(dir, "record_scan_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingScanUri = uri.toString()
            cameraLauncher.launch(uri)
        }.onFailure {
            Toast.makeText(context, "Camera unavailable on this device.", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            launchCameraScan()
        } else {
            Toast.makeText(context, "Camera permission is required.", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(s.saved) {
        if (s.saved) {
            vm.consumeSaved()
            onBack()
        }
    }

    NirogScaffold("Add record", onBack = onBack) {
        PrimaryButton(
            "Scan with camera",
            onClick = {
                onScanWithCamera()
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    launchCameraScan()
                } else {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            },
        )
        SecondaryButton(
            "Choose a file",
            onClick = {
                onChooseFile()
                filePicker.launch(arrayOf("application/pdf", "image/*"))
            },
        )
        if (!s.selectedFileName.isNullOrBlank()) {
            MetadataPill("Selected: ${s.selectedFileName}")
        }
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Title") },
            placeholder = { Text("e.g. Blood test") },
            singleLine = true,
            shape = RoundedCornerShape(NirogTokens.InputRadius),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RecordType.entries.forEach { option ->
                SelectionPill(
                    label = option.label,
                    selected = type == option,
                    onClick = { type = option },
                )
            }
        }
        OutlinedTextField(
            value = date,
            onValueChange = { date = it },
            label = { Text("Date") },
            placeholder = { Text("DD / MM / YYYY") },
            singleLine = true,
            shape = RoundedCornerShape(NirogTokens.InputRadius),
            modifier = Modifier.fillMaxWidth(),
        )
        ErrorText(s.error)
        PrimaryButton("Save record", onClick = { vm.saveRecord(title, type, date) }, loading = s.busy)
    }
}
