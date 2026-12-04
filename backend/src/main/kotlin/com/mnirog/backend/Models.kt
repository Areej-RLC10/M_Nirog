package com.mnirog.backend

import kotlinx.serialization.Serializable

@Serializable
data class ErrorResponse(
    val code: String,
    val message: String,
)

@Serializable
data class SendOtpRequest(
    val phone: String,
    val appType: String = "PATIENT",
)

@Serializable
data class SendEmailOtpRequest(
    val email: String,
)

@Serializable
data class SendEmailOtpResponse(
    val sent: Boolean,
    val email: String,
    val devOtp: String? = null,
)

@Serializable
data class VerifyEmailOtpRequest(
    val email: String,
    val code: String,
)

@Serializable
data class SendOtpResponse(
    val sent: Boolean,
    val phone: String,
    val devOtp: String? = null,
)

@Serializable
data class VerifyOtpRequest(
    val phone: String,
    val code: String,
)

@Serializable
data class RefreshTokenRequest(
    val refreshToken: String,
)

@Serializable
data class AuthResponse(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val phone: String,
    val role: String,
    val consentVersion: String?,
    val fullName: String = "",
    val isOwner: Boolean = false,
    val city: String = "",
)

@Serializable
data class SessionInfoResponse(
    val userId: String,
    val phone: String,
    val fullName: String,
    val role: String,
    val isOwner: Boolean,
    val city: String,
    val nmcNumber: String,
    val consentVersion: String?,
)

@Serializable
data class ConsentRequest(
    val version: String,
)

@Serializable
data class PackageDto(
    val id: String,
    val name: String,
    val priceNpr: Int,
    val pricePaisa: Int,
    val fastingHours: Int,
    val description: String,
    val includedTests: List<String>,
    val isActive: Boolean = true,
)

@Serializable
data class SlotDayDto(
    val dateIso: String,
    val label: String,
)

@Serializable
data class SlotDto(
    val id: String,
    val city: String,
    val dateIso: String,
    val label: String,
    val remaining: Int,
)

@Serializable
data class CreateBookingRequest(
    val packageId: String,
    val slotId: String,
    val city: String,
    val addressLine: String,
)

@Serializable
data class RescheduleBookingRequest(
    val slotId: String,
    val city: String? = null,
    val addressLine: String? = null,
)

@Serializable
data class BookingDto(
    val id: String,
    val packageId: String,
    val packageName: String,
    val slotId: String,
    val city: String,
    val dateLabel: String,
    val slotLabel: String,
    val addressLine: String,
    val totalNpr: Int,
    val pricePaisa: Int,
    val status: String,
    val holdExpiresAtMs: Long?,
    val updatedAtMs: Long,
    val pickerName: String? = null,
    val pickerPhone: String? = null,
    val recollectionReason: String? = null,
    val recollectionCount: Int = 0,
    val verificationDeadlineMs: Long? = null,
    val isUrgent: Boolean = false,
    val paymentProvider: String? = null,
    val paymentTransactionId: String? = null,
    val paidAtMs: Long? = null,
    val paymentStatus: String? = null,
)

@Serializable
data class CancelBookingResponse(
    val status: String,
    val refundInitiated: Boolean = false,
)

@Serializable
data class AddressDto(
    val id: String,
    val city: String,
    val street: String,
    val landmark: String = "",
)

@Serializable
data class ProfileDto(
    val fullName: String,
    val email: String = "",
    val emailVerified: Boolean = false,
    val dob: String,
    val gender: String,
    val addresses: List<AddressDto>,
)

@Serializable
data class UpdateProfileRequest(
    val fullName: String,
    val email: String = "",
    val dob: String,
    val gender: String,
)

@Serializable
data class CreateAddressRequest(
    val city: String,
    val street: String,
    val landmark: String = "",
)

@Serializable
data class HealthRecordDto(
    val id: String,
    val title: String,
    val recordType: String,
    val recordDate: String,
    val fileUrl: String?,
    val mimeType: String,
    val createdAtMs: Long,
)

@Serializable
data class CreateHealthRecordRequest(
    val title: String,
    val recordType: String,
    val recordDate: String,
    val fileName: String = "",
    val mimeType: String = "application/octet-stream",
    val fileBase64: String = "",
)

@Serializable
data class PickerPickupDto(
    val id: String,
    val bookingId: String,
    val patientName: String,
    val patientPhone: String,
    val packageName: String,
    val dateLabel: String,
    val slotLabel: String,
    val address: String,
    val city: String,
    val status: String,
    val sampleCode: String? = null,
    val arrivedAtMs: Long? = null,
    val hasPhotoProof: Boolean = false,
)

@Serializable
data class CollectSampleRequest(
    val sampleCode: String,
)

@Serializable
data class NoShowRequest(
    val photoBase64: String,
)

@Serializable
data class LabValueDto(
    val id: String,
    val name: String,
    val value: String,
    val unit: String,
    val referenceLow: String,
    val referenceHigh: String,
    val flag: String = "NORMAL",
    val flaggedByPatient: Boolean = false,
    val patientNote: String? = null,
)

@Serializable
data class ReportDetailDto(
    val bookingId: String,
    val packageName: String,
    val dateLabel: String,
    val values: List<LabValueDto>,
    val doctorName: String? = null,
    val doctorNmcNumber: String? = null,
    val doctorNote: String? = null,
    val isUrgent: Boolean = false,
    val verificationDeadlineMs: Long? = null,
    val hasPdf: Boolean = false,
)

@Serializable
data class FlagValueRequest(
    val valueId: String,
    val note: String,
)

@Serializable
data class DevStatusRequest(
    val status: String,
    val urgent: Boolean = false,
    val reason: String? = null,
)

@Serializable
data class KhaltiInitiateResponse(
    val pidx: String,
    val paymentUrl: String,
    val returnUrl: String,
    val amountPaisa: Int,
    val expiresAt: String? = null,
)

@Serializable
data class KhaltiVerifyRequest(
    val pidx: String? = null,
)

@Serializable
data class KhaltiVerifyResponse(
    val paymentStatus: String,
    val transactionId: String? = null,
    val booking: BookingDto,
)

@Serializable
data class FcmTokenRequest(
    val token: String,
)

@Serializable
data class NotificationDto(
    val id: String,
    val bookingId: String? = null,
    val title: String,
    val body: String,
    val category: String,
    val isRead: Boolean,
    val createdAtMs: Long,
)

@Serializable
data class NotificationsResponse(
    val unreadCount: Int,
    val items: List<NotificationDto>,
)

@Serializable
data class PickerSummaryDto(
    val id: String,
    val fullName: String,
    val phone: String,
    val city: String,
    val activePickups: Int,
)

@Serializable
data class DispatcherBookingDto(
    val bookingId: String,
    val pickupId: String? = null,
    val patientName: String,
    val patientPhone: String,
    val packageName: String,
    val city: String,
    val dateLabel: String,
    val slotLabel: String,
    val addressLine: String,
    val status: String,
    val pickupStatus: String? = null,
    val pickerId: String? = null,
    val pickerName: String? = null,
    val pickerPhone: String? = null,
    val arrivedAtMs: Long? = null,
    val hasPhotoProof: Boolean = false,
    val recollectionReason: String? = null,
    val recollectionCount: Int = 0,
)

@Serializable
data class DispatcherOverviewDto(
    val unassignedBookings: List<DispatcherBookingDto>,
    val activePickups: List<DispatcherBookingDto>,
    val noShowQueue: List<DispatcherBookingDto>,
    val pickers: List<PickerSummaryDto>,
)

@Serializable
data class AssignPickerRequest(
    val pickerId: String,
    val reason: String? = null,
)

@Serializable
data class DispatcherNoShowRecollectRequest(
    val reason: String,
)

@Serializable
data class LabQueueItemDto(
    val bookingId: String,
    val packageId: String,
    val packageName: String,
    val patientName: String,
    val city: String,
    val dateLabel: String,
    val slotLabel: String,
    val status: String,
    val sampleBarcode: String? = null,
    val assignedLabId: String? = null,
    val includedTests: List<String>,
    val values: List<LabValueDto>,
    val flaggedReason: String? = null,
    val hasPdf: Boolean = false,
    val isUrgent: Boolean = false,
    val recollectionCount: Int = 0,
)

@Serializable
data class LabReceiveRequest(
    val barcode: String,
)

@Serializable
data class LabValueInput(
    val id: String = "",
    val name: String,
    val value: String,
    val unit: String,
    val referenceLow: String,
    val referenceHigh: String,
    val flag: String? = null,
)

@Serializable
data class UploadLabReportRequest(
    val values: List<LabValueInput>,
    val pdfBase64: String = "",
    val urgent: Boolean = false,
)

@Serializable
data class RejectSampleRequest(
    val reason: String,
)

@Serializable
data class DoctorQueueItemDto(
    val bookingId: String,
    val packageName: String,
    val patientName: String,
    val patientGender: String,
    val patientDob: String,
    val city: String,
    val dateLabel: String,
    val status: String,
    val assignedDoctorId: String? = null,
    val values: List<LabValueDto>,
    val isUrgent: Boolean = false,
    val hasPdf: Boolean = false,
    val verificationDeadlineMs: Long? = null,
    val flaggedReason: String? = null,
)

@Serializable
data class DoctorCompleteRequest(
    val advice: String,
    val nmcNumber: String? = null,
    val doctorName: String? = null,
    val urgent: Boolean? = null,
)

@Serializable
data class DoctorReturnRequest(
    val reason: String,
)

@Serializable
data class AdminUserDto(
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

@Serializable
data class CreateStaffUserRequest(
    val phone: String,
    val fullName: String,
    val role: String,
    val city: String = "",
    val nmcNumber: String = "",
)

@Serializable
data class UpdateStaffUserRequest(
    val fullName: String,
    val role: String,
    val city: String = "",
    val nmcNumber: String = "",
)

@Serializable
data class ToggleUserActiveRequest(
    val active: Boolean,
    val reason: String = "",
)

@Serializable
data class AdminBookingSummaryDto(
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
    val pickerName: String? = null,
    val paymentStatus: String? = null,
    val paymentProvider: String? = null,
    val recollectionCount: Int = 0,
    val updatedAtMs: Long,
)

@Serializable
data class AdminOverrideReassignRequest(
    val pickerId: String,
    val reason: String,
)

@Serializable
data class AdminOverrideReasonRequest(
    val reason: String,
)

@Serializable
data class AdminRefundItemDto(
    val paymentId: String,
    val bookingId: String,
    val patientName: String,
    val patientPhone: String,
    val packageName: String,
    val amountPaisa: Int,
    val provider: String,
    val pidx: String? = null,
    val paymentStatus: String,
    val bookingStatus: String,
    val refundReason: String? = null,
    val refundedAtMs: Long? = null,
    val createdAtMs: Long,
)

@Serializable
data class AdminPackageUpdateRequest(
    val name: String,
    val priceNpr: Int,
    val fastingHours: Int,
    val description: String,
    val includedTests: List<String>,
    val isActive: Boolean = true,
)

@Serializable
data class AdminCreatePackageRequest(
    val id: String,
    val name: String,
    val priceNpr: Int,
    val fastingHours: Int,
    val description: String,
    val includedTests: List<String>,
    val isActive: Boolean = true,
)

@Serializable
data class TogglePackageStatusRequest(
    val active: Boolean,
)

@Serializable
data class AdminCloseDayRequest(
    val dateIso: String,
    val city: String = "ALL",
    val reason: String = "",
)

@Serializable
data class AdminCloseDayResponse(
    val updated: Int,
    val dateIso: String,
)

@Serializable
data class AdminGenerateSlotsRequest(
    val startDateIso: String = "",
    val days: Int = 7,
    val capacity: Int = 6,
    val city: String = "ALL",
)

@Serializable
data class AdminGenerateSlotsResponse(
    val created: Int,
    val startDateIso: String,
    val days: Int,
)

@Serializable
data class AdminSlotDto(
    val id: String,
    val city: String,
    val dateIso: String,
    val label: String,
    val capacity: Int,
    val bookedCount: Int,
    val remaining: Int,
)

@Serializable
data class AdminUpdateSlotRequest(
    val capacity: Int,
)

@Serializable
data class AuditLogDto(
    val id: String,
    val actorUserId: String? = null,
    val actorName: String? = null,
    val actorRole: String,
    val action: String,
    val targetType: String,
    val targetId: String,
    val reason: String,
    val createdAtMs: Long,
)
