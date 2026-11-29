package com.example.m_nirog.models

data class StaffSessionInfo(
    val userId: String = "",
    val phone: String = "",
    val fullName: String = "",
    val role: String = "",
    val isOwner: Boolean = false,
    val city: String = "",
    val nmcNumber: String = "",
)

data class PickerSummary(
    val id: String,
    val fullName: String,
    val phone: String,
    val city: String,
    val activePickups: Int,
)

data class DispatcherBooking(
    val bookingId: String,
    val pickupId: String?,
    val patientName: String,
    val patientPhone: String,
    val packageName: String,
    val city: String,
    val dateLabel: String,
    val slotLabel: String,
    val addressLine: String,
    val status: String,
    val pickupStatus: String?,
    val pickerId: String?,
    val pickerName: String?,
    val pickerPhone: String?,
    val arrivedAtMs: Long?,
    val hasPhotoProof: Boolean,
    val recollectionReason: String?,
    val recollectionCount: Int,
)

data class DispatcherOverview(
    val unassignedBookings: List<DispatcherBooking> = emptyList(),
    val activePickups: List<DispatcherBooking> = emptyList(),
    val noShowQueue: List<DispatcherBooking> = emptyList(),
    val pickers: List<PickerSummary> = emptyList(),
)

data class StaffLabValue(
    val id: String = "",
    val name: String,
    val value: String,
    val unit: String,
    val referenceLow: String,
    val referenceHigh: String,
    val flag: String = "NORMAL",
    val flaggedByPatient: Boolean = false,
    val patientNote: String? = null,
)

data class LabQueueItem(
    val bookingId: String,
    val packageId: String,
    val packageName: String,
    val patientName: String,
    val city: String,
    val dateLabel: String,
    val slotLabel: String,
    val status: String,
    val sampleBarcode: String?,
    val assignedLabId: String?,
    val includedTests: List<String>,
    val values: List<StaffLabValue>,
    val flaggedReason: String?,
    val hasPdf: Boolean,
    val isUrgent: Boolean,
    val recollectionCount: Int,
)

data class DoctorQueueItem(
    val bookingId: String,
    val packageName: String,
    val patientName: String,
    val patientGender: String,
    val patientDob: String,
    val city: String,
    val dateLabel: String,
    val status: String,
    val assignedDoctorId: String?,
    val values: List<StaffLabValue>,
    val isUrgent: Boolean,
    val hasPdf: Boolean,
    val verificationDeadlineMs: Long?,
    val flaggedReason: String?,
)

data class AdminUserItem(
    val id: String,
    val phone: String,
    val fullName: String,
    val role: String,
    val city: String,
    val nmcNumber: String,
    val isActive: Boolean,
    val isOwner: Boolean,
    val createdAtMs: Long,
)

data class AdminBookingItem(
    val id: String,
    val patientName: String,
    val patientPhone: String,
    val packageName: String,
    val city: String,
    val dateLabel: String,
    val slotLabel: String,
    val addressLine: String,
    val totalNpr: Int,
    val status: String,
    val pickerName: String?,
    val paymentStatus: String?,
    val paymentProvider: String?,
    val recollectionCount: Int,
    val updatedAtMs: Long,
)

data class AdminRefundItem(
    val paymentId: String,
    val bookingId: String,
    val patientName: String,
    val patientPhone: String,
    val packageName: String,
    val amountPaisa: Int,
    val provider: String,
    val pidx: String?,
    val paymentStatus: String,
    val bookingStatus: String,
    val refundReason: String?,
    val refundedAtMs: Long?,
    val createdAtMs: Long,
)

data class AdminSlotItem(
    val id: String,
    val city: String,
    val dateIso: String,
    val label: String,
    val capacity: Int,
    val bookedCount: Int,
    val remaining: Int,
)

data class AdminAuditLogItem(
    val id: String,
    val actorUserId: String?,
    val actorName: String?,
    val actorRole: String,
    val action: String,
    val targetType: String,
    val targetId: String,
    val reason: String,
    val createdAtMs: Long,
)

data class StaffReportPreview(
    val bookingId: String,
    val packageName: String,
    val dateLabel: String,
    val values: List<StaffLabValue>,
    val doctorName: String?,
    val doctorNmcNumber: String?,
    val doctorNote: String?,
    val isUrgent: Boolean,
    val hasPdf: Boolean,
)
