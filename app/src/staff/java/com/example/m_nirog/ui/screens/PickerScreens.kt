package com.example.m_nirog.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.example.m_nirog.ui.components.StaffLiveSyncEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.m_nirog.R
import com.example.m_nirog.core.DevConfig
import com.example.m_nirog.models.PickerJobStatus
import com.example.m_nirog.ui.components.BarcodeScannerDialog
import com.example.m_nirog.ui.components.EmptyStateCard
import com.example.m_nirog.ui.components.ErrorText
import com.example.m_nirog.ui.components.InfoCard
import com.example.m_nirog.ui.components.LoadingSkeletonCard
import com.example.m_nirog.ui.components.MetadataPill
import com.example.m_nirog.ui.components.NirogIcons
import com.example.m_nirog.ui.components.NirogScaffold
import com.example.m_nirog.ui.components.PrimaryButton
import com.example.m_nirog.ui.components.SecondaryButton
import com.example.m_nirog.ui.components.SelectionPill
import com.example.m_nirog.ui.components.SuccessBanner
import com.example.m_nirog.ui.components.SummaryRow
import com.example.m_nirog.ui.design.NirogTokens
import com.example.m_nirog.ui.viewmodels.PickerViewModel
import java.io.ByteArrayInputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
private fun pickerStatusColors(status: PickerJobStatus): Pair<Color, Color> = when {
    status == PickerJobStatus.ASSIGNED -> NirogTokens.MintSurface to NirogTokens.Primary
    status == PickerJobStatus.ARRIVED -> NirogTokens.WarningContainer to NirogTokens.Warning
    status.name.contains("NO_SHOW", ignoreCase = true) -> NirogTokens.UrgentContainer to NirogTokens.Urgent
    else -> NirogTokens.SuccessContainer to NirogTokens.Success
}

@Composable
fun PickerPickupsScreen(
    vm: PickerViewModel,
    isStaffSession: Boolean = false,
    onOpenPickup: (String) -> Unit,
    onBackToPatient: () -> Unit,
    onSignOut: () -> Unit = {},
) {
    val s by vm.state.collectAsState()
    var filterTab by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(Unit) { vm.load() }
    StaffLiveSyncEffect { vm.load(silent = true) }

    NirogScaffold(
        title = stringResource(R.string.picker_pickups_title),
        onBack = if (isStaffSession) null else onBackToPatient,
        isRefreshing = s.busy,
        onRefresh = vm::load,
        actions = {
            if (isStaffSession) {
                TextButton(onClick = onSignOut) {
                    Text("Sign out", color = NirogTokens.Primary, fontWeight = FontWeight.SemiBold)
                }
            }
        },
    ) {
        if (!s.liveMode && DevConfig.ENABLED) {
            InfoCard(containerColor = NirogTokens.HeroMint) {
                Text("Dev preview mode", fontWeight = FontWeight.SemiBold, color = NirogTokens.DeepText)
                Text(
                    "Sign out and log in with +977 9800000002 for live PostgreSQL picker jobs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NirogTokens.SecondaryText,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SelectionPill("All (${s.pickups.size})", filterTab == 0, { filterTab = 0 })
            SelectionPill(
                "Active (${s.pickups.count { it.status == PickerJobStatus.ASSIGNED || it.status == PickerJobStatus.ARRIVED }})",
                filterTab == 1,
                { filterTab = 1 },
            )
            SelectionPill(
                "Collected (${s.pickups.count { it.status == PickerJobStatus.COLLECTED }})",
                filterTab == 2,
                { filterTab = 2 },
            )
            SelectionPill(
                "No-Show (${s.pickups.count { it.status == PickerJobStatus.NO_SHOW }})",
                filterTab == 3,
                { filterTab = 3 },
            )
        }

        val visiblePickups = when (filterTab) {
            1 -> s.pickups.filter { it.status == PickerJobStatus.ASSIGNED || it.status == PickerJobStatus.ARRIVED }
            2 -> s.pickups.filter { it.status == PickerJobStatus.COLLECTED }
            3 -> s.pickups.filter { it.status == PickerJobStatus.NO_SHOW }
            else -> s.pickups
        }

        ErrorText(s.error, onRetry = vm::load)
        SuccessBanner(s.message, onDismiss = vm::clearFeedback)

        if (s.busy && s.pickups.isEmpty()) {
            LoadingSkeletonCard()
            LoadingSkeletonCard()
        } else if (visiblePickups.isEmpty()) {
            EmptyStateCard(
                icon = NirogIcons.HomeVisit,
                title = if (s.pickups.isEmpty()) "No assigned pickups yet" else "No pickups in this filter",
                body = if (s.pickups.isEmpty()) {
                    "Pull down or tap refresh when dispatch assigns a paid booking in your city."
                } else {
                    "Show all assigned pickups or pull down to refresh."
                },
                actionLabel = if (s.pickups.isEmpty()) "Refresh queue" else "Show all pickups",
                onAction = {
                    if (s.pickups.isEmpty()) vm.load() else filterTab = 0
                },
            )
        } else {
            Text(
                "${visiblePickups.size} job(s) · Pull down to refresh",
                style = MaterialTheme.typography.bodySmall,
                color = NirogTokens.SecondaryText,
            )
            visiblePickups.forEach { job ->
                val (badgeBg, badgeFg) = pickerStatusColors(job.status)
                InfoCard(
                    modifier = Modifier
                        .clip(RoundedCornerShape(NirogTokens.CardRadius))
                        .clickable {
                            vm.clearFeedback()
                            onOpenPickup(job.id)
                        },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            job.patientName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = NirogTokens.DeepText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        MetadataPill(text = job.status.label, containerColor = badgeBg, contentColor = badgeFg)
                    }
                    Text(
                        "${job.packageName} · ${job.dateLabel} · ${job.slotLabel}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NirogTokens.SecondaryText,
                    )
                    Text(
                        "${job.address}, ${job.city.label}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = NirogTokens.DeepText,
                    )
                    HorizontalDivider(color = NirogTokens.CardBorder)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (!job.noShowPhotoUri.isNullOrBlank()) "Doorway photo proof saved"
                            else "Manage arrival & sample",
                            style = MaterialTheme.typography.bodySmall,
                            color = NirogTokens.SecondaryText,
                        )
                        Text(
                            "Open job >",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = NirogTokens.Primary,
                        )
                    }
                }
            }
        }

        if (s.liveMode && DevConfig.ENABLED) {
            InfoCard(containerColor = NirogTokens.HeroMint) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Developer tools", fontWeight = FontWeight.SemiBold, color = NirogTokens.DeepText)
                        Text(
                            "Pull unassigned paid bookings in your city",
                            style = MaterialTheme.typography.bodySmall,
                            color = NirogTokens.SecondaryText,
                        )
                    }
                    TextButton(onClick = vm::assignPaidBookings, enabled = !s.busy) {
                        Text("Pull paid", fontWeight = FontWeight.SemiBold, color = NirogTokens.Primary)
                    }
                }
            }
        }
    }
}

@Composable
fun PickerPickupDetailScreen(
    pickupId: String,
    vm: PickerViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val s by vm.state.collectAsState()
    val job = s.find(pickupId) ?: return

    var barcodeInput by remember(job.id) { mutableStateOf(job.sampleCode.orEmpty()) }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var showFullPhoto by remember { mutableStateOf(false) }
    var showNoShowPanel by rememberSaveable(job.id) { mutableStateOf(!job.noShowPhotoUri.isNullOrBlank()) }
    var pendingPhotoUri by rememberSaveable(job.id) { mutableStateOf<String?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val photoSource = job.noShowPhotoUri
    val previewBitmap by produceState<ImageBitmap?>(initialValue = null, key1 = job.id, key2 = photoSource) {
        value = if (photoSource.isNullOrBlank()) {
            null
        } else if (photoSource == "server-uploaded") {
            val bytes = vm.fetchNoShowPhotoBytes(job.id)
            if (bytes != null && bytes.isNotEmpty()) {
                withContext(Dispatchers.IO) { decodeRotatedBitmap(bytes)?.asImageBitmap() }
            } else {
                null
            }
        } else {
            withContext(Dispatchers.IO) {
                val bytes = runCatching {
                    context.contentResolver.openInputStream(Uri.parse(photoSource))?.use { it.readBytes() }
                }.getOrNull()
                if (bytes != null && bytes.isNotEmpty()) decodeRotatedBitmap(bytes)?.asImageBitmap() else null
            }
        }
    }

    val arrivedAt = job.arrivedAtMillis
    val waitRemainingSec = if (arrivedAt == null) {
        15 * 60L
    } else {
        (((arrivedAt + 15 * 60 * 1000L) - now) / 1000L).coerceAtLeast(0L)
    }
    val waitCompleted = arrivedAt != null && waitRemainingSec == 0L

    LaunchedEffect(arrivedAt) {
        if (arrivedAt != null) {
            while (true) {
                now = System.currentTimeMillis()
                delay(1000)
            }
        }
    }

    val photoProofLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingPhotoUri
        if (success && !uri.isNullOrBlank()) {
            vm.attachNoShowPhoto(job.id, uri)
            showNoShowPanel = true
        } else {
            Toast.makeText(
                context,
                "Photo not captured. Tap the checkmark in Camera after taking the photo.",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun launchDoorwayCamera() {
        runCatching {
            val dir = File(context.cacheDir, "camera").apply { mkdirs() }
            val file = File(dir, "doorway_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            pendingPhotoUri = uri.toString()
            photoProofLauncher.launch(uri)
        }.onFailure {
            Toast.makeText(context, "Camera unavailable.", Toast.LENGTH_SHORT).show()
        }
    }

    val barcodePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            showBarcodeScanner = true
        } else {
            Toast.makeText(context, "Camera permission is required to scan barcodes.", Toast.LENGTH_SHORT).show()
        }
    }

    val photoPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            launchDoorwayCamera()
        } else {
            Toast.makeText(context, "Camera permission is required for doorway photo proof.", Toast.LENGTH_SHORT).show()
        }
    }

    val (badgeBg, badgeFg) = pickerStatusColors(job.status)

    NirogScaffold(stringResource(R.string.picker_pickup_detail_title), onBack = onBack) {
        InfoCard(containerColor = NirogTokens.HeroMint) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    job.patientName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = NirogTokens.DeepText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                MetadataPill(text = job.status.label, containerColor = badgeBg, contentColor = badgeFg)
            }
            SummaryRow("Package", job.packageName)
            SummaryRow("Schedule", "${job.dateLabel} · ${job.slotLabel}")
            SummaryRow("Address", "${job.address}, ${job.city.label}")
            if ((job.status == PickerJobStatus.ASSIGNED || job.status == PickerJobStatus.ARRIVED) &&
                job.patientPhone.isNotBlank()
            ) {
                SecondaryButton(
                    stringResource(R.string.picker_call_patient),
                    onClick = {
                        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${job.patientPhone}"))
                        runCatching { context.startActivity(intent) }
                    },
                )
            }
        }

        SuccessBanner(s.message, onDismiss = vm::clearFeedback)
        ErrorText(s.error)

        if (job.status == PickerJobStatus.ASSIGNED) {
            InfoCard {
                Text("Step 1 · Confirm arrival", fontWeight = FontWeight.SemiBold, color = NirogTokens.DeepText)
                Text(
                    "Tap when you arrive at ${job.address} to notify the patient and start the 15-minute wait timer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NirogTokens.SecondaryText,
                )
                PrimaryButton(
                    stringResource(R.string.picker_arrived),
                    onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.markArrived(job.id) },
                    loading = s.busy,
                )
            }
        }

        if (job.status == PickerJobStatus.ASSIGNED || job.status == PickerJobStatus.ARRIVED) {
            InfoCard {
                Text(
                    if (job.status == PickerJobStatus.ASSIGNED) "Step 2 · Sample collection" else "Sample collection",
                    fontWeight = FontWeight.SemiBold,
                    color = NirogTokens.DeepText,
                )
                OutlinedTextField(
                    value = barcodeInput,
                    onValueChange = { barcodeInput = it },
                    label = { Text(stringResource(R.string.picker_sample_code_label)) },
                    placeholder = { Text("e.g. MNR-482190") },
                    singleLine = true,
                    shape = RoundedCornerShape(NirogTokens.InputRadius),
                    modifier = Modifier.fillMaxWidth(),
                )
                SecondaryButton(
                    stringResource(R.string.picker_scan_barcode),
                    onClick = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            showBarcodeScanner = true
                        } else {
                            barcodePermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                )
                PrimaryButton(
                    stringResource(R.string.picker_confirm_collected),
                    onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.collectSample(job.id, barcodeInput) },
                    loading = s.busy,
                )
            }

            if (job.status == PickerJobStatus.ARRIVED) {
                InfoCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showNoShowPanel = !showNoShowPanel },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Patient unavailable? Report no-show",
                                fontWeight = FontWeight.SemiBold,
                                color = NirogTokens.DeepText,
                            )
                            Text(
                                if (waitCompleted) "15-min wait complete · photo proof required"
                                else "Requires 15-min wait and doorway photo proof",
                                style = MaterialTheme.typography.bodySmall,
                                color = NirogTokens.SecondaryText,
                            )
                        }
                        Text(
                            if (showNoShowPanel) "Hide" else "Open",
                            color = NirogTokens.Primary,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }

                    AnimatedVisibility(
                        visible = showNoShowPanel,
                        enter = expandVertically(tween(220)) + fadeIn(tween(200)),
                        exit = shrinkVertically(tween(180)) + fadeOut(tween(150)),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HorizontalDivider(color = NirogTokens.CardBorder)
                        if (!waitCompleted) {
                            MetadataPill(
                                text = stringResource(
                                    R.string.picker_wait_remaining,
                                    (waitRemainingSec / 60).toInt(),
                                    (waitRemainingSec % 60).toInt(),
                                ),
                                containerColor = NirogTokens.WarningContainer,
                                contentColor = NirogTokens.Warning,
                            )
                            if (DevConfig.ENABLED) {
                                TextButton(onClick = { vm.devCompleteWait(job.id) }) {
                                    Text("Dev: Fast-forward 15-min wait", color = NirogTokens.Primary)
                                }
                            }
                        } else {
                            MetadataPill(
                                text = stringResource(R.string.picker_wait_done),
                                containerColor = NirogTokens.SuccessContainer,
                                contentColor = NirogTokens.Success,
                            )
                        }

                        SecondaryButton(
                            if (photoSource.isNullOrBlank()) {
                                stringResource(R.string.picker_take_photo_proof)
                            } else {
                                "Retake doorway photo"
                            },
                            onClick = {
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                    PackageManager.PERMISSION_GRANTED
                                ) {
                                    launchDoorwayCamera()
                                } else {
                                    photoPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                        )
                        if (!photoSource.isNullOrBlank()) {
                            DoorwayPhotoThumbnail(
                                bitmap = previewBitmap,
                                onOpenFull = { showFullPhoto = true },
                            )
                        }
                        SecondaryButton(
                            stringResource(R.string.picker_mark_no_show),
                            onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.markNoShow(job.id) },
                            enabled = waitCompleted && !photoSource.isNullOrBlank() && !s.busy,
                            urgent = waitCompleted && !photoSource.isNullOrBlank(),
                        )
                        }
                    }
                }
            }
        } else if (!photoSource.isNullOrBlank()) {
            InfoCard {
                Text("Doorway photo proof", fontWeight = FontWeight.SemiBold, color = NirogTokens.DeepText)
                DoorwayPhotoThumbnail(
                    bitmap = previewBitmap,
                    onOpenFull = { showFullPhoto = true },
                )
            }
        }
    }

    if (showBarcodeScanner) {
        BarcodeScannerDialog(
            onScanned = { code ->
                barcodeInput = code
                showBarcodeScanner = false
                Toast.makeText(context, "Scanned barcode: $code", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showBarcodeScanner = false },
        )
    }

    if (showFullPhoto && previewBitmap != null) {
        Dialog(onDismissRequest = { showFullPhoto = false }) {
            Surface(color = NirogTokens.DialogSurface, shape = RoundedCornerShape(NirogTokens.DialogRadius), border = BorderStroke(1.dp, NirogTokens.CardBorder)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Doorway photo proof", fontWeight = FontWeight.SemiBold, color = NirogTokens.DeepText)
                        TextButton(onClick = { showFullPhoto = false }) {
                            Text("Close")
                        }
                    }
                    Image(
                        bitmap = previewBitmap!!,
                        contentDescription = "Doorway photo proof",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 480.dp)
                            .clip(RoundedCornerShape(NirogTokens.SmallRadius)),
                    )
                }
            }
        }
    }
}

@Composable
private fun DoorwayPhotoThumbnail(
    bitmap: ImageBitmap?,
    onOpenFull: () -> Unit,
) {
    val shape = RoundedCornerShape(NirogTokens.SmallRadius)
    if (bitmap == null) {
        Text(
            "Loading photo preview...",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Image(
                bitmap = bitmap,
                contentDescription = "Doorway photo thumbnail",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(shape)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                    .clickable(onClick = onOpenFull),
            )
            Text(
                "Tap thumbnail to view full photo",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun decodeRotatedBitmap(bytes: ByteArray, maxDim: Int = 1280): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sampleSize = 1
    while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
        sampleSize *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
    val orientation = runCatching {
        ByteArrayInputStream(bytes).use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    if (degrees == 0f) return decoded
    val matrix = Matrix().apply { postRotate(degrees) }
    val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    if (rotated != decoded) decoded.recycle()
    return rotated
}
