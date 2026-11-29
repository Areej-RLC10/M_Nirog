package com.example.m_nirog.data

import java.io.IOException
import java.net.SocketTimeoutException

/** Same codes as the backend error format: { "code": ..., "message": ... }. */
class AppError(
    val code: String,
    val serverMessage: String? = null,
) : IllegalStateException(serverMessage?.takeIf { it.isNotBlank() } ?: code)

fun Throwable.friendlyMessage(): String {
    val appErr = this as? AppError
    if (appErr != null) {
        return when (appErr.code) {
            "SLOT_FULL" -> "That slot just filled. Please pick another time."
            "CANCEL_NOT_ALLOWED" -> "A picker has been assigned, so this booking can no longer be cancelled."
            "HOLD_EXPIRED" -> "Your slot hold expired. Please book again."
            "PAYMENT_NOT_VERIFIED" -> "We could not confirm your payment yet. Please try again."
            "RESCHEDULE_NOT_ALLOWED" -> appErr.serverMessage?.takeIf { it.isNotBlank() }
                ?: "This booking can no longer be rescheduled."
            "KHALTI_UNREACHABLE" -> appErr.serverMessage?.takeIf { it.isNotBlank() }
                ?: "Khalti is taking longer than usual. Please tap Refresh status in a moment."
            "NOT_FOUND" -> appErr.serverMessage?.takeIf { it.isNotBlank() }
                ?: "We could not find what you requested."
            "DEV_DISABLED" -> "Developer shortcut is disabled in this environment."
            else -> appErr.serverMessage?.takeIf { it.isNotBlank() }
                ?: "Something went wrong. Please try again."
        }
    }
    return when (this) {
        is SocketTimeoutException -> "Request timed out. Please try again."
        is IOException -> "Cannot reach server. Check your connection and try again."
        is IllegalStateException -> {
            val m = message.orEmpty()
            if (m.contains("timeout", ignoreCase = true) || m.contains("timed out", ignoreCase = true)) {
                "Connection timed out. Please tap Refresh status in a moment."
            } else {
                m.ifBlank { "Something went wrong. Please try again." }
            }
        }
        else -> "Something went wrong. Please try again."
    }
}
