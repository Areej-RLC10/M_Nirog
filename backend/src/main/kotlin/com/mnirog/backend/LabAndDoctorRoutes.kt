package com.mnirog.backend

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.sql.ResultSet
import java.util.Base64

private val labJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

fun Route.registerLabRoutes() {
    get("/queue") {
        val actor = call.activeUser()
        val items = Database.useConnection { conn ->
            val cityFilter = if (actor.role == UserRole.ADMIN) "" else actor.city
            conn.prepareStatement(
                """
                SELECT b.id AS booking_id, b.package_id, p.name AS package_name, p.included_tests,
                       u.full_name AS patient_name, u.phone AS patient_phone,
                       b.city, s.date_iso, s.label AS slot_label, b.status,
                       pk.sample_barcode, b.assigned_lab_id, b.recollection_count,
                       lr.summary_json, lr.flagged_reason, lr.pdf_key, COALESCE(lr.is_urgent, FALSE) AS is_urgent
                FROM bookings b
                JOIN users u ON u.id = b.user_id
                JOIN packages p ON p.id = b.package_id
                JOIN slots s ON s.id = b.slot_id
                LEFT JOIN pickups pk ON pk.booking_id = b.id
                LEFT JOIN lab_reports lr ON lr.booking_id = b.id
                WHERE b.status IN ('SAMPLE_COLLECTED', 'AT_LAB', 'TESTING', 'CORRECTION_REQUIRED')
                  AND (? = '' OR b.city = ?)
                  AND (? = TRUE OR b.assigned_lab_id IS NULL OR b.assigned_lab_id = ?)
                ORDER BY CASE b.status
                    WHEN 'CORRECTION_REQUIRED' THEN 0
                    WHEN 'SAMPLE_COLLECTED' THEN 1
                    WHEN 'AT_LAB' THEN 2
                    WHEN 'TESTING' THEN 3
                    ELSE 4
                END, b.updated_at_ms ASC
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, cityFilter)
                ps.setString(2, cityFilter)
                ps.setBoolean(3, actor.role == UserRole.ADMIN)
                ps.setString(4, actor.id)
                ps.executeQuery().use { rs ->
                    buildList { while (rs.next()) add(mapLabQueueItem(rs)) }
                }
            }
        }
        call.respond(items)
    }

    post("/bookings/{id}/receive") {
        val actor = call.activeUser()
        val bookingId = call.parameters["id"]!!
        val req = call.receive<LabReceiveRequest>()
        val barcode = req.barcode.trim()
        if (barcode.length < 4) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("INVALID_BARCODE", "Enter the sample tube barcode."))
            return@post
        }

        val now = System.currentTimeMillis()
        val outcome = Database.transaction { conn ->
            val row = conn.prepareStatement(
                """
                SELECT b.user_id, b.status, b.city, b.assigned_lab_id, pk.sample_barcode
                FROM bookings b
                LEFT JOIN pickups pk ON pk.booking_id = b.id
                WHERE b.id = ?
                FOR UPDATE OF b
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, bookingId)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) null else listOf(
                        rs.getString("user_id"),
                        rs.getString("status"),
                        rs.getString("city"),
                        rs.getString("assigned_lab_id"),
                        rs.getString("sample_barcode"),
                    )
                }
            } ?: return@transaction "NOT_FOUND" to null

            val ownerLabId = row[3]
            if (actor.role != UserRole.ADMIN && ownerLabId != null && ownerLabId != actor.id) {
                return@transaction "NOT_FOUND" to null
            }
            if (!RbacPolicy.canAccessCity(actor, row[2]!!)) {
                return@transaction "CITY_FORBIDDEN" to null
            }
            val expectedBarcode = row[4]?.trim().orEmpty()
            if (expectedBarcode.isNotBlank() && !expectedBarcode.equals(barcode, ignoreCase = true)) {
                return@transaction "BARCODE_MISMATCH" to expectedBarcode
            }
            val currentStatus = row[1]!!
            if (!BookingLifecycleService.canTransition(currentStatus, "AT_LAB", actor.role)) {
                return@transaction "INVALID_STATE" to null
            }

            conn.prepareStatement(
                """
                UPDATE bookings
                SET status = 'AT_LAB',
                    assigned_lab_id = COALESCE(assigned_lab_id, ?),
                    updated_at_ms = ?
                WHERE id = ?
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, actor.id)
                ps.setLong(2, now)
                ps.setString(3, bookingId)
                ps.executeUpdate()
            }
            BookingLifecycleService.recordStatusHistory(
                conn = conn,
                bookingId = bookingId,
                fromStatus = currentStatus,
                toStatus = "AT_LAB",
                actorUserId = actor.id,
                note = "Sample received at lab (barcode $barcode)",
                now = now,
            )
            AuditService.log(
                conn = conn,
                actor = actor,
                action = "LAB_RECEIVE",
                targetType = "BOOKING",
                targetId = bookingId,
                reason = "Barcode verified: $barcode",
                now = now,
            )
            "OK" to row[0]!!
        }

        when (outcome.first) {
            "NOT_FOUND" -> call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Booking not found"))
            "CITY_FORBIDDEN" -> call.respond(HttpStatusCode.Forbidden, ErrorResponse("FORBIDDEN", "Booking belongs to another city"))
            "BARCODE_MISMATCH" -> call.respond(HttpStatusCode.BadRequest, ErrorResponse("BARCODE_MISMATCH", "Barcode does not match collected tube."))
            "INVALID_STATE" -> call.respond(HttpStatusCode.Conflict, ErrorResponse("INVALID_STATE", "Sample cannot be received in its current state."))
            else -> {
                notifyStatusTransition(outcome.second!!, bookingId, "AT_LAB")
                call.respond(loadLabQueueItem(bookingId)!!)
            }
        }
    }

    post("/bookings/{id}/start-testing") {
        val actor = call.activeUser()
        val bookingId = call.parameters["id"]!!
        val now = System.currentTimeMillis()
        val outcome = Database.transaction { conn ->
            val row = conn.prepareStatement(
                "SELECT user_id, status, city, assigned_lab_id FROM bookings WHERE id = ? FOR UPDATE",
            ).use { ps ->
                ps.setString(1, bookingId)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) null else listOf(
                        rs.getString("user_id"),
                        rs.getString("status"),
                        rs.getString("city"),
                        rs.getString("assigned_lab_id"),
                    )
                }
            } ?: return@transaction "NOT_FOUND" to null

            val ownerLabId = row[3]
            if (actor.role != UserRole.ADMIN && ownerLabId != null && ownerLabId != actor.id) {
                return@transaction "NOT_FOUND" to null
            }
            if (!RbacPolicy.canAccessCity(actor, row[2]!!)) {
                return@transaction "CITY_FORBIDDEN" to null
            }
            val currentStatus = row[1]!!
            if (!BookingLifecycleService.canTransition(currentStatus, "TESTING", actor.role)) {
                return@transaction "INVALID_STATE" to null
            }

            conn.prepareStatement(
                """
                UPDATE bookings
                SET status = 'TESTING',
                    assigned_lab_id = COALESCE(assigned_lab_id, ?),
                    updated_at_ms = ?
                WHERE id = ?
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, actor.id)
                ps.setLong(2, now)
                ps.setString(3, bookingId)
                ps.executeUpdate()
            }
            BookingLifecycleService.recordStatusHistory(
                conn = conn,
                bookingId = bookingId,
                fromStatus = currentStatus,
                toStatus = "TESTING",
                actorUserId = actor.id,
                note = "Lab started sample analysis",
                now = now,
            )
            AuditService.log(
                conn = conn,
                actor = actor,
                action = "LAB_START_TESTING",
                targetType = "BOOKING",
                targetId = bookingId,
                now = now,
            )
            "OK" to row[0]!!
        }

        when (outcome.first) {
            "NOT_FOUND" -> call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Booking not found"))
            "CITY_FORBIDDEN" -> call.respond(HttpStatusCode.Forbidden, ErrorResponse("FORBIDDEN", "Booking belongs to another city"))
            "INVALID_STATE" -> call.respond(HttpStatusCode.Conflict, ErrorResponse("INVALID_STATE", "Cannot start testing from current booking state."))
            else -> {
                notifyStatusTransition(outcome.second!!, bookingId, "TESTING")
                call.respond(loadLabQueueItem(bookingId)!!)
            }
        }
    }

    post("/bookings/{id}/report") {
        val actor = call.activeUser()
        val bookingId = call.parameters["id"]!!
        val req = call.receive<UploadLabReportRequest>()
        if (req.values.isEmpty() || req.values.any { it.name.isBlank() || it.value.isBlank() }) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("VALIDATION_ERROR", "Provide at least one biomarker with a name and measured value."))
            return@post
        }

        val pdfBytes = if (req.pdfBase64.isNotBlank()) {
            val decoded = runCatching { Base64.getDecoder().decode(req.pdfBase64.trim()) }.getOrNull()
            if (decoded == null || decoded.isEmpty() || decoded.size > 10 * 1024 * 1024) {
                call.respond(HttpStatusCode.BadRequest, ErrorResponse("INVALID_PDF", "PDF report must be valid base64 under 10 MB."))
                return@post
            }
            decoded
        } else null

        val computedValues = req.values.mapIndexed { idx, input ->
            val flag = BookingLifecycleService.computeLabFlag(
                value = input.value,
                lowRaw = input.referenceLow,
                highRaw = input.referenceHigh,
                explicitFlag = input.flag,
            )
            LabValueDto(
                id = input.id.trim().ifBlank { "v-${idx + 1}" },
                name = input.name.trim(),
                value = input.value.trim(),
                unit = input.unit.trim(),
                referenceLow = input.referenceLow.trim(),
                referenceHigh = input.referenceHigh.trim(),
                flag = flag,
                flaggedByPatient = false,
                patientNote = null,
            )
        }
        val isUrgent = req.urgent || computedValues.any { it.flag == "CRITICAL" }
        val summaryJson = labJson.encodeToString(computedValues)
        val now = System.currentTimeMillis()
        val deadlineMs = now + 72L * 3_600_000L

        val outcome = Database.transaction { conn ->
            val row = conn.prepareStatement(
                "SELECT user_id, status, city, assigned_lab_id FROM bookings WHERE id = ? FOR UPDATE",
            ).use { ps ->
                ps.setString(1, bookingId)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) null else listOf(
                        rs.getString("user_id"),
                        rs.getString("status"),
                        rs.getString("city"),
                        rs.getString("assigned_lab_id"),
                    )
                }
            } ?: return@transaction "NOT_FOUND" to null

            val ownerLabId = row[3]
            if (actor.role != UserRole.ADMIN && ownerLabId != null && ownerLabId != actor.id) {
                return@transaction "NOT_FOUND" to null
            }
            if (!RbacPolicy.canAccessCity(actor, row[2]!!)) {
                return@transaction "CITY_FORBIDDEN" to null
            }
            val currentStatus = row[1]!!
            if (!BookingLifecycleService.canTransition(currentStatus, "AWAITING_VERIFICATION", actor.role)) {
                return@transaction "INVALID_STATE" to null
            }

            val pdfKey = if (pdfBytes != null) {
                val safeId = bookingId.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val dir = File("uploads/reports").apply { mkdirs() }
                val target = File(dir, "$safeId.pdf")
                target.writeBytes(pdfBytes)
                target.path
            } else ""

            conn.prepareStatement(
                """
                INSERT INTO lab_reports (id, booking_id, pdf_key, summary_json, is_urgent, flagged_reason, flagged_at_ms, updated_at_ms)
                VALUES (?, ?, NULLIF(?, ''), ?, ?, NULL, NULL, ?)
                ON CONFLICT (booking_id) DO UPDATE
                SET pdf_key = COALESCE(NULLIF(EXCLUDED.pdf_key, ''), lab_reports.pdf_key),
                    summary_json = EXCLUDED.summary_json,
                    is_urgent = EXCLUDED.is_urgent,
                    flagged_reason = NULL,
                    flagged_at_ms = NULL,
                    updated_at_ms = EXCLUDED.updated_at_ms
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, "lr-${bookingId.take(8)}")
                ps.setString(2, bookingId)
                ps.setString(3, pdfKey)
                ps.setString(4, summaryJson)
                ps.setBoolean(5, isUrgent)
                ps.setLong(6, now)
                ps.executeUpdate()
            }

            conn.prepareStatement(
                """
                UPDATE bookings
                SET status = 'AWAITING_VERIFICATION',
                    verification_deadline_ms = ?,
                    assigned_lab_id = COALESCE(assigned_lab_id, ?),
                    updated_at_ms = ?
                WHERE id = ?
                """.trimIndent(),
            ).use { ps ->
                ps.setLong(1, deadlineMs)
                ps.setString(2, actor.id)
                ps.setLong(3, now)
                ps.setString(4, bookingId)
                ps.executeUpdate()
            }
            BookingLifecycleService.recordStatusHistory(
                conn = conn,
                bookingId = bookingId,
                fromStatus = currentStatus,
                toStatus = "AWAITING_VERIFICATION",
                actorUserId = actor.id,
                note = "Lab uploaded draft values (${computedValues.size} items, urgent=$isUrgent)",
                now = now,
            )
            AuditService.log(
                conn = conn,
                actor = actor,
                action = "LAB_UPLOAD_REPORT",
                targetType = "BOOKING",
                targetId = bookingId,
                reason = if (isUrgent) "Critical/urgent report uploaded" else "Draft report uploaded",
                now = now,
            )
            "OK" to row[0]!!
        }

        when (outcome.first) {
            "NOT_FOUND" -> call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Booking not found"))
            "CITY_FORBIDDEN" -> call.respond(HttpStatusCode.Forbidden, ErrorResponse("FORBIDDEN", "Booking belongs to another city"))
            "INVALID_STATE" -> call.respond(HttpStatusCode.Conflict, ErrorResponse("INVALID_STATE", "Start testing before uploading report values."))
            else -> {
                notifyStatusTransition(outcome.second!!, bookingId, "AWAITING_VERIFICATION", urgent = isUrgent)
                call.respond(loadLabQueueItem(bookingId)!!)
            }
        }
    }

    post("/bookings/{id}/reject-sample") {
        val actor = call.activeUser()
        val bookingId = call.parameters["id"]!!
        val req = call.receive<RejectSampleRequest>()
        val reason = req.reason.trim()
        if (reason.isBlank()) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("REASON_REQUIRED", "Enter a sample rejection reason."))
            return@post
        }

        val now = System.currentTimeMillis()
        val outcome = Database.transaction { conn ->
            val row = conn.prepareStatement(
                "SELECT user_id, status, city, assigned_lab_id, slot_id, recollection_count FROM bookings WHERE id = ? FOR UPDATE",
            ).use { ps ->
                ps.setString(1, bookingId)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) null else listOf(
                        rs.getString("user_id"),
                        rs.getString("status"),
                        rs.getString("city"),
                        rs.getString("assigned_lab_id"),
                        rs.getString("slot_id"),
                        rs.getInt("recollection_count"),
                    )
                }
            } ?: return@transaction "NOT_FOUND" to null

            val ownerLabId = row[3] as String?
            if (actor.role != UserRole.ADMIN && ownerLabId != null && ownerLabId != actor.id) {
                return@transaction "NOT_FOUND" to null
            }
            if (!RbacPolicy.canAccessCity(actor, row[2] as String)) {
                return@transaction "CITY_FORBIDDEN" to null
            }

            val currentStatus = row[1] as String
            val nextCount = (row[5] as Int) + 1
            val targetStatus = if (nextCount >= 2) "CANCELLED" else "RECOLLECTION_REQUIRED"
            if (!BookingLifecycleService.canTransition(currentStatus, targetStatus, actor.role)) {
                return@transaction "INVALID_STATE" to null
            }

            conn.prepareStatement(
                """
                UPDATE bookings
                SET status = ?,
                    recollection_reason = ?,
                    recollection_count = ?,
                    assigned_lab_id = NULL,
                    updated_at_ms = ?
                WHERE id = ?
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, targetStatus)
                ps.setString(2, reason)
                ps.setInt(3, nextCount)
                ps.setLong(4, now)
                ps.setString(5, bookingId)
                ps.executeUpdate()
            }

            if (targetStatus == "CANCELLED") {
                conn.prepareStatement("UPDATE slots SET booked_count = GREATEST(booked_count - 1, 0) WHERE id = ?").use { ps ->
                    ps.setString(1, row[4] as String)
                    ps.executeUpdate()
                }
                conn.prepareStatement(
                    """
                    UPDATE payments
                    SET status = 'REFUND_REQUESTED',
                        refund_reason = ?,
                        refunded_at_ms = ?
                    WHERE booking_id = ? AND status = 'COMPLETED'
                    """.trimIndent(),
                ).use { ps ->
                    ps.setString(1, "Auto-cancelled after 2nd sample rejection: $reason")
                    ps.setLong(2, now)
                    ps.setString(3, bookingId)
                    ps.executeUpdate()
                }
            }

            BookingLifecycleService.recordStatusHistory(
                conn = conn,
                bookingId = bookingId,
                fromStatus = currentStatus,
                toStatus = targetStatus,
                actorUserId = actor.id,
                note = "Lab rejected sample ($nextCount): $reason",
                now = now,
            )
            AuditService.log(
                conn = conn,
                actor = actor,
                action = if (targetStatus == "CANCELLED") "LAB_REJECT_AUTOCANCEL" else "LAB_REJECT_SAMPLE",
                targetType = "BOOKING",
                targetId = bookingId,
                reason = reason,
                now = now,
            )
            targetStatus to (row[0] as String)
        }

        when (outcome.first) {
            "NOT_FOUND" -> call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Booking not found"))
            "CITY_FORBIDDEN" -> call.respond(HttpStatusCode.Forbidden, ErrorResponse("FORBIDDEN", "Booking belongs to another city"))
            "INVALID_STATE" -> call.respond(HttpStatusCode.Conflict, ErrorResponse("INVALID_STATE", "Sample cannot be rejected in its current state."))
            "CANCELLED" -> {
                notifyStatusTransition(
                    outcome.second!!,
                    bookingId,
                    "CANCELLED",
                    reason = "Sample could not be processed twice ($reason). A full refund has been initiated.",
                )
                call.respond(loadLabQueueItem(bookingId)!!)
            }
            else -> {
                notifyStatusTransition(outcome.second!!, bookingId, "RECOLLECTION_REQUIRED", reason = reason)
                call.respond(loadLabQueueItem(bookingId)!!)
            }
        }
    }

    get("/bookings/{id}/pdf") {
        val actor = call.activeUser()
        val bookingId = call.parameters["id"]!!
        val row = Database.useConnection { conn ->
            conn.prepareStatement(
                """
                SELECT b.city, b.assigned_lab_id, lr.pdf_key
                FROM bookings b
                LEFT JOIN lab_reports lr ON lr.booking_id = b.id
                WHERE b.id = ?
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, bookingId)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) null else Triple(
                        rs.getString("city"),
                        rs.getString("assigned_lab_id"),
                        rs.getString("pdf_key"),
                    )
                }
            }
        }
        if (row == null || (actor.role != UserRole.ADMIN && row.second != null && row.second != actor.id)) {
            call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Report PDF not found"))
            return@get
        }
        if (!RbacPolicy.canAccessCity(actor, row.first)) {
            call.respond(HttpStatusCode.Forbidden, ErrorResponse("FORBIDDEN", "Booking belongs to another city"))
            return@get
        }
        val file = AuditService.resolvePrivateFile(row.third)
        if (file == null) {
            call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Lab PDF not available yet."))
        } else {
            call.response.header(HttpHeaders.ContentDisposition, "inline; filename=report-${bookingId.take(8)}.pdf")
            call.respondBytes(file.readBytes(), ContentType.Application.Pdf)
        }
    }
}

fun Route.registerDoctorRoutes() {
    get("/queue") {
        val actor = call.activeUser()
        val items = Database.useConnection { conn ->
            conn.prepareStatement(
                """
                SELECT b.id AS booking_id, p.name AS package_name,
                       u.full_name AS patient_name, u.phone AS patient_phone, u.gender, u.dob,
                       b.city, s.date_iso, b.status, b.assigned_doctor_id, b.verification_deadline_ms,
                       lr.summary_json, COALESCE(lr.is_urgent, FALSE) AS is_urgent, lr.pdf_key, lr.flagged_reason
                FROM bookings b
                JOIN users u ON u.id = b.user_id
                JOIN packages p ON p.id = b.package_id
                JOIN slots s ON s.id = b.slot_id
                LEFT JOIN lab_reports lr ON lr.booking_id = b.id
                WHERE b.status IN ('DOCTOR_REVIEW', 'AWAITING_VERIFICATION')
                  AND (? = TRUE OR b.assigned_doctor_id IS NULL OR b.assigned_doctor_id = ?)
                ORDER BY COALESCE(lr.is_urgent, FALSE) DESC,
                         CASE b.status WHEN 'DOCTOR_REVIEW' THEN 0 ELSE 1 END,
                         b.updated_at_ms ASC
                """.trimIndent(),
            ).use { ps ->
                ps.setBoolean(1, actor.role == UserRole.ADMIN)
                ps.setString(2, actor.id)
                ps.executeQuery().use { rs ->
                    buildList { while (rs.next()) add(mapDoctorQueueItem(rs)) }
                }
            }
        }
        call.respond(items)
    }

    post("/bookings/{id}/claim") {
        val actor = call.activeUser()
        val bookingId = call.parameters["id"]!!
        if (actor.role != UserRole.DOCTOR || actor.nmcNumber.isBlank()) {
            call.respond(
                HttpStatusCode.Forbidden,
                ErrorResponse("PHYSICIAN_REQUIRED", "Only a Doctor account with a verified NMC registration can claim clinical cases."),
            )
            return@post
        }
        val now = System.currentTimeMillis()
        val outcome = Database.transaction { conn ->
            val row = conn.prepareStatement(
                "SELECT status, assigned_doctor_id FROM bookings WHERE id = ? FOR UPDATE",
            ).use { ps ->
                ps.setString(1, bookingId)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) null else rs.getString("status") to rs.getString("assigned_doctor_id")
                }
            } ?: return@transaction "NOT_FOUND"

            if (actor.role != UserRole.ADMIN && row.second != null && row.second != actor.id) {
                return@transaction "NOT_FOUND"
            }
            if (row.first !in setOf("DOCTOR_REVIEW", "AWAITING_VERIFICATION")) {
                return@transaction "INVALID_STATE"
            }

            conn.prepareStatement(
                "UPDATE bookings SET assigned_doctor_id = ?, updated_at_ms = ? WHERE id = ?",
            ).use { ps ->
                ps.setString(1, actor.id)
                ps.setLong(2, now)
                ps.setString(3, bookingId)
                ps.executeUpdate()
            }
            AuditService.log(
                conn = conn,
                actor = actor,
                action = "DOCTOR_CLAIM",
                targetType = "BOOKING",
                targetId = bookingId,
                now = now,
            )
            "OK"
        }
        when (outcome) {
            "NOT_FOUND" -> call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Booking not found"))
            "INVALID_STATE" -> call.respond(HttpStatusCode.Conflict, ErrorResponse("INVALID_STATE", "Case is not ready for doctor claim."))
            else -> call.respond(loadDoctorQueueItem(bookingId)!!)
        }
    }

    post("/bookings/{id}/complete") {
        val actor = call.activeUser()
        val bookingId = call.parameters["id"]!!
        if (actor.role != UserRole.DOCTOR || actor.nmcNumber.isBlank()) {
            call.respond(
                HttpStatusCode.Forbidden,
                ErrorResponse("PHYSICIAN_REQUIRED", "Only a Doctor account with a verified NMC registration can sign off clinical reports."),
            )
            return@post
        }
        val req = call.receive<DoctorCompleteRequest>()
        val advice = req.advice.trim()
        val nmc = actor.nmcNumber.trim()
        val doctorName = actor.fullName.trim().ifBlank { req.doctorName?.trim().orEmpty() }.ifBlank { "Dr. M-Nirog" }
        if (advice.isBlank()) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("VALIDATION_ERROR", "Enter clinical advice before signing off."))
            return@post
        }
        if (nmc.isBlank()) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("NMC_REQUIRED", "NMC registration number is required for doctor sign-off."))
            return@post
        }

        val now = System.currentTimeMillis()
        val outcome = Database.transaction { conn ->
            val row = conn.prepareStatement(
                "SELECT user_id, status, assigned_doctor_id FROM bookings WHERE id = ? FOR UPDATE",
            ).use { ps ->
                ps.setString(1, bookingId)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) null else Triple(
                        rs.getString("user_id"),
                        rs.getString("status"),
                        rs.getString("assigned_doctor_id"),
                    )
                }
            } ?: return@transaction "NOT_FOUND" to null

            if (actor.role != UserRole.ADMIN && row.third != null && row.third != actor.id) {
                return@transaction "NOT_FOUND" to null
            }
            if (!BookingLifecycleService.canTransition(row.second, "COMPLETED", actor.role)) {
                return@transaction "INVALID_STATE" to null
            }

            conn.prepareStatement(
                """
                UPDATE lab_reports
                SET doctor_name = ?,
                    doctor_nmc = ?,
                    doctor_advice = ?,
                    is_urgent = COALESCE(?, is_urgent),
                    signed_at_ms = ?,
                    updated_at_ms = ?
                WHERE booking_id = ?
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, doctorName)
                ps.setString(2, nmc)
                ps.setString(3, advice)
                if (req.urgent != null) ps.setBoolean(4, req.urgent) else ps.setNull(4, java.sql.Types.BOOLEAN)
                ps.setLong(5, now)
                ps.setLong(6, now)
                ps.setString(7, bookingId)
                ps.executeUpdate()
            }

            conn.prepareStatement(
                """
                UPDATE bookings
                SET status = 'COMPLETED',
                    assigned_doctor_id = COALESCE(assigned_doctor_id, ?),
                    updated_at_ms = ?
                WHERE id = ?
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, actor.id)
                ps.setLong(2, now)
                ps.setString(3, bookingId)
                ps.executeUpdate()
            }

            BookingLifecycleService.recordStatusHistory(
                conn = conn,
                bookingId = bookingId,
                fromStatus = row.second,
                toStatus = "COMPLETED",
                actorUserId = actor.id,
                note = "Signed off by $doctorName (NMC $nmc)",
                now = now,
            )
            AuditService.log(
                conn = conn,
                actor = actor,
                action = "DOCTOR_SIGN_OFF",
                targetType = "BOOKING",
                targetId = bookingId,
                reason = "Signed with NMC $nmc",
                now = now,
            )
            "OK" to row.first
        }

        when (outcome.first) {
            "NOT_FOUND" -> call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Booking not found"))
            "INVALID_STATE" -> call.respond(HttpStatusCode.Conflict, ErrorResponse("INVALID_STATE", "Wait for patient verification or 72h review window before signing off."))
            else -> {
                notifyStatusTransition(outcome.second!!, bookingId, "COMPLETED")
                call.respond(loadDoctorQueueItem(bookingId)!!)
            }
        }
    }

    post("/bookings/{id}/return-to-lab") {
        val actor = call.activeUser()
        val bookingId = call.parameters["id"]!!
        if (actor.role != UserRole.DOCTOR || actor.nmcNumber.isBlank()) {
            call.respond(
                HttpStatusCode.Forbidden,
                ErrorResponse("PHYSICIAN_REQUIRED", "Only a Doctor account with a verified NMC registration can return reports to the lab."),
            )
            return@post
        }
        val req = call.receive<DoctorReturnRequest>()
        val reason = req.reason.trim()
        if (reason.isBlank()) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("REASON_REQUIRED", "Enter a reason for returning this report to the lab."))
            return@post
        }

        val now = System.currentTimeMillis()
        val outcome = Database.transaction { conn ->
            val row = conn.prepareStatement(
                "SELECT user_id, status, assigned_doctor_id FROM bookings WHERE id = ? FOR UPDATE",
            ).use { ps ->
                ps.setString(1, bookingId)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) null else Triple(
                        rs.getString("user_id"),
                        rs.getString("status"),
                        rs.getString("assigned_doctor_id"),
                    )
                }
            } ?: return@transaction "NOT_FOUND" to null

            if (actor.role != UserRole.ADMIN && row.third != null && row.third != actor.id) {
                return@transaction "NOT_FOUND" to null
            }
            if (!BookingLifecycleService.canTransition(row.second, "CORRECTION_REQUIRED", actor.role)) {
                return@transaction "INVALID_STATE" to null
            }

            conn.prepareStatement(
                """
                UPDATE lab_reports
                SET flagged_reason = ?, flagged_at_ms = ?, updated_at_ms = ?
                WHERE booking_id = ?
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, "Doctor return: $reason")
                ps.setLong(2, now)
                ps.setLong(3, now)
                ps.setString(4, bookingId)
                ps.executeUpdate()
            }

            conn.prepareStatement(
                "UPDATE bookings SET status = 'CORRECTION_REQUIRED', updated_at_ms = ? WHERE id = ?",
            ).use { ps ->
                ps.setLong(1, now)
                ps.setString(2, bookingId)
                ps.executeUpdate()
            }

            BookingLifecycleService.recordStatusHistory(
                conn = conn,
                bookingId = bookingId,
                fromStatus = row.second,
                toStatus = "CORRECTION_REQUIRED",
                actorUserId = actor.id,
                note = "Doctor returned to lab: $reason",
                now = now,
            )
            AuditService.log(
                conn = conn,
                actor = actor,
                action = "DOCTOR_RETURN_TO_LAB",
                targetType = "BOOKING",
                targetId = bookingId,
                reason = reason,
                now = now,
            )
            "OK" to row.first
        }

        when (outcome.first) {
            "NOT_FOUND" -> call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Booking not found"))
            "INVALID_STATE" -> call.respond(HttpStatusCode.Conflict, ErrorResponse("INVALID_STATE", "Report cannot be returned to lab right now."))
            else -> {
                notifyStatusTransition(outcome.second!!, bookingId, "CORRECTION_REQUIRED", reason = reason)
                call.respond(loadDoctorQueueItem(bookingId)!!)
            }
        }
    }

    get("/bookings/{id}/pdf") {
        val actor = call.activeUser()
        val bookingId = call.parameters["id"]!!
        val row = Database.useConnection { conn ->
            conn.prepareStatement(
                """
                SELECT b.assigned_doctor_id, lr.pdf_key
                FROM bookings b
                LEFT JOIN lab_reports lr ON lr.booking_id = b.id
                WHERE b.id = ?
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, bookingId)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) null else rs.getString("assigned_doctor_id") to rs.getString("pdf_key")
                }
            }
        }
        if (row == null || (actor.role != UserRole.ADMIN && row.first != null && row.first != actor.id)) {
            call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Report PDF not found"))
            return@get
        }
        val file = AuditService.resolvePrivateFile(row.second)
        if (file == null) {
            call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Lab PDF not available yet."))
        } else {
            call.response.header(HttpHeaders.ContentDisposition, "inline; filename=report-${bookingId.take(8)}.pdf")
            call.respondBytes(file.readBytes(), ContentType.Application.Pdf)
        }
    }
}

private fun parseLabValues(raw: String?): List<LabValueDto> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching { labJson.decodeFromString<List<LabValueDto>>(raw) }.getOrDefault(emptyList())
}

private fun mapLabQueueItem(rs: ResultSet): LabQueueItemDto {
    val patientName = rs.getString("patient_name").ifBlank { rs.getString("patient_phone") }
    return LabQueueItemDto(
        bookingId = rs.getString("booking_id"),
        packageId = rs.getString("package_id"),
        packageName = rs.getString("package_name"),
        patientName = patientName,
        city = rs.getString("city"),
        dateLabel = formatDateLabel(rs.getString("date_iso")),
        slotLabel = rs.getString("slot_label"),
        status = rs.getString("status"),
        sampleBarcode = rs.getString("sample_barcode"),
        assignedLabId = rs.getString("assigned_lab_id"),
        includedTests = rs.getString("included_tests").split("|").filter { it.isNotBlank() },
        values = parseLabValues(rs.getString("summary_json")),
        flaggedReason = rs.getString("flagged_reason"),
        hasPdf = !rs.getString("pdf_key").isNullOrBlank(),
        isUrgent = rs.getBoolean("is_urgent"),
        recollectionCount = rs.getInt("recollection_count"),
    )
}

private fun loadLabQueueItem(bookingId: String): LabQueueItemDto? {
    return Database.useConnection { conn ->
        conn.prepareStatement(
            """
            SELECT b.id AS booking_id, b.package_id, p.name AS package_name, p.included_tests,
                   u.full_name AS patient_name, u.phone AS patient_phone,
                   b.city, s.date_iso, s.label AS slot_label, b.status,
                   pk.sample_barcode, b.assigned_lab_id, b.recollection_count,
                   lr.summary_json, lr.flagged_reason, lr.pdf_key, COALESCE(lr.is_urgent, FALSE) AS is_urgent
            FROM bookings b
            JOIN users u ON u.id = b.user_id
            JOIN packages p ON p.id = b.package_id
            JOIN slots s ON s.id = b.slot_id
            LEFT JOIN pickups pk ON pk.booking_id = b.id
            LEFT JOIN lab_reports lr ON lr.booking_id = b.id
            WHERE b.id = ?
            """.trimIndent(),
        ).use { ps ->
            ps.setString(1, bookingId)
            ps.executeQuery().use { rs -> if (rs.next()) mapLabQueueItem(rs) else null }
        }
    }
}

private fun mapDoctorQueueItem(rs: ResultSet): DoctorQueueItemDto {
    val patientName = rs.getString("patient_name").ifBlank { rs.getString("patient_phone") }
    return DoctorQueueItemDto(
        bookingId = rs.getString("booking_id"),
        packageName = rs.getString("package_name"),
        patientName = patientName,
        patientGender = rs.getString("gender"),
        patientDob = rs.getString("dob"),
        city = rs.getString("city"),
        dateLabel = formatDateLabel(rs.getString("date_iso")),
        status = rs.getString("status"),
        assignedDoctorId = rs.getString("assigned_doctor_id"),
        values = parseLabValues(rs.getString("summary_json")),
        isUrgent = rs.getBoolean("is_urgent"),
        hasPdf = !rs.getString("pdf_key").isNullOrBlank(),
        verificationDeadlineMs = rs.getObject("verification_deadline_ms")?.let { (it as Number).toLong() },
        flaggedReason = rs.getString("flagged_reason"),
    )
}

private fun loadDoctorQueueItem(bookingId: String): DoctorQueueItemDto? {
    return Database.useConnection { conn ->
        conn.prepareStatement(
            """
            SELECT b.id AS booking_id, p.name AS package_name,
                   u.full_name AS patient_name, u.phone AS patient_phone, u.gender, u.dob,
                   b.city, s.date_iso, b.status, b.assigned_doctor_id, b.verification_deadline_ms,
                   lr.summary_json, COALESCE(lr.is_urgent, FALSE) AS is_urgent, lr.pdf_key, lr.flagged_reason
            FROM bookings b
            JOIN users u ON u.id = b.user_id
            JOIN packages p ON p.id = b.package_id
            JOIN slots s ON s.id = b.slot_id
            LEFT JOIN lab_reports lr ON lr.booking_id = b.id
            WHERE b.id = ?
            """.trimIndent(),
        ).use { ps ->
            ps.setString(1, bookingId)
            ps.executeQuery().use { rs -> if (rs.next()) mapDoctorQueueItem(rs) else null }
        }
    }
}
