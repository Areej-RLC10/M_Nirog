package com.mnirog.backend

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.request.receive
import io.ktor.server.request.receiveText
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import kotlinx.serialization.json.Json
import java.sql.ResultSet
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private val adminJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

fun Route.registerAdminRoutes() {
    get("/users") {
        val roleFilter = call.request.queryParameters["role"]?.trim()?.uppercase().orEmpty()
        val users = Database.useConnection { conn ->
            conn.prepareStatement(
                """
                SELECT id, phone, full_name, role, city, nmc_number, is_active, is_owner, created_at_ms
                FROM users
                WHERE (? = '' OR role = ?)
                ORDER BY is_owner DESC, role ASC, created_at_ms DESC
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, roleFilter)
                ps.setString(2, roleFilter)
                ps.executeQuery().use { rs ->
                    buildList { while (rs.next()) add(mapAdminUser(rs)) }
                }
            }
        }
        call.respond(users)
    }

    post("/users") {
        val actor = call.activeUser()
        val req = call.receive<CreateStaffUserRequest>()
        val targetRole = UserRole.fromString(req.role)
        if (targetRole == null) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("INVALID_ROLE", "Select a valid staff role."))
            return@post
        }
        RbacPolicy.canCreateStaffUser(actor, targetRole)?.let { msg ->
            call.respond(HttpStatusCode.Forbidden, ErrorResponse("FORBIDDEN", msg))
            return@post
        }
        val phone = normalizeStaffPhone(req.phone)
        if (phone == null) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("INVALID_PHONE", "Enter a valid Nepal phone number (+97798...)."))
            return@post
        }
        val fullName = req.fullName.trim()
        if (fullName.isBlank()) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("VALIDATION_ERROR", "Full name is required."))
            return@post
        }
        val nmc = req.nmcNumber.trim()
        if (targetRole == UserRole.DOCTOR && nmc.isBlank()) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("NMC_REQUIRED", "NMC number is required for Doctor accounts."))
            return@post
        }
        val city = req.city.trim().uppercase().let { if (it in setOf("KTM", "PKR")) it else "" }
        val now = System.currentTimeMillis()
        val userId = "usr-${UUID.randomUUID().toString().take(8)}"

        val created = Database.transaction { conn ->
            val exists = conn.prepareStatement("SELECT 1 FROM users WHERE phone = ?").use { ps ->
                ps.setString(1, phone)
                ps.executeQuery().use { it.next() }
            }
            if (exists) return@transaction null
            conn.prepareStatement(
                """
                INSERT INTO users (id, phone, full_name, role, is_active, is_owner, city, nmc_number, consent_version, consented_at_ms, created_at_ms)
                VALUES (?, ?, ?, ?, TRUE, FALSE, ?, ?, '1.0', ?, ?)
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, userId)
                ps.setString(2, phone)
                ps.setString(3, fullName)
                ps.setString(4, targetRole.name)
                ps.setString(5, city)
                ps.setString(6, nmc)
                ps.setLong(7, now)
                ps.setLong(8, now)
                ps.executeUpdate()
            }
            AuditService.log(conn, actor, "ADMIN_CREATE_STAFF", "USER", userId, "Role=${targetRole.name}, City=$city", now = now)
            loadAdminUser(userId)
        }
        if (created == null) {
            call.respond(HttpStatusCode.Conflict, ErrorResponse("PHONE_EXISTS", "A user with this phone number already exists."))
        } else {
            call.respond(HttpStatusCode.Created, created)
        }
    }

    put("/users/{id}") {
        val actor = call.activeUser()
        val targetId = call.parameters["id"]!!
        val req = call.receive<UpdateStaffUserRequest>()
        val nextRole = UserRole.fromString(req.role)
        if (nextRole == null) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("INVALID_ROLE", "Select a valid staff role."))
            return@put
        }
        val fullName = req.fullName.trim()
        if (fullName.isBlank()) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("VALIDATION_ERROR", "Full name is required."))
            return@put
        }
        val nmc = if (nextRole == UserRole.DOCTOR) req.nmcNumber.trim() else ""
        if (nextRole == UserRole.DOCTOR && (nmc.length < 3 || nmc.any { !it.isDigit() })) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("NMC_REQUIRED", "Valid numeric NMC number is required for Doctor accounts."))
            return@put
        }
        val city = req.city.trim().uppercase().let { if (it in setOf("KTM", "PKR")) it else "" }
        val now = System.currentTimeMillis()
        val outcome = Database.transaction { conn ->
            val row = conn.prepareStatement("SELECT role, is_owner FROM users WHERE id = ? FOR UPDATE").use { ps ->
                ps.setString(1, targetId)
                ps.executeQuery().use { rs -> if (!rs.next()) null else rs.getString("role") to rs.getBoolean("is_owner") }
            } ?: return@transaction "NOT_FOUND" to null
            val currentRole = UserRole.fromString(row.first) ?: UserRole.PATIENT
            RbacPolicy.canEditStaffUser(actor, currentRole, row.second, nextRole)?.let { msg ->
                return@transaction "FORBIDDEN" to msg
            }
            conn.prepareStatement("UPDATE users SET full_name = ?, role = ?, city = ?, nmc_number = ? WHERE id = ?").use { ps ->
                ps.setString(1, fullName)
                ps.setString(2, nextRole.name)
                ps.setString(3, city)
                ps.setString(4, nmc)
                ps.setString(5, targetId)
                ps.executeUpdate()
            }
            AuditService.log(conn, actor, "ADMIN_EDIT_STAFF", "USER", targetId, "Role=${nextRole.name}, City=$city", now = now)
            "OK" to null
        }
        when (outcome.first) {
            "NOT_FOUND" -> call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "User not found"))
            "FORBIDDEN" -> call.respond(HttpStatusCode.Forbidden, ErrorResponse("FORBIDDEN", outcome.second!!))
            else -> call.respond(loadAdminUser(targetId)!!)
        }
    }

    post("/users/{id}/status") {
        val actor = call.activeUser()
        val targetId = call.parameters["id"]!!
        val req = call.receive<ToggleUserActiveRequest>()
        val now = System.currentTimeMillis()
        val outcome = Database.transaction { conn ->
            val row = conn.prepareStatement("SELECT role, is_owner FROM users WHERE id = ? FOR UPDATE").use { ps ->
                ps.setString(1, targetId)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) null else rs.getString("role") to rs.getBoolean("is_owner")
                }
            } ?: return@transaction "NOT_FOUND" to null
            val targetRole = UserRole.fromString(row.first) ?: UserRole.PATIENT
            RbacPolicy.canToggleUserActive(actor, targetId, targetRole, req.active)?.let { msg ->
                return@transaction "FORBIDDEN" to msg
            }
            if (row.second && !req.active) {
                return@transaction "FORBIDDEN" to "Owner account cannot be deactivated."
            }
            conn.prepareStatement("UPDATE users SET is_active = ? WHERE id = ?").use { ps ->
                ps.setBoolean(1, req.active)
                ps.setString(2, targetId)
                ps.executeUpdate()
            }
            AuditService.log(
                conn = conn,
                actor = actor,
                action = if (req.active) "ADMIN_ACTIVATE_USER" else "ADMIN_DEACTIVATE_USER",
                targetType = "USER",
                targetId = targetId,
                reason = req.reason.trim(),
                now = now,
            )
            "OK" to null
        }
        when (outcome.first) {
            "NOT_FOUND" -> call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "User not found"))
            "FORBIDDEN" -> call.respond(HttpStatusCode.Forbidden, ErrorResponse("FORBIDDEN", outcome.second!!))
            else -> call.respond(loadAdminUser(targetId)!!)
        }
    }

    get("/bookings") {
        val statusFilter = call.request.queryParameters["status"]?.trim()?.uppercase().orEmpty()
        val cityFilter = call.request.queryParameters["city"]?.trim()?.uppercase().orEmpty()
        val list = Database.useConnection { conn ->
            conn.prepareStatement(
                """
                SELECT b.id, u.full_name AS patient_name, u.phone AS patient_phone,
                       p.name AS package_name, b.city, s.date_iso, s.label AS slot_label,
                       b.address_line, b.total_npr, b.status, pu.full_name AS picker_name,
                       py.status AS payment_status, py.provider AS payment_provider,
                       b.recollection_count, b.updated_at_ms
                FROM bookings b
                JOIN users u ON u.id = b.user_id
                JOIN packages p ON p.id = b.package_id
                JOIN slots s ON s.id = b.slot_id
                LEFT JOIN pickups pk ON pk.booking_id = b.id
                LEFT JOIN users pu ON pu.id = pk.picker_id
                LEFT JOIN LATERAL (
                    SELECT status, provider FROM payments WHERE booking_id = b.id ORDER BY created_at_ms DESC LIMIT 1
                ) py ON TRUE
                WHERE (? = '' OR b.status = ?)
                  AND (? = '' OR b.city = ?)
                ORDER BY b.updated_at_ms DESC
                LIMIT 100
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, statusFilter)
                ps.setString(2, statusFilter)
                ps.setString(3, cityFilter)
                ps.setString(4, cityFilter)
                ps.executeQuery().use { rs ->
                    buildList {
                        while (rs.next()) {
                            add(
                                AdminBookingSummaryDto(
                                    id = rs.getString("id"),
                                    patientName = rs.getString("patient_name").ifBlank { rs.getString("patient_phone") },
                                    patientPhone = rs.getString("patient_phone"),
                                    packageName = rs.getString("package_name"),
                                    city = rs.getString("city"),
                                    dateLabel = formatDateLabel(rs.getString("date_iso")),
                                    slotLabel = rs.getString("slot_label"),
                                    addressLine = rs.getString("address_line"),
                                    totalNpr = rs.getInt("total_npr"),
                                    status = rs.getString("status"),
                                    pickerName = rs.getString("picker_name"),
                                    paymentStatus = rs.getString("payment_status"),
                                    paymentProvider = rs.getString("payment_provider"),
                                    recollectionCount = rs.getInt("recollection_count"),
                                    updatedAtMs = rs.getLong("updated_at_ms"),
                                ),
                            )
                        }
                    }
                }
            }
        }
        call.respond(list)
    }

    get("/bookings/{id}/report") {
        val actor = call.activeUser()
        val bookingId = call.parameters["id"]!!
        val reason = call.request.queryParameters["reason"]?.trim().orEmpty()
        if (reason.isBlank()) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("REASON_REQUIRED", "Audit reason is required to open medical reports."))
            return@get
        }
        val report = Database.transaction { conn ->
            val row = conn.prepareStatement(
                """
                SELECT p.name AS package_name, s.date_iso, b.verification_deadline_ms,
                       lr.summary_json, lr.doctor_name, lr.doctor_nmc, lr.doctor_advice, lr.is_urgent, lr.pdf_key
                FROM bookings b
                JOIN packages p ON p.id = b.package_id
                JOIN slots s ON s.id = b.slot_id
                JOIN lab_reports lr ON lr.booking_id = b.id
                WHERE b.id = ?
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, bookingId)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) null else ReportDetailDto(
                        bookingId = bookingId,
                        packageName = rs.getString("package_name"),
                        dateLabel = formatDateLabel(rs.getString("date_iso")),
                        values = runCatching { adminJson.decodeFromString<List<LabValueDto>>(rs.getString("summary_json")) }.getOrDefault(emptyList()),
                        doctorName = rs.getString("doctor_name").takeIf { it.isNotBlank() },
                        doctorNmcNumber = rs.getString("doctor_nmc").takeIf { it.isNotBlank() },
                        doctorNote = rs.getString("doctor_advice").takeIf { it.isNotBlank() },
                        isUrgent = rs.getBoolean("is_urgent"),
                        verificationDeadlineMs = rs.getObject("verification_deadline_ms")?.let { (it as Number).toLong() },
                        hasPdf = !rs.getString("pdf_key").isNullOrBlank(),
                    )
                }
            } ?: return@transaction null
            AuditService.log(conn, actor, "ADMIN_VIEW_REPORT", "BOOKING", bookingId, reason)
            row
        }
        if (report == null) {
            call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Report not found"))
        } else {
            call.respond(report)
        }
    }

    get("/bookings/{id}/pdf") {
        val actor = call.activeUser()
        val bookingId = call.parameters["id"]!!
        val reason = call.request.queryParameters["reason"]?.trim().orEmpty()
        if (reason.isBlank()) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("REASON_REQUIRED", "Audit reason is required to download report PDF."))
            return@get
        }
        val pdfKey = Database.transaction { conn ->
            val key = conn.prepareStatement("SELECT pdf_key FROM lab_reports WHERE booking_id = ?").use { ps ->
                ps.setString(1, bookingId)
                ps.executeQuery().use { rs -> if (rs.next()) rs.getString("pdf_key") else null }
            } ?: return@transaction null
            AuditService.log(conn, actor, "ADMIN_VIEW_PDF", "BOOKING", bookingId, reason)
            key
        }
        val file = AuditService.resolvePrivateFile(pdfKey)
        if (file == null) {
            call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Lab PDF not found"))
        } else {
            call.response.header(HttpHeaders.ContentDisposition, "inline; filename=report-${bookingId.take(8)}.pdf")
            call.respondBytes(file.readBytes(), ContentType.Application.Pdf)
        }
    }

    post("/bookings/{id}/override/reassign") {
        val actor = call.activeUser()
        val bookingId = call.parameters["id"]!!
        val req = call.receive<AdminOverrideReassignRequest>()
        val pickerId = req.pickerId.trim()
        val reason = req.reason.trim()
        if (pickerId.isBlank() || reason.isBlank()) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("VALIDATION_ERROR", "Picker and override reason are required."))
            return@post
        }
        val now = System.currentTimeMillis()
        val outcome = Database.transaction { conn ->
            val booking = conn.prepareStatement("SELECT user_id, status, city FROM bookings WHERE id = ? FOR UPDATE").use { ps ->
                ps.setString(1, bookingId)
                ps.executeQuery().use { rs -> if (!rs.next()) null else Triple(rs.getString(1), rs.getString(2), rs.getString(3)) }
            } ?: return@transaction "NOT_FOUND" to null
            if (booking.second in setOf("CANCELLED", "EXPIRED", "COMPLETED", "PENDING_PAYMENT")) {
                return@transaction "INVALID_STATE" to null
            }
            val picker = conn.prepareStatement("SELECT role, is_active, city FROM users WHERE id = ?").use { ps ->
                ps.setString(1, pickerId)
                ps.executeQuery().use { rs -> if (!rs.next()) null else Triple(rs.getString(1), rs.getBoolean(2), rs.getString(3)) }
            } ?: return@transaction "BAD_PICKER" to null
            if (picker.first != UserRole.PICKER.name || !picker.second) return@transaction "BAD_PICKER" to null
            if (picker.third.isNotBlank() && !picker.third.equals(booking.third, ignoreCase = true)) return@transaction "CITY_MISMATCH" to null

            conn.prepareStatement(
                """
                INSERT INTO pickups (id, booking_id, picker_id, status, arrived_at_ms, sample_barcode, updated_at_ms)
                VALUES (?, ?, ?, 'ASSIGNED', NULL, NULL, ?)
                ON CONFLICT (booking_id) DO UPDATE
                SET picker_id = EXCLUDED.picker_id, status = 'ASSIGNED', arrived_at_ms = NULL, sample_barcode = NULL, updated_at_ms = EXCLUDED.updated_at_ms
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, "pk-${bookingId.take(8)}")
                ps.setString(2, bookingId)
                ps.setString(3, pickerId)
                ps.setLong(4, now)
                ps.executeUpdate()
            }
            conn.prepareStatement("UPDATE bookings SET status = 'PICKER_ASSIGNED', hold_expires_at_ms = NULL, updated_at_ms = ? WHERE id = ?").use { ps ->
                ps.setLong(1, now)
                ps.setString(2, bookingId)
                ps.executeUpdate()
            }
            BookingLifecycleService.recordStatusHistory(conn, bookingId, booking.second, "PICKER_ASSIGNED", actor.id, "Admin override reassign: $reason", now)
            AuditService.log(conn, actor, "ADMIN_OVERRIDE_REASSIGN", "BOOKING", bookingId, reason, now = now)
            "OK" to booking.first
        }
        when (outcome.first) {
            "NOT_FOUND" -> call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Booking not found"))
            "INVALID_STATE" -> call.respond(HttpStatusCode.Conflict, ErrorResponse("INVALID_STATE", "Cannot reassign a finished or unpaid booking."))
            "BAD_PICKER" -> call.respond(HttpStatusCode.BadRequest, ErrorResponse("INVALID_PICKER", "Selected user is not an active picker."))
            "CITY_MISMATCH" -> call.respond(HttpStatusCode.BadRequest, ErrorResponse("CITY_MISMATCH", "Picker serves a different city."))
            else -> {
                notifyStatusTransition(outcome.second!!, bookingId, "PICKER_ASSIGNED")
                notifyUser(pickerId, bookingId, "Pickup assigned by Admin", "A booking was reassigned to your queue.", "PICKUP")
                call.respond(mapOf("updated" to true, "status" to "PICKER_ASSIGNED"))
            }
        }
    }

    post("/bookings/{id}/override/recollection") {
        val actor = call.activeUser()
        val bookingId = call.parameters["id"]!!
        val req = call.receive<AdminOverrideReasonRequest>()
        val reason = req.reason.trim()
        if (reason.isBlank()) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("REASON_REQUIRED", "Override reason is required."))
            return@post
        }
        val now = System.currentTimeMillis()
        val outcome = Database.transaction { conn ->
            val row = conn.prepareStatement("SELECT user_id, status FROM bookings WHERE id = ? FOR UPDATE").use { ps ->
                ps.setString(1, bookingId)
                ps.executeQuery().use { rs -> if (!rs.next()) null else rs.getString(1) to rs.getString(2) }
            } ?: return@transaction "NOT_FOUND" to null
            if (row.second in setOf("CANCELLED", "EXPIRED", "COMPLETED", "PENDING_PAYMENT")) {
                return@transaction "INVALID_STATE" to null
            }
            conn.prepareStatement(
                "UPDATE bookings SET status = 'RECOLLECTION_REQUIRED', recollection_reason = ?, recollection_count = recollection_count + 1, assigned_lab_id = NULL, updated_at_ms = ? WHERE id = ?",
            ).use { ps ->
                ps.setString(1, reason)
                ps.setLong(2, now)
                ps.setString(3, bookingId)
                ps.executeUpdate()
            }
            BookingLifecycleService.recordStatusHistory(conn, bookingId, row.second, "RECOLLECTION_REQUIRED", actor.id, "Admin override recollection: $reason", now)
            AuditService.log(conn, actor, "ADMIN_OVERRIDE_RECOLLECTION", "BOOKING", bookingId, reason, now = now)
            "OK" to row.first
        }
        when (outcome.first) {
            "NOT_FOUND" -> call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Booking not found"))
            "INVALID_STATE" -> call.respond(HttpStatusCode.Conflict, ErrorResponse("INVALID_STATE", "Cannot force recollection from this state."))
            else -> {
                notifyStatusTransition(outcome.second!!, bookingId, "RECOLLECTION_REQUIRED", reason = reason)
                call.respond(mapOf("updated" to true, "status" to "RECOLLECTION_REQUIRED"))
            }
        }
    }

    post("/bookings/{id}/override/refund") {
        val actor = call.activeUser()
        val bookingId = call.parameters["id"]!!
        val req = call.receive<AdminOverrideReasonRequest>()
        val reason = req.reason.trim()
        if (reason.isBlank()) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("REASON_REQUIRED", "Refund override reason is required."))
            return@post
        }
        val now = System.currentTimeMillis()
        val outcome = Database.transaction { conn ->
            val row = conn.prepareStatement("SELECT user_id, status, slot_id FROM bookings WHERE id = ? FOR UPDATE").use { ps ->
                ps.setString(1, bookingId)
                ps.executeQuery().use { rs -> if (!rs.next()) null else Triple(rs.getString(1), rs.getString(2), rs.getString(3)) }
            } ?: return@transaction "NOT_FOUND" to null
            if (row.second != "CANCELLED" && row.second != "EXPIRED") {
                conn.prepareStatement("UPDATE slots SET booked_count = GREATEST(booked_count - 1, 0) WHERE id = ?").use { ps ->
                    ps.setString(1, row.third)
                    ps.executeUpdate()
                }
            }
            conn.prepareStatement("UPDATE bookings SET status = 'CANCELLED', hold_expires_at_ms = NULL, updated_at_ms = ? WHERE id = ?").use { ps ->
                ps.setLong(1, now)
                ps.setString(2, bookingId)
                ps.executeUpdate()
            }
            conn.prepareStatement(
                "UPDATE payments SET status = 'REFUND_REQUESTED', refund_reason = ?, refunded_at_ms = ? WHERE booking_id = ? AND status = 'COMPLETED'",
            ).use { ps ->
                ps.setString(1, reason)
                ps.setLong(2, now)
                ps.setString(3, bookingId)
                ps.executeUpdate()
            }
            BookingLifecycleService.recordStatusHistory(conn, bookingId, row.second, "CANCELLED", actor.id, "Admin override cancel & refund: $reason", now)
            AuditService.log(conn, actor, "ADMIN_OVERRIDE_REFUND", "BOOKING", bookingId, reason, now = now)
            "OK" to row.first
        }
        if (outcome.first == "NOT_FOUND") {
            call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Booking not found"))
        } else {
            notifyStatusTransition(outcome.second!!, bookingId, "CANCELLED", reason = "Booking cancelled and refund initiated: $reason")
            call.respond(mapOf("updated" to true, "status" to "CANCELLED"))
        }
    }

    get("/refunds") {
        val items = Database.useConnection { conn ->
            conn.prepareStatement(
                """
                SELECT py.id AS payment_id, py.booking_id, u.full_name AS patient_name, u.phone AS patient_phone,
                       p.name AS package_name, py.amount_paisa, py.provider, py.pidx,
                       py.status AS payment_status, b.status AS booking_status,
                       py.refund_reason, py.refunded_at_ms, py.created_at_ms
                FROM payments py
                JOIN bookings b ON b.id = py.booking_id
                JOIN users u ON u.id = b.user_id
                JOIN packages p ON p.id = b.package_id
                WHERE py.status IN ('REFUND_REQUESTED', 'REFUNDED')
                ORDER BY CASE py.status WHEN 'REFUND_REQUESTED' THEN 0 ELSE 1 END,
                         COALESCE(py.refunded_at_ms, py.created_at_ms) DESC
                """.trimIndent(),
            ).use { ps ->
                ps.executeQuery().use { rs ->
                    buildList {
                        while (rs.next()) {
                            add(
                                AdminRefundItemDto(
                                    paymentId = rs.getString("payment_id"),
                                    bookingId = rs.getString("booking_id"),
                                    patientName = rs.getString("patient_name").ifBlank { rs.getString("patient_phone") },
                                    patientPhone = rs.getString("patient_phone"),
                                    packageName = rs.getString("package_name"),
                                    amountPaisa = rs.getInt("amount_paisa"),
                                    provider = rs.getString("provider"),
                                    pidx = rs.getString("pidx"),
                                    paymentStatus = rs.getString("payment_status"),
                                    bookingStatus = rs.getString("booking_status"),
                                    refundReason = rs.getString("refund_reason"),
                                    refundedAtMs = rs.getObject("refunded_at_ms")?.let { (it as Number).toLong() },
                                    createdAtMs = rs.getLong("created_at_ms"),
                                ),
                            )
                        }
                    }
                }
            }
        }
        call.respond(items)
    }

    post("/payments/{id}/refund") {
        val actor = call.activeUser()
        val paymentId = call.parameters["id"]!!
        val rawBody = runCatching { call.receiveText() }.getOrDefault("")
        val reason = runCatching {
            if (rawBody.isBlank()) "" else adminJson.decodeFromString<AdminOverrideReasonRequest>(rawBody).reason.trim()
        }.getOrDefault("")
        val now = System.currentTimeMillis()
        val outcome = Database.transaction { conn ->
            val row = conn.prepareStatement(
                """
                SELECT py.booking_id, py.status, b.user_id
                FROM payments py
                JOIN bookings b ON b.id = py.booking_id
                WHERE py.id = ?
                FOR UPDATE
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, paymentId)
                ps.executeQuery().use { rs -> if (!rs.next()) null else Triple(rs.getString(1), rs.getString(2), rs.getString(3)) }
            } ?: return@transaction "NOT_FOUND" to null
            if (row.second == "REFUNDED") return@transaction "ALREADY" to null
            conn.prepareStatement(
                "UPDATE payments SET status = 'REFUNDED', refund_reason = COALESCE(NULLIF(?, ''), refund_reason), refunded_at_ms = ? WHERE id = ?",
            ).use { ps ->
                ps.setString(1, reason)
                ps.setLong(2, now)
                ps.setString(3, paymentId)
                ps.executeUpdate()
            }
            AuditService.log(conn, actor, "ADMIN_SETTLE_REFUND", "PAYMENT", paymentId, reason.ifBlank { "Refund settled" }, now = now)
            "OK" to (row.first to row.third)
        }
        when (outcome.first) {
            "NOT_FOUND" -> call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Payment not found"))
            "ALREADY" -> call.respond(mapOf("refunded" to true))
            else -> {
                val info = outcome.second!!
                notifyUser(info.second, info.first, "Refund completed", "Your booking refund has been settled.", "PAYMENT")
                call.respond(mapOf("refunded" to true))
            }
        }
    }

    get("/packages") {
        val list = Database.useConnection { conn ->
            conn.prepareStatement("SELECT * FROM packages ORDER BY price_npr ASC").use { ps ->
                ps.executeQuery().use { rs ->
                    buildList {
                        while (rs.next()) {
                            val priceNpr = rs.getInt("price_npr")
                            add(
                                PackageDto(
                                    id = rs.getString("id"),
                                    name = rs.getString("name"),
                                    priceNpr = priceNpr,
                                    pricePaisa = priceNpr * 100,
                                    fastingHours = rs.getInt("fasting_hours"),
                                    description = rs.getString("description"),
                                    includedTests = rs.getString("included_tests").split("|").filter { it.isNotBlank() },
                                    isActive = rs.getBoolean("is_active"),
                                ),
                            )
                        }
                    }
                }
            }
        }
        call.respond(list)
    }

    post("/packages") {
        val actor = call.activeUser()
        val req = call.receive<AdminCreatePackageRequest>()
        val id = req.id.trim().lowercase().replace(Regex("[^a-z0-9-]"), "")
        if (id.isBlank() || req.name.isBlank() || req.priceNpr <= 0 || req.includedTests.isEmpty()) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("VALIDATION_ERROR", "Valid id, name, positive price, and included tests are required."))
            return@post
        }
        val testsJoined = req.includedTests.map { it.trim() }.filter { it.isNotBlank() }.joinToString("|")
        val ok = Database.transaction { conn ->
            val exists = conn.prepareStatement("SELECT 1 FROM packages WHERE id = ?").use { ps ->
                ps.setString(1, id)
                ps.executeQuery().use { it.next() }
            }
            if (exists) return@transaction false
            conn.prepareStatement(
                "INSERT INTO packages (id, name, price_npr, fasting_hours, description, included_tests, is_active) VALUES (?, ?, ?, ?, ?, ?, ?)",
            ).use { ps ->
                ps.setString(1, id)
                ps.setString(2, req.name.trim())
                ps.setInt(3, req.priceNpr)
                ps.setInt(4, req.fastingHours.coerceAtLeast(0))
                ps.setString(5, req.description.trim())
                ps.setString(6, testsJoined)
                ps.setBoolean(7, req.isActive)
                ps.executeUpdate()
            }
            AuditService.log(conn, actor, "ADMIN_CREATE_PACKAGE", "PACKAGE", id, req.name.trim())
            true
        }
        if (!ok) {
            call.respond(HttpStatusCode.Conflict, ErrorResponse("PACKAGE_EXISTS", "Package ID already exists."))
        } else {
            call.respond(
                HttpStatusCode.Created,
                PackageDto(id, req.name.trim(), req.priceNpr, req.priceNpr * 100, req.fastingHours.coerceAtLeast(0), req.description.trim(), testsJoined.split("|"), req.isActive),
            )
        }
    }

    put("/packages/{id}") {
        val actor = call.activeUser()
        val id = call.parameters["id"]!!
        val req = call.receive<AdminPackageUpdateRequest>()
        if (req.name.isBlank() || req.priceNpr <= 0 || req.includedTests.isEmpty()) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("VALIDATION_ERROR", "Name, positive price, and included tests are required."))
            return@put
        }
        val testsJoined = req.includedTests.map { it.trim() }.filter { it.isNotBlank() }.joinToString("|")
        val updated = Database.transaction { conn ->
            val count = conn.prepareStatement(
                "UPDATE packages SET name = ?, price_npr = ?, fasting_hours = ?, description = ?, included_tests = ?, is_active = ? WHERE id = ?",
            ).use { ps ->
                ps.setString(1, req.name.trim())
                ps.setInt(2, req.priceNpr)
                ps.setInt(3, req.fastingHours.coerceAtLeast(0))
                ps.setString(4, req.description.trim())
                ps.setString(5, testsJoined)
                ps.setBoolean(6, req.isActive)
                ps.setString(7, id)
                ps.executeUpdate()
            }
            if (count > 0) AuditService.log(conn, actor, "ADMIN_UPDATE_PACKAGE", "PACKAGE", id, "Price=${req.priceNpr}, Active=${req.isActive}")
            count > 0
        }
        if (!updated) {
            call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Package not found"))
        } else {
            call.respond(PackageDto(id, req.name.trim(), req.priceNpr, req.priceNpr * 100, req.fastingHours.coerceAtLeast(0), req.description.trim(), testsJoined.split("|"), req.isActive))
        }
    }

    post("/packages/{id}/status") {
        val actor = call.activeUser()
        val id = call.parameters["id"]!!
        val req = call.receive<TogglePackageStatusRequest>()
        val updated = Database.transaction { conn ->
            val count = conn.prepareStatement("UPDATE packages SET is_active = ? WHERE id = ?").use { ps ->
                ps.setBoolean(1, req.active)
                ps.setString(2, id)
                ps.executeUpdate()
            }
            if (count == 0) return@transaction null
            AuditService.log(
                conn = conn,
                actor = actor,
                action = if (req.active) "ADMIN_ACTIVATE_PACKAGE" else "ADMIN_DEACTIVATE_PACKAGE",
                targetType = "PACKAGE",
                targetId = id,
                reason = if (req.active) "Enabled for patients" else "Hidden from patients",
            )
            conn.prepareStatement("SELECT * FROM packages WHERE id = ?").use { ps ->
                ps.setString(1, id)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) null else {
                        val priceNpr = rs.getInt("price_npr")
                        PackageDto(
                            id = rs.getString("id"),
                            name = rs.getString("name"),
                            priceNpr = priceNpr,
                            pricePaisa = priceNpr * 100,
                            fastingHours = rs.getInt("fasting_hours"),
                            description = rs.getString("description"),
                            includedTests = rs.getString("included_tests").split("|").filter { it.isNotBlank() },
                            isActive = rs.getBoolean("is_active"),
                        )
                    }
                }
            }
        }
        if (updated == null) call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Package not found")) else call.respond(updated)
    }

    get("/slots") {
        val cityFilter = call.request.queryParameters["city"]?.trim()?.uppercase().orEmpty()
        val todayIso = LocalDate.now(ZoneId.of("Asia/Kathmandu")).toString()
        val list = Database.useConnection { conn ->
            conn.prepareStatement(
                """
                SELECT id, city, date_iso, label, capacity, booked_count, GREATEST(capacity - booked_count, 0) AS remaining
                FROM slots
                WHERE date_iso >= ? AND (? = '' OR city = ?)
                ORDER BY date_iso ASC, city ASC, label ASC
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, todayIso)
                ps.setString(2, cityFilter)
                ps.setString(3, cityFilter)
                ps.executeQuery().use { rs ->
                    buildList {
                        while (rs.next()) {
                            add(
                                AdminSlotDto(
                                    id = rs.getString("id"),
                                    city = rs.getString("city"),
                                    dateIso = rs.getString("date_iso"),
                                    label = rs.getString("label"),
                                    capacity = rs.getInt("capacity"),
                                    bookedCount = rs.getInt("booked_count"),
                                    remaining = rs.getInt("remaining"),
                                ),
                            )
                        }
                    }
                }
            }
        }
        call.respond(list)
    }

    put("/slots/{id}") {
        val actor = call.activeUser()
        val slotId = call.parameters["id"]!!
        val req = call.receive<AdminUpdateSlotRequest>()
        if (req.capacity < 0) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("VALIDATION_ERROR", "Capacity cannot be negative."))
            return@put
        }
        val outcome = Database.transaction { conn ->
            val row = conn.prepareStatement("SELECT city, date_iso, label, booked_count FROM slots WHERE id = ? FOR UPDATE").use { ps ->
                ps.setString(1, slotId)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) null else AdminSlotDto(slotId, rs.getString(1), rs.getString(2), rs.getString(3), req.capacity, rs.getInt(4), (req.capacity - rs.getInt(4)).coerceAtLeast(0))
                }
            } ?: return@transaction "NOT_FOUND" to null
            if (req.capacity < row.bookedCount) {
                return@transaction "CAPACITY_TOO_LOW" to row
            }
            conn.prepareStatement("UPDATE slots SET capacity = ? WHERE id = ?").use { ps ->
                ps.setInt(1, req.capacity)
                ps.setString(2, slotId)
                ps.executeUpdate()
            }
            AuditService.log(conn, actor, "ADMIN_UPDATE_SLOT_CAPACITY", "SLOT", slotId, "Capacity=${req.capacity}")
            "OK" to row
        }
        when (outcome.first) {
            "NOT_FOUND" -> call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Slot not found"))
            "CAPACITY_TOO_LOW" -> call.respond(HttpStatusCode.BadRequest, ErrorResponse("CAPACITY_TOO_LOW", "Capacity cannot be lower than already booked (${outcome.second!!.bookedCount})."))
            else -> call.respond(outcome.second!!)
        }
    }

    post("/slots/close-day") {
        val actor = call.activeUser()
        val req = call.receive<AdminCloseDayRequest>()
        val date = runCatching { LocalDate.parse(req.dateIso.trim()) }.getOrNull()
        if (date == null) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("VALIDATION_ERROR", "Enter a valid date (YYYY-MM-DD)."))
            return@post
        }
        val dateIso = date.toString()
        val cityNorm = req.city.trim().uppercase()
        val cities = when (cityNorm) {
            "KTM" -> listOf("KTM")
            "PKR" -> listOf("PKR")
            else -> listOf("KTM", "PKR")
        }
        val labels = listOf("07:00-09:00", "09:00-11:00", "11:00-13:00")
        val reason = req.reason.trim().ifBlank { "Holiday / day closed" }
        val updatedCount = Database.transaction { conn ->
            var count = 0
            for (city in cities) {
                for (label in labels) {
                    val slotId = "${city}_${dateIso}_${label}"
                    conn.prepareStatement(
                        "INSERT INTO slots (id, city, date_iso, label, capacity, booked_count) VALUES (?, ?, ?, ?, 0, 0) ON CONFLICT (city, date_iso, label) DO NOTHING",
                    ).use { ps ->
                        ps.setString(1, slotId)
                        ps.setString(2, city)
                        ps.setString(3, dateIso)
                        ps.setString(4, label)
                        ps.executeUpdate()
                    }
                    conn.prepareStatement(
                        "UPDATE slots SET capacity = booked_count WHERE city = ? AND date_iso = ? AND label = ?",
                    ).use { ps ->
                        ps.setString(1, city)
                        ps.setString(2, dateIso)
                        ps.setString(3, label)
                        count += ps.executeUpdate()
                    }
                }
            }
            AuditService.log(conn, actor, "ADMIN_CLOSE_DAY", "SLOT", "${dateIso}_${cityNorm.ifBlank { "ALL" }}", reason)
            count
        }
        call.respond(AdminCloseDayResponse(updated = updatedCount, dateIso = dateIso))
    }

    post("/slots/generate") {
        val actor = call.activeUser()
        val req = call.receive<AdminGenerateSlotsRequest>()
        val startDate = if (req.startDateIso.isBlank()) {
            LocalDate.now(ZoneId.of("Asia/Kathmandu")).plusDays(1)
        } else {
            runCatching { LocalDate.parse(req.startDateIso.trim()) }.getOrNull()
        }
        if (startDate == null) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("VALIDATION_ERROR", "Enter a valid start date (YYYY-MM-DD)."))
            return@post
        }
        if (req.days !in 1..30) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("VALIDATION_ERROR", "Days must be between 1 and 30."))
            return@post
        }
        if (req.capacity !in 1..50) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("VALIDATION_ERROR", "Capacity must be between 1 and 50."))
            return@post
        }
        val cityNorm = req.city.trim().uppercase()
        val cities = when (cityNorm) {
            "KTM" -> listOf("KTM")
            "PKR" -> listOf("PKR")
            else -> listOf("KTM", "PKR")
        }
        val labels = listOf("07:00-09:00", "09:00-11:00", "11:00-13:00")
        val createdCount = Database.transaction { conn ->
            var created = 0
            conn.prepareStatement(
                "INSERT INTO slots (id, city, date_iso, label, capacity, booked_count) VALUES (?, ?, ?, ?, ?, 0) ON CONFLICT (city, date_iso, label) DO NOTHING",
            ).use { ps ->
                for (day in 0 until req.days) {
                    val dateIso = startDate.plusDays(day.toLong()).toString()
                    for (city in cities) {
                        for (label in labels) {
                            ps.setString(1, "${city}_${dateIso}_${label}")
                            ps.setString(2, city)
                            ps.setString(3, dateIso)
                            ps.setString(4, label)
                            ps.setInt(5, req.capacity)
                            created += ps.executeUpdate()
                        }
                    }
                }
            }
            AuditService.log(conn, actor, "ADMIN_GENERATE_SLOTS", "SLOT", "${startDate}_${req.days}d", "City=${cityNorm.ifBlank { "ALL" }}, Cap=${req.capacity}")
            created
        }
        call.respond(AdminGenerateSlotsResponse(created = createdCount, startDateIso = startDate.toString(), days = req.days))
    }

    get("/audit-logs") {
        val actionFilter = call.request.queryParameters["action"]?.trim()?.uppercase().orEmpty()
        val items = Database.useConnection { conn ->
            conn.prepareStatement(
                """
                SELECT al.id, al.actor_user_id, u.full_name AS actor_name, al.actor_role, al.action,
                       al.target_type, al.target_id, al.reason, al.created_at_ms
                FROM audit_logs al
                LEFT JOIN users u ON u.id = al.actor_user_id
                WHERE (? = '' OR al.action = ?)
                ORDER BY al.created_at_ms DESC
                LIMIT 100
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, actionFilter)
                ps.setString(2, actionFilter)
                ps.executeQuery().use { rs ->
                    buildList {
                        while (rs.next()) {
                            add(
                                AuditLogDto(
                                    id = rs.getString("id"),
                                    actorUserId = rs.getString("actor_user_id"),
                                    actorName = rs.getString("actor_name"),
                                    actorRole = rs.getString("actor_role"),
                                    action = rs.getString("action"),
                                    targetType = rs.getString("target_type"),
                                    targetId = rs.getString("target_id"),
                                    reason = rs.getString("reason"),
                                    createdAtMs = rs.getLong("created_at_ms"),
                                ),
                            )
                        }
                    }
                }
            }
        }
        call.respond(items)
    }
}

private fun normalizeStaffPhone(raw: String): String? {
    val digits = raw.trim().replace(" ", "").replace("-", "")
    val normalized = when {
        digits.startsWith("+") -> digits
        digits.startsWith("977") && digits.length >= 12 -> "+$digits"
        digits.startsWith("9") && digits.length == 10 -> "+977$digits"
        else -> return null
    }
    return if (Regex("""^\+[0-9]{10,15}$""").matches(normalized)) normalized else null
}

private fun mapAdminUser(rs: ResultSet): AdminUserDto {
    return AdminUserDto(
        id = rs.getString("id"),
        phone = rs.getString("phone"),
        fullName = rs.getString("full_name"),
        role = rs.getString("role"),
        city = rs.getString("city"),
        nmcNumber = rs.getString("nmc_number"),
        isActive = rs.getBoolean("is_active"),
        isOwner = rs.getBoolean("is_owner"),
        createdAtMs = rs.getLong("created_at_ms"),
    )
}

private fun loadAdminUser(userId: String): AdminUserDto? {
    return Database.useConnection { conn ->
        conn.prepareStatement(
            "SELECT id, phone, full_name, role, city, nmc_number, is_active, is_owner, created_at_ms FROM users WHERE id = ?",
        ).use { ps ->
            ps.setString(1, userId)
            ps.executeQuery().use { rs -> if (rs.next()) mapAdminUser(rs) else null }
        }
    }
}
