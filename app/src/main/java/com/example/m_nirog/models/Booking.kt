package com.example.m_nirog.models

enum class City(val code: String, val label: String) {
    KTM("KTM", "Kathmandu"),
    PKR("PKR", "Pokhara"),
}

data class SlotDay(val isoDate: String, val label: String)

data class TimeSlot(val id: String, val label: String, val remaining: Int) {
    val isFull: Boolean get() = remaining <= 0
}

enum class BookingStatus(val patientLabel: String) {
    PENDING_PAYMENT("Payment pending"),
    PAID("Booking confirmed"),
    PICKER_ASSIGNED("Picker assigned"),
    SAMPLE_COLLECTED("Sample collected"),
    AT_LAB("Sample at lab"),
    TESTING("Lab testing in progress"),
    RECOLLECTION_REQUIRED("New sample needed"),
    REPORT_UPLOADED("Report ready"),
    AWAITING_VERIFICATION("Please verify your results"),
    CORRECTION_REQUIRED("Correction in progress"),
    DOCTOR_REVIEW("Doctor reviewing"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled"),
    EXPIRED("Expired"),
    PATIENT_NO_SHOW("Pickup missed"),
    UNKNOWN("Updating");

    companion object {
        fun fromServer(value: String): BookingStatus = entries.firstOrNull { it.name == value } ?: UNKNOWN
    }
}

val BookingStatus.isPaymentConfirmed: Boolean
    get() = this == BookingStatus.PAID ||
        this == BookingStatus.PICKER_ASSIGNED ||
        this == BookingStatus.SAMPLE_COLLECTED ||
        this == BookingStatus.AT_LAB ||
        this == BookingStatus.TESTING ||
        this == BookingStatus.RECOLLECTION_REQUIRED ||
        this == BookingStatus.REPORT_UPLOADED ||
        this == BookingStatus.AWAITING_VERIFICATION ||
        this == BookingStatus.CORRECTION_REQUIRED ||
        this == BookingStatus.DOCTOR_REVIEW ||
        this == BookingStatus.COMPLETED

val TimelineSteps = listOf(
    BookingStatus.PAID,
    BookingStatus.PICKER_ASSIGNED,
    BookingStatus.SAMPLE_COLLECTED,
    BookingStatus.AT_LAB,
    BookingStatus.TESTING,
    BookingStatus.REPORT_UPLOADED,
    BookingStatus.AWAITING_VERIFICATION,
    BookingStatus.DOCTOR_REVIEW,
    BookingStatus.COMPLETED,
)

data class Booking(
    val id: String,
    val packageName: String,
    val pricePaisa: Int,
    val dateLabel: String,
    val slotLabel: String,
    val address: String,
    val status: BookingStatus,
    val holdExpiresAtMillis: Long,
    val pickerName: String? = null,
    val pickerPhone: String? = null,
    val recollectionReason: String? = null,
    val recollectionCount: Int = 0,
    val isUrgent: Boolean = false,
    val refundInitiated: Boolean = false,
    val cityCode: String = "KTM",
    val paymentProvider: String? = null,
    val paymentTransactionId: String? = null,
    val paidAtMillis: Long? = null,
    val paymentStatus: String? = null,
)

data class BookingRequest(
    val packageId: String,
    val city: City,
    val dateIso: String,
    val slotId: String,
    val address: String,
)

val BookingStatus.isFinal: Boolean
    get() = this == BookingStatus.CANCELLED ||
        this == BookingStatus.EXPIRED ||
        this == BookingStatus.PATIENT_NO_SHOW

val BookingStatus.timelineAnchor: BookingStatus
    get() = when (this) {
        BookingStatus.RECOLLECTION_REQUIRED -> BookingStatus.PICKER_ASSIGNED
        BookingStatus.CORRECTION_REQUIRED -> BookingStatus.AWAITING_VERIFICATION
        else -> this
    }
