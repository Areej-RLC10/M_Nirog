package com.mnirog.backend

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import java.sql.ResultSet

fun Route.registerDispatcherRoutes() {
    get("/overview") {
        val actor = call.activeUser()
        val requestedCity = call.request.queryParameters["city"]?.trim()?.uppercase().orEmpty()
        val effectiveCity = when {
            actor.role == UserRole.ADMIN -> requestedCity
            actor.city.isNotBlank() -> actor.city.uppercase()
            else -> requestedCity
        }
        call.respond(loadDispatcherOverview(effectiveCity))
    }

    post("/bookings/{id}/assign") {
        val actor = call.activeUser()
        val bookingId = call.parameters["id"]!!
        val req = call.receive<AssignPickerRequest>()
        val targetPickerId = req.pickerId.trim()
        val reason = req.reason?.trim().orEmpty()
        if (targetPickerId.isBlank()) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("VALIDATION_ERROR", "Select a picker first."))
            return@post
        }

        val now = System.currentTimeMillis()
        val outcome = Database.transaction { conn ->
            val booking = conn.prepareStatement(
                "SELECT user_id, status, city FROM bookings WHERE id = ? FOR UPDATE",
            ).use { ps ->
                ps.setString(1, bookingId)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) null else Triple(
                        rs.getString("user_id"),
                        rs.getString("status"),
                        rs.getString("city"),
                    )
                }
            } ?: return@transaction "NOT_FOUND" to null

            if (!RbacPolicy.canAccessCity(actor, booking.third)) {
                return@transaction "CITY_FORBIDDEN" to null
            }

            val existingPickup = conn.prepareStatement(
                "SELECT id, picker_id FROM pickups WHERE booking_id = ? FOR UPDATE",
            ).use { ps ->
                ps.setString(1, bookingId)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) null else rs.getString("id") to rs.getString("picker_id")
                }
            }

            val isReassign = existingPickup != null || booking.second in setOf("PICKER_ASSIGNED", "PATIENT_NO_SHOW")
            if (isReassign && reason.isBlank()) {
                return@transaction "REASON_REQUIRED" to null
            }
            if (!BookingLifecycleService.canTransition(booking.second, "PICKER_ASSIGNED", actor.role)) {
                return@transaction "INVALID_STATE" to null
            }

            val picker = conn.prepareStatement(
                "SELECT id, role, is_active, city FROM users WHERE id = ?",
            ).use { ps ->
                ps.setString(1, targetPickerId)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) null else listOf(
                        rs.getString("role"),
                        rs.getBoolean("is_active"),
                        rs.getString("city"),
                    )
                }
            } ?: return@transaction "PICKER_NOT_FOUND" to null

            if (picker[0] != UserRole.PICKER.name || !(picker[1] as Boolean)) {
                return@transaction "PICKER_INVALID" to null
            }
            val pickerCity = picker[2] as String
            if (pickerCity.isNotBlank() && !pickerCity.equals(booking.third, ignoreCase = true)) {
                return@transaction "CITY_MISMATCH" to null
            }

            val pickupId = existingPickup?.first ?: "pk-${bookingId.take(8)}"
            conn.prepareStatement(
                """
                INSERT INTO pickups (id, booking_id, picker_id, status, arrived_at_ms, sample_barcode, updated_at_ms)
                VALUES (?, ?, ?, 'ASSIGNED', NULL, NULL, ?)
                ON CONFLICT (booking_id) DO UPDATE
                SET picker_id = EXCLUDED.picker_id,
                    status = 'ASSIGNED',
                    arrived_at_ms = NULL,
                    sample_barcode = NULL,
                    updated_at_ms = EXCLUDED.updated_at_ms
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, pickupId)
                ps.setString(2, bookingId)
                ps.setString(3, targetPickerId)
                ps.setLong(4, now)
                ps.executeUpdate()
            }

            conn.prepareStatement(
                "UPDATE bookings SET status = 'PICKER_ASSIGNED', hold_expires_at_ms = NULL, updated_at_ms = ? WHERE id = ?",
            ).use { ps ->
                ps.setLong(1, now)
                ps.setString(2, bookingId)
                ps.executeUpdate()
            }

            val note = if (isReassign) "Reassigned picker to $targetPickerId: $reason" else "Assigned picker $targetPickerId"
            BookingLifecycleService.recordStatusHistory(
                conn = conn,
                bookingId = bookingId,
                fromStatus = booking.second,
                toStatus = "PICKER_ASSIGNED",
                actorUserId = actor.id,
                note = note,
                now = now,
            )
            AuditService.log(
                conn = conn,
                actor = actor,
                action = if (isReassign) "DISPATCH_REASSIGN" else "DISPATCH_ASSIGN",
                targetType = "BOOKING",
                targetId = bookingId,
                reason = reason.ifBlank { "Initial picker assignment" },
                metadataJson = """{"pickerId":"$targetPickerId"}""",
                now = now,
            )
            "OK" to booking.first
        }

        when (outcome.first) {
            "NOT_FOUND" -> call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Booking not found"))
            "CITY_FORBIDDEN" -> call.respond(HttpStatusCode.Forbidden, ErrorResponse("FORBIDDEN", "Booking belongs to another city"))
            "REASON_REQUIRED" -> call.respond(HttpStatusCode.BadRequest, ErrorResponse("REASON_REQUIRED", "Enter a reason to reassign this pickup."))
            "INVALID_STATE" -> call.respond(HttpStatusCode.Conflict, ErrorResponse("INVALID_STATE", "Booking cannot be assigned a picker in its current state."))
            "PICKER_NOT_FOUND", "PICKER_INVALID" -> call.respond(HttpStatusCode.BadRequest, ErrorResponse("INVALID_PICKER", "Selected user is not an active picker."))
            "CITY_MISMATCH" -> call.respond(HttpStatusCode.BadRequest, ErrorResponse("CITY_MISMATCH", "Picker does not serve the booking city."))
            else -> {
                notifyStatusTransition(outcome.second!!, bookingId, "PICKER_ASSIGNED")
                notifyUser(
                    userId = targetPickerId,
                    bookingId = bookingId,
                    title = "New sample pickup assigned",
                    body = "A home sample pickup has been assigned to your queue.",
                    category = "PICKUP",
                )
                call.respond(loadDispatcherBooking(bookingId)!!)
            }
        }
    }

    post("/bookings/{id}/no-show/recollect") {
        val actor = call.activeUser()
        val bookingId = call.parameters["id"]!!
        val req = call.receive<DispatcherNoShowRecollectRequest>()
        val reason = req.reason.trim()
        if (reason.isBlank()) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("REASON_REQUIRED", "Enter a recollection note for the patient."))
            return@post
        }

        val now = System.currentTimeMillis()
        val outcome = Database.transaction { conn ->
            val row = conn.prepareStatement(
                "SELECT user_id, status, city FROM bookings WHERE id = ? FOR UPDATE",
            ).use { ps ->
                ps.setString(1, bookingId)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) null else Triple(rs.getString("user_id"), rs.getString("status"), rs.getString("city"))
                }
            } ?: return@transaction "NOT_FOUND" to null

            if (!RbacPolicy.canAccessCity(actor, row.third)) {
                return@transaction "CITY_FORBIDDEN" to null
            }
            if (!BookingLifecycleService.canTransition(row.second, "RECOLLECTION_REQUIRED", actor.role)) {
                return@transaction "INVALID_STATE" to null
            }

            conn.prepareStatement(
                """
                UPDATE bookings
                SET status = 'RECOLLECTION_REQUIRED',
                    recollection_reason = ?,
                    recollection_count = recollection_count + 1,
                    updated_at_ms = ?
                WHERE id = ?
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, reason)
                ps.setLong(2, now)
                ps.setString(3, bookingId)
                ps.executeUpdate()
            }

            BookingLifecycleService.recordStatusHistory(
                conn = conn,
                bookingId = bookingId,
                fromStatus = row.second,
                toStatus = "RECOLLECTION_REQUIRED",
                actorUserId = actor.id,
                note = "Dispatcher approved no-show recollection: $reason",
                now = now,
            )
            AuditService.log(
                conn = conn,
                actor = actor,
                action = "NOSHOW_RECOLLECT",
                targetType = "BOOKING",
                targetId = bookingId,
                reason = reason,
                now = now,
            )
            "OK" to row.first
        }

        when (outcome.first) {
            "NOT_FOUND" -> call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Booking not found"))
            "CITY_FORBIDDEN" -> call.respond(HttpStatusCode.Forbidden, ErrorResponse("FORBIDDEN", "Booking belongs to another city"))
            "INVALID_STATE" -> call.respond(HttpStatusCode.Conflict, ErrorResponse("INVALID_STATE", "Only no-show bookings can be approved for recollection here."))
            else -> {
                notifyStatusTransition(outcome.second!!, bookingId, "RECOLLECTION_REQUIRED", reason = reason)
                call.respond(loadDispatcherBooking(bookingId)!!)
            }
        }
    }

    get("/pickups/{id}/photo") {
        val actor = call.activeUser()
        val pickupId = call.parameters["id"]!!
        val info = Database.useConnection { conn ->
            conn.prepareStatement(
                """
                SELECT pk.doorway_photo_key, b.city
                FROM pickups pk
                JOIN bookings b ON b.id = pk.booking_id
                WHERE pk.id = ?
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, pickupId)
                ps.executeQuery().use { rs ->
                    if (rs.next()) rs.getString("doorway_photo_key") to rs.getString("city") else null
                }
            }
        }
        if (info == null) {
            call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Pickup not found"))
            return@get
        }
        if (!RbacPolicy.canAccessCity(actor, info.second)) {
            call.respond(HttpStatusCode.Forbidden, ErrorResponse("FORBIDDEN", "Pickup belongs to another city"))
            return@get
        }
        val file = AuditService.resolvePrivateFile(info.first)
        if (file == null) {
            call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "No doorway photo proof found"))
        } else {
            call.respondBytes(file.readBytes(), ContentType.Image.JPEG)
        }
    }
}

private fun mapDispatcherBooking(rs: ResultSet): DispatcherBookingDto {
    val patientName = rs.getString("patient_name").ifBlank { rs.getString("patient_phone") }
    return DispatcherBookingDto(
        bookingId = rs.getString("booking_id"),
        pickupId = rs.getString("pickup_id"),
        patientName = patientName,
        patientPhone = rs.getString("patient_phone"),
        packageName = rs.getString("package_name"),
        city = rs.getString("city"),
        dateLabel = formatDateLabel(rs.getString("date_iso")),
        slotLabel = rs.getString("slot_label"),
        addressLine = rs.getString("address_line"),
        status = rs.getString("status"),
        pickupStatus = rs.getString("pickup_status"),
        pickerId = rs.getString("picker_id"),
        pickerName = rs.getString("picker_name"),
        pickerPhone = rs.getString("picker_phone"),
        arrivedAtMs = rs.getObject("arrived_at_ms")?.let { (it as Number).toLong() },
        hasPhotoProof = !rs.getString("doorway_photo_key").isNullOrBlank(),
        recollectionReason = rs.getString("recollection_reason"),
        recollectionCount = rs.getInt("recollection_count"),
    )
}

private fun loadDispatcherBooking(bookingId: String): DispatcherBookingDto? {
    return Database.useConnection { conn ->
        conn.prepareStatement(
            """
            SELECT b.id AS booking_id, pk.id AS pickup_id,
                   u.full_name AS patient_name, u.phone AS patient_phone,
                   p.name AS package_name, b.city, s.date_iso, s.label AS slot_label,
                   b.address_line, b.status, pk.status AS pickup_status,
                   pk.picker_id, pu.full_name AS picker_name, pu.phone AS picker_phone,
                   pk.arrived_at_ms, pk.doorway_photo_key,
                   b.recollection_reason, b.recollection_count
            FROM bookings b
            JOIN users u ON u.id = b.user_id
            JOIN packages p ON p.id = b.package_id
            JOIN slots s ON s.id = b.slot_id
            LEFT JOIN pickups pk ON pk.booking_id = b.id
            LEFT JOIN users pu ON pu.id = pk.picker_id
            WHERE b.id = ?
            """.trimIndent(),
        ).use { ps ->
            ps.setString(1, bookingId)
            ps.executeQuery().use { rs -> if (rs.next()) mapDispatcherBooking(rs) else null }
        }
    }
}

private fun loadDispatcherOverview(cityFilter: String): DispatcherOverviewDto {
    return Database.useConnection { conn ->
        val allRows = conn.prepareStatement(
            """
            SELECT b.id AS booking_id, pk.id AS pickup_id,
                   u.full_name AS patient_name, u.phone AS patient_phone,
                   p.name AS package_name, b.city, s.date_iso, s.label AS slot_label,
                   b.address_line, b.status, pk.status AS pickup_status,
                   pk.picker_id, pu.full_name AS picker_name, pu.phone AS picker_phone,
                   pk.arrived_at_ms, pk.doorway_photo_key,
                   b.recollection_reason, b.recollection_count
            FROM bookings b
            JOIN users u ON u.id = b.user_id
            JOIN packages p ON p.id = b.package_id
            JOIN slots s ON s.id = b.slot_id
            LEFT JOIN pickups pk ON pk.booking_id = b.id
            LEFT JOIN users pu ON pu.id = pk.picker_id
            WHERE b.status IN ('PAID', 'RECOLLECTION_REQUIRED', 'PICKER_ASSIGNED', 'PATIENT_NO_SHOW')
              AND (? = '' OR b.city = ?)
            ORDER BY s.date_iso ASC, s.label ASC, b.updated_at_ms ASC
            """.trimIndent(),
        ).use { ps ->
            ps.setString(1, cityFilter)
            ps.setString(2, cityFilter)
            ps.executeQuery().use { rs ->
                buildList { while (rs.next()) add(mapDispatcherBooking(rs)) }
            }
        }

        val pickers = conn.prepareStatement(
            """
            SELECT u.id, u.full_name, u.phone, u.city,
                   COUNT(pk.id) FILTER (WHERE pk.status IN ('ASSIGNED', 'ARRIVED')) AS active_pickups
            FROM users u
            LEFT JOIN pickups pk ON pk.picker_id = u.id
            WHERE u.role = 'PICKER'
              AND u.is_active = TRUE
              AND (? = '' OR u.city = '' OR u.city = ?)
            GROUP BY u.id, u.full_name, u.phone, u.city
            ORDER BY u.city ASC, active_pickups ASC, u.full_name ASC
            """.trimIndent(),
        ).use { ps ->
            ps.setString(1, cityFilter)
            ps.setString(2, cityFilter)
            ps.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(
                            PickerSummaryDto(
                                id = rs.getString("id"),
                                fullName = rs.getString("full_name").ifBlank { rs.getString("phone") },
                                phone = rs.getString("phone"),
                                city = rs.getString("city"),
                                activePickups = rs.getInt("active_pickups"),
                            ),
                        )
                    }
                }
            }
        }

        DispatcherOverviewDto(
            unassignedBookings = allRows.filter { it.status in setOf("PAID", "RECOLLECTION_REQUIRED") },
            activePickups = allRows.filter { it.status == "PICKER_ASSIGNED" },
            noShowQueue = allRows.filter { it.status == "PATIENT_NO_SHOW" },
            pickers = pickers,
        )
    }
}
