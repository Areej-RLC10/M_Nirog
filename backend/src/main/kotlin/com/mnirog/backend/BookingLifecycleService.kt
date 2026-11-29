package com.mnirog.backend

import java.sql.Connection
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

object BookingLifecycleService {
    private val emailRegex = Regex("""^[^@\s]+@[^@\s]+\.[^@\s]+$""")

    @Volatile
    private var lastSlotDateNpt: LocalDate? = null

    private data class TransitionRule(
        val from: String,
        val to: String,
        val roles: Set<UserRole>,
        val allowSystem: Boolean = false,
    )

    private val transitionRules = listOf(
        TransitionRule("PENDING_PAYMENT", "PAID", setOf(UserRole.PATIENT, UserRole.ADMIN), allowSystem = true),
        TransitionRule("PENDING_PAYMENT", "EXPIRED", emptySet(), allowSystem = true),
        TransitionRule("PENDING_PAYMENT", "CANCELLED", setOf(UserRole.PATIENT, UserRole.ADMIN)),
        TransitionRule("PAID", "PICKER_ASSIGNED", setOf(UserRole.DISPATCHER, UserRole.ADMIN), allowSystem = true),
        TransitionRule("PAID", "CANCELLED", setOf(UserRole.PATIENT, UserRole.ADMIN)),
        TransitionRule("PICKER_ASSIGNED", "SAMPLE_COLLECTED", setOf(UserRole.PICKER, UserRole.ADMIN)),
        TransitionRule("PICKER_ASSIGNED", "PATIENT_NO_SHOW", setOf(UserRole.PICKER, UserRole.ADMIN)),
        TransitionRule("PICKER_ASSIGNED", "PICKER_ASSIGNED", setOf(UserRole.DISPATCHER, UserRole.ADMIN)),
        TransitionRule("PICKER_ASSIGNED", "RECOLLECTION_REQUIRED", setOf(UserRole.ADMIN)),
        TransitionRule("PICKER_ASSIGNED", "CANCELLED", setOf(UserRole.PATIENT, UserRole.ADMIN)),
        TransitionRule("PATIENT_NO_SHOW", "RECOLLECTION_REQUIRED", setOf(UserRole.DISPATCHER, UserRole.ADMIN)),
        TransitionRule("PATIENT_NO_SHOW", "PICKER_ASSIGNED", setOf(UserRole.DISPATCHER, UserRole.ADMIN)),
        TransitionRule("PATIENT_NO_SHOW", "CANCELLED", setOf(UserRole.ADMIN)),
        TransitionRule("SAMPLE_COLLECTED", "AT_LAB", setOf(UserRole.LAB, UserRole.ADMIN)),
        TransitionRule("SAMPLE_COLLECTED", "RECOLLECTION_REQUIRED", setOf(UserRole.LAB, UserRole.ADMIN)),
        TransitionRule("SAMPLE_COLLECTED", "CANCELLED", setOf(UserRole.ADMIN, UserRole.LAB)),
        TransitionRule("AT_LAB", "TESTING", setOf(UserRole.LAB, UserRole.ADMIN)),
        TransitionRule("AT_LAB", "RECOLLECTION_REQUIRED", setOf(UserRole.LAB, UserRole.ADMIN)),
        TransitionRule("AT_LAB", "CANCELLED", setOf(UserRole.ADMIN, UserRole.LAB)),
        TransitionRule("TESTING", "REPORT_UPLOADED", setOf(UserRole.LAB, UserRole.ADMIN)),
        TransitionRule("TESTING", "AWAITING_VERIFICATION", setOf(UserRole.LAB, UserRole.ADMIN)),
        TransitionRule("TESTING", "RECOLLECTION_REQUIRED", setOf(UserRole.LAB, UserRole.ADMIN)),
        TransitionRule("TESTING", "CANCELLED", setOf(UserRole.ADMIN, UserRole.LAB)),
        TransitionRule("REPORT_UPLOADED", "AWAITING_VERIFICATION", setOf(UserRole.LAB, UserRole.ADMIN), allowSystem = true),
        TransitionRule("REPORT_UPLOADED", "DOCTOR_REVIEW", setOf(UserRole.PATIENT), allowSystem = true),
        TransitionRule("REPORT_UPLOADED", "CORRECTION_REQUIRED", setOf(UserRole.PATIENT, UserRole.DOCTOR, UserRole.ADMIN)),
        TransitionRule("AWAITING_VERIFICATION", "DOCTOR_REVIEW", setOf(UserRole.PATIENT), allowSystem = true),
        TransitionRule("AWAITING_VERIFICATION", "CORRECTION_REQUIRED", setOf(UserRole.PATIENT, UserRole.DOCTOR, UserRole.ADMIN)),
        TransitionRule("CORRECTION_REQUIRED", "TESTING", setOf(UserRole.LAB, UserRole.ADMIN)),
        TransitionRule("CORRECTION_REQUIRED", "AWAITING_VERIFICATION", setOf(UserRole.LAB, UserRole.ADMIN)),
        TransitionRule("CORRECTION_REQUIRED", "RECOLLECTION_REQUIRED", setOf(UserRole.LAB, UserRole.ADMIN)),
        TransitionRule("CORRECTION_REQUIRED", "CANCELLED", setOf(UserRole.LAB, UserRole.ADMIN)),
        TransitionRule("DOCTOR_REVIEW", "COMPLETED", setOf(UserRole.DOCTOR, UserRole.ADMIN)),
        TransitionRule("DOCTOR_REVIEW", "CORRECTION_REQUIRED", setOf(UserRole.DOCTOR, UserRole.ADMIN)),
        TransitionRule("RECOLLECTION_REQUIRED", "PAID", setOf(UserRole.PATIENT)),
        TransitionRule("RECOLLECTION_REQUIRED", "PICKER_ASSIGNED", setOf(UserRole.PATIENT, UserRole.DISPATCHER, UserRole.ADMIN), allowSystem = true),
        TransitionRule("RECOLLECTION_REQUIRED", "CANCELLED", setOf(UserRole.ADMIN), allowSystem = true),
    )

    fun canTransition(
        fromStatus: String,
        toStatus: String,
        actorRole: UserRole?,
        isSystem: Boolean = false,
    ): Boolean {
        return transitionRules.any { rule ->
            rule.from == fromStatus &&
                rule.to == toStatus &&
                ((isSystem && rule.allowSystem) || (actorRole != null && actorRole in rule.roles))
        }
    }

    fun isValidEmailOrBlank(raw: String): Boolean {
        val trimmed = raw.trim()
        return trimmed.isEmpty() || emailRegex.matches(trimmed)
    }

    fun canCancelBooking(bookingStatus: String, pickupStatus: String?): Boolean {
        return when (bookingStatus) {
            "PENDING_PAYMENT", "PAID" -> true
            "PICKER_ASSIGNED" -> pickupStatus == null || pickupStatus == "ASSIGNED"
            else -> false
        }
    }

    fun canRescheduleBooking(bookingStatus: String, pickupStatus: String?): Boolean {
        return when (bookingStatus) {
            "PENDING_PAYMENT", "PAID", "RECOLLECTION_REQUIRED" -> true
            "PICKER_ASSIGNED" -> pickupStatus == null || pickupStatus == "ASSIGNED"
            else -> false
        }
    }

    fun computeLabFlag(value: String, lowRaw: String, highRaw: String, explicitFlag: String?): String {
        val normalizedExplicit = explicitFlag?.trim()?.uppercase()?.takeIf {
            it in setOf("NORMAL", "LOW", "HIGH", "CRITICAL")
        }
        if (normalizedExplicit != null && normalizedExplicit != "NORMAL") {
            return normalizedExplicit
        }
        val num = value.trim().toDoubleOrNull() ?: return normalizedExplicit ?: "NORMAL"
        val low = lowRaw.trim().toDoubleOrNull()
        val high = highRaw.trim().toDoubleOrNull()
        return when {
            low != null && num < low -> "LOW"
            high != null && num > high -> "HIGH"
            else -> normalizedExplicit ?: "NORMAL"
        }
    }

    fun ensureRollingSlots(conn: Connection, daysAhead: Int = 5) {
        val todayNpt = LocalDate.now(ZoneId.of("Asia/Kathmandu"))
        val cities = listOf("KTM", "PKR")
        val labels = listOf("07:00-09:00", "09:00-11:00", "11:00-13:00")
        conn.prepareStatement(
            """
            INSERT INTO slots (id, city, date_iso, label, capacity, booked_count)
            VALUES (?, ?, ?, ?, 6, 0)
            ON CONFLICT (city, date_iso, label) DO NOTHING
            """.trimIndent(),
        ).use { ps ->
            for (day in 1..daysAhead) {
                val dateIso = todayNpt.plusDays(day.toLong()).toString()
                for (city in cities) {
                    for (label in labels) {
                        ps.setString(1, "${city}_${dateIso}_${label}")
                        ps.setString(2, city)
                        ps.setString(3, dateIso)
                        ps.setString(4, label)
                        ps.addBatch()
                    }
                }
            }
            ps.executeBatch()
        }
        lastSlotDateNpt = todayNpt
    }

    fun ensureRollingSlotsIfNeeded() {
        val todayNpt = LocalDate.now(ZoneId.of("Asia/Kathmandu"))
        if (lastSlotDateNpt != todayNpt) {
            Database.useConnection { conn -> ensureRollingSlots(conn) }
        }
    }

    fun recordStatusHistory(
        conn: Connection,
        bookingId: String,
        fromStatus: String?,
        toStatus: String,
        actorUserId: String? = null,
        note: String = "",
        now: Long = System.currentTimeMillis(),
    ) {
        conn.prepareStatement(
            """
            INSERT INTO booking_status_history (id, booking_id, from_status, to_status, actor_user_id, note, created_at_ms)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
        ).use { ps ->
            ps.setString(1, UUID.randomUUID().toString())
            ps.setString(2, bookingId)
            if (fromStatus != null) ps.setString(3, fromStatus) else ps.setNull(3, java.sql.Types.VARCHAR)
            ps.setString(4, toStatus)
            if (actorUserId != null) ps.setString(5, actorUserId) else ps.setNull(5, java.sql.Types.VARCHAR)
            ps.setString(6, note)
            ps.setLong(7, now)
            ps.executeUpdate()
        }
    }

    fun autoAssignPicker(
        conn: Connection,
        bookingId: String,
        actorUserId: String? = null,
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        val bookingCity = conn.prepareStatement("SELECT city FROM bookings WHERE id = ?").use { ps ->
            ps.setString(1, bookingId)
            ps.executeQuery().use { rs -> if (rs.next()) rs.getString("city") else "" }
        }
        val pickerId = conn.prepareStatement(
            """
            SELECT u.id
            FROM users u
            LEFT JOIN pickups pk ON pk.picker_id = u.id AND pk.status IN ('ASSIGNED', 'ARRIVED')
            WHERE u.role = 'PICKER'
              AND u.is_active = TRUE
              AND (u.city = ? OR u.city = '')
            GROUP BY u.id, u.city, u.created_at_ms
            ORDER BY CASE WHEN u.city = ? THEN 0 ELSE 1 END, COUNT(pk.id) ASC, u.created_at_ms ASC
            LIMIT 1
            """.trimIndent(),
        ).use { ps ->
            ps.setString(1, bookingCity)
            ps.setString(2, bookingCity)
            ps.executeQuery().use { rs -> if (rs.next()) rs.getString("id") else null }
        } ?: return false

        val inserted = conn.prepareStatement(
            """
            INSERT INTO pickups (id, booking_id, picker_id, status, updated_at_ms)
            VALUES (?, ?, ?, 'ASSIGNED', ?)
            ON CONFLICT (booking_id) DO NOTHING
            """.trimIndent(),
        ).use { ps ->
            ps.setString(1, "pk-${bookingId.take(8)}")
            ps.setString(2, bookingId)
            ps.setString(3, pickerId)
            ps.setLong(4, now)
            ps.executeUpdate()
        }

        if (inserted == 0) {
            return false
        }

        val updated = conn.prepareStatement(
            """
            UPDATE bookings
            SET status = 'PICKER_ASSIGNED', hold_expires_at_ms = NULL, updated_at_ms = ?
            WHERE id = ? AND status = 'PAID'
            """.trimIndent(),
        ).use { ps ->
            ps.setLong(1, now)
            ps.setString(2, bookingId)
            ps.executeUpdate()
        }

        if (updated > 0) {
            recordStatusHistory(
                conn = conn,
                bookingId = bookingId,
                fromStatus = "PAID",
                toStatus = "PICKER_ASSIGNED",
                actorUserId = actorUserId,
                note = "Auto-assigned picker $pickerId ($bookingCity)",
                now = now,
            )
            return true
        }
        return false
    }
}
