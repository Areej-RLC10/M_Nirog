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
import java.io.File
import java.util.Base64

fun Route.registerPickerRoutes() {
    get("/pickups") {
        val actor = call.activeUser()
        call.respond(loadPickerPickups(actor.id))
    }

    post("/assign-paid") {
        if (!ServerConfig.enableDevRoutes) {
            call.respond(HttpStatusCode.NotFound, ErrorResponse("DEV_ROUTES_DISABLED", "Dev routes are disabled"))
            return@post
        }
        val actor = call.activeUser()
        val now = System.currentTimeMillis()
        val cityFilter = if (actor.role == UserRole.ADMIN) "" else actor.city
        val paidIds = Database.transaction { conn ->
            val ids = conn.prepareStatement(
                """
                SELECT b.id
                FROM bookings b
                LEFT JOIN pickups pk ON pk.booking_id = b.id
                WHERE b.status = 'PAID'
                  AND pk.id IS NULL
                  AND (? = '' OR b.city = ?)
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, cityFilter)
                ps.setString(2, cityFilter)
                ps.executeQuery().use { rs ->
                    buildList { while (rs.next()) add(rs.getString(1)) }
                }
            }
            ids.forEach { bId ->
                if (BookingLifecycleService.canTransition("PAID", "PICKER_ASSIGNED", actor.role, isSystem = true)) {
                    conn.prepareStatement(
                        """
                        INSERT INTO pickups (id, booking_id, picker_id, status, updated_at_ms)
                        VALUES (?, ?, ?, 'ASSIGNED', ?)
                        ON CONFLICT (booking_id) DO NOTHING
                        """.trimIndent(),
                    ).use { ps ->
                        ps.setString(1, "pk-${bId.take(8)}")
                        ps.setString(2, bId)
                        ps.setString(3, actor.id)
                        ps.setLong(4, now)
                        ps.executeUpdate()
                    }
                    conn.prepareStatement(
                        "UPDATE bookings SET status = 'PICKER_ASSIGNED', updated_at_ms = ? WHERE id = ? AND status = 'PAID'",
                    ).use { ps ->
                        ps.setLong(1, now)
                        ps.setString(2, bId)
                        ps.executeUpdate()
                    }
                    BookingLifecycleService.recordStatusHistory(
                        conn = conn,
                        bookingId = bId,
                        fromStatus = "PAID",
                        toStatus = "PICKER_ASSIGNED",
                        actorUserId = actor.id,
                        note = "Dev self-assigned by picker ${actor.id}",
                        now = now,
                    )
                }
            }
            ids
        }
        paidIds.forEach { bId -> notifyPickupEvent("pk-${bId.take(8)}", "PICKER_ASSIGNED") }
        call.respond(loadPickerPickups(actor.id))
    }

    post("/pickups/{id}/arrive") {
        val actor = call.activeUser()
        val pickupId = call.parameters["id"]!!
        val now = System.currentTimeMillis()
        val outcome = Database.transaction { conn ->
            val row = conn.prepareStatement(
                """
                SELECT pk.booking_id, pk.status, b.status AS booking_status, b.user_id
                FROM pickups pk
                JOIN bookings b ON b.id = pk.booking_id
                WHERE pk.id = ? AND pk.picker_id = ?
                FOR UPDATE
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, pickupId)
                ps.setString(2, actor.id)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) null else listOf(
                        rs.getString("booking_id"),
                        rs.getString("status"),
                        rs.getString("booking_status"),
                        rs.getString("user_id"),
                    )
                }
            } ?: return@transaction "NOT_FOUND" to null

            if (row[1] != "ASSIGNED" || row[2] != "PICKER_ASSIGNED") {
                return@transaction "INVALID_STATE" to null
            }

            conn.prepareStatement(
                """
                UPDATE pickups
                SET status = 'ARRIVED', arrived_at_ms = COALESCE(arrived_at_ms, ?), updated_at_ms = ?
                WHERE id = ? AND picker_id = ?
                """.trimIndent(),
            ).use { ps ->
                ps.setLong(1, now)
                ps.setLong(2, now)
                ps.setString(3, pickupId)
                ps.setString(4, actor.id)
                ps.executeUpdate()
            }
            BookingLifecycleService.recordStatusHistory(
                conn = conn,
                bookingId = row[0],
                fromStatus = row[2],
                toStatus = row[2],
                actorUserId = actor.id,
                note = "Picker arrived at patient doorway",
                now = now,
            )
            "OK" to (row[3] to row[0])
        }

        when (outcome.first) {
            "NOT_FOUND" -> call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Pickup not found"))
            "INVALID_STATE" -> call.respond(HttpStatusCode.Conflict, ErrorResponse("INVALID_STATE", "Pickup is no longer waiting for arrival"))
            else -> {
                val info = outcome.second!!
                notifyUser(
                    info.first,
                    info.second,
                    "Picker has arrived",
                    "Your phlebotomist has arrived at your doorway.",
                    "PICKUP",
                )
                call.respond(loadPickerPickupById(pickupId, actor.id)!!)
            }
        }
    }

    post("/pickups/{id}/dev-complete-wait") {
        if (!ServerConfig.enableDevRoutes) {
            call.respond(HttpStatusCode.NotFound, ErrorResponse("DEV_ROUTES_DISABLED", "Dev routes are disabled"))
            return@post
        }
        val actor = call.activeUser()
        val pickupId = call.parameters["id"]!!
        val now = System.currentTimeMillis()
        val past = now - 16 * 60_000L
        val ok = Database.transaction { conn ->
            conn.prepareStatement(
                """
                UPDATE pickups
                SET status = 'ARRIVED', arrived_at_ms = ?, updated_at_ms = ?
                WHERE id = ? AND picker_id = ? AND status IN ('ASSIGNED', 'ARRIVED')
                """.trimIndent(),
            ).use { ps ->
                ps.setLong(1, past)
                ps.setLong(2, now)
                ps.setString(3, pickupId)
                ps.setString(4, actor.id)
                ps.executeUpdate() > 0
            }
        }
        if (!ok) {
            call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Pickup not found"))
        } else {
            call.respond(loadPickerPickupById(pickupId, actor.id)!!)
        }
    }

    post("/pickups/{id}/collect") {
        val actor = call.activeUser()
        val pickupId = call.parameters["id"]!!
        val req = call.receive<CollectSampleRequest>()
        val code = req.sampleCode.trim()
        if (code.length < 4) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("INVALID_BARCODE", "Scan or enter a valid sample tube barcode."))
            return@post
        }
        val now = System.currentTimeMillis()
        val outcome = Database.transaction { conn ->
            val row = conn.prepareStatement(
                """
                SELECT pk.booking_id, pk.status, b.status AS booking_status
                FROM pickups pk
                JOIN bookings b ON b.id = pk.booking_id
                WHERE pk.id = ? AND pk.picker_id = ?
                FOR UPDATE
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, pickupId)
                ps.setString(2, actor.id)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) null else Triple(
                        rs.getString("booking_id"),
                        rs.getString("status"),
                        rs.getString("booking_status"),
                    )
                }
            } ?: return@transaction "NOT_FOUND"

            if (row.second != "ARRIVED") {
                return@transaction "WAIT_ARRIVAL"
            }
            if (!BookingLifecycleService.canTransition(row.third, "SAMPLE_COLLECTED", actor.role)) {
                return@transaction "INVALID_STATE"
            }

            conn.prepareStatement(
                """
                UPDATE pickups
                SET status = 'COLLECTED', sample_barcode = ?, updated_at_ms = ?
                WHERE id = ?
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, code)
                ps.setLong(2, now)
                ps.setString(3, pickupId)
                ps.executeUpdate()
            }
            conn.prepareStatement(
                "UPDATE bookings SET status = 'SAMPLE_COLLECTED', updated_at_ms = ? WHERE id = ?",
            ).use { ps ->
                ps.setLong(1, now)
                ps.setString(2, row.first)
                ps.executeUpdate()
            }
            BookingLifecycleService.recordStatusHistory(
                conn = conn,
                bookingId = row.first,
                fromStatus = row.third,
                toStatus = "SAMPLE_COLLECTED",
                actorUserId = actor.id,
                note = "Sample collected (barcode $code)",
                now = now,
            )
            "OK"
        }

        when (outcome) {
            "NOT_FOUND" -> call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Pickup not found"))
            "WAIT_ARRIVAL" -> call.respond(HttpStatusCode.Conflict, ErrorResponse("ARRIVAL_REQUIRED", "Mark arrival at doorway before collecting sample."))
            "INVALID_STATE" -> call.respond(HttpStatusCode.Conflict, ErrorResponse("INVALID_STATE", "Booking cannot move to sample collected right now."))
            else -> {
                notifyPickupEvent(pickupId, "SAMPLE_COLLECTED")
                call.respond(loadPickerPickupById(pickupId, actor.id)!!)
            }
        }
    }

    get("/pickups/{id}/photo") {
        val actor = call.activeUser()
        val pickupId = call.parameters["id"]!!
        val photoPath = Database.useConnection { conn ->
            val sql = if (actor.role == UserRole.ADMIN) {
                "SELECT doorway_photo_key FROM pickups WHERE id = ?"
            } else {
                "SELECT doorway_photo_key FROM pickups WHERE id = ? AND picker_id = ?"
            }
            conn.prepareStatement(sql).use { ps ->
                ps.setString(1, pickupId)
                if (actor.role != UserRole.ADMIN) ps.setString(2, actor.id)
                ps.executeQuery().use { rs ->
                    if (rs.next()) rs.getString("doorway_photo_key") else null
                }
            }
        }
        val file = AuditService.resolvePrivateFile(photoPath)
        if (file == null) {
            call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "No doorway photo proof found"))
        } else {
            call.respondBytes(file.readBytes(), ContentType.Image.JPEG)
        }
    }

    post("/pickups/{id}/no-show") {
        val actor = call.activeUser()
        val pickupId = call.parameters["id"]!!
        val req = call.receive<NoShowRequest>()
        val now = System.currentTimeMillis()
        if (req.photoBase64.isBlank()) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("PHOTO_REQUIRED", "Attach doorway photo proof first."))
            return@post
        }
        val decoded = runCatching { Base64.getDecoder().decode(req.photoBase64.trim()) }.getOrNull()
        if (decoded == null || decoded.isEmpty() || decoded.size > 6 * 1024 * 1024) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("INVALID_PHOTO", "Upload a valid JPEG/PNG doorway photo under 6 MB."))
            return@post
        }

        val outcome = Database.transaction { conn ->
            val row = conn.prepareStatement(
                """
                SELECT pk.booking_id, pk.status, pk.arrived_at_ms, b.status AS booking_status
                FROM pickups pk
                JOIN bookings b ON b.id = pk.booking_id
                WHERE pk.id = ? AND pk.picker_id = ?
                FOR UPDATE
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, pickupId)
                ps.setString(2, actor.id)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) null else listOf(
                        rs.getString("booking_id"),
                        rs.getString("status"),
                        rs.getObject("arrived_at_ms")?.let { (it as Number).toLong() },
                        rs.getString("booking_status"),
                    )
                }
            } ?: return@transaction "NOT_FOUND"

            if (row[1] != "ARRIVED") {
                return@transaction "WAIT_REQUIRED"
            }
            val arrivedAt = row[2] as? Long
            if (arrivedAt == null || (now - arrivedAt) < 15 * 60_000L) {
                return@transaction "WAIT_REQUIRED"
            }
            val bookingStatus = row[3] as String
            if (!BookingLifecycleService.canTransition(bookingStatus, "PATIENT_NO_SHOW", actor.role)) {
                return@transaction "INVALID_STATE"
            }

            val safeId = pickupId.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val dir = File("uploads/no_show").apply { mkdirs() }
            val photoFile = File(dir, "$safeId.jpg")
            photoFile.writeBytes(decoded)

            conn.prepareStatement(
                """
                UPDATE pickups
                SET status = 'NO_SHOW', doorway_photo_key = ?, updated_at_ms = ?
                WHERE id = ?
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, photoFile.path)
                ps.setLong(2, now)
                ps.setString(3, pickupId)
                ps.executeUpdate()
            }
            conn.prepareStatement(
                "UPDATE bookings SET status = 'PATIENT_NO_SHOW', updated_at_ms = ? WHERE id = ?",
            ).use { ps ->
                ps.setLong(1, now)
                ps.setString(2, row[0] as String)
                ps.executeUpdate()
            }
            BookingLifecycleService.recordStatusHistory(
                conn = conn,
                bookingId = row[0] as String,
                fromStatus = bookingStatus,
                toStatus = "PATIENT_NO_SHOW",
                actorUserId = actor.id,
                note = "Patient no-show after 15m wait; doorway proof saved",
                now = now,
            )
            "OK"
        }

        when (outcome) {
            "NOT_FOUND" -> call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Pickup not found"))
            "WAIT_REQUIRED" -> call.respond(HttpStatusCode.BadRequest, ErrorResponse("WAIT_REQUIRED", "You must wait 15 minutes before marking no-show."))
            "INVALID_STATE" -> call.respond(HttpStatusCode.Conflict, ErrorResponse("INVALID_STATE", "Booking cannot be marked no-show in its current state."))
            else -> {
                notifyPickupEvent(pickupId, "PATIENT_NO_SHOW")
                call.respond(loadPickerPickupById(pickupId, actor.id)!!)
            }
        }
    }
}

fun loadPickerPickups(pickerId: String): List<PickerPickupDto> {
    return Database.useConnection { conn ->
        conn.prepareStatement(
            """
            SELECT pk.id, pk.booking_id, pk.status, pk.sample_barcode, pk.arrived_at_ms, pk.doorway_photo_key,
                   u.full_name AS patient_name, u.phone AS patient_phone,
                   p.name AS package_name, s.date_iso, s.label AS slot_label,
                   b.address_line, b.city
            FROM pickups pk
            JOIN bookings b ON b.id = pk.booking_id
            JOIN users u ON u.id = b.user_id
            JOIN packages p ON p.id = b.package_id
            JOIN slots s ON s.id = b.slot_id
            WHERE pk.picker_id = ?
            ORDER BY pk.updated_at_ms DESC
            """.trimIndent(),
        ).use { ps ->
            ps.setString(1, pickerId)
            ps.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        val pkStatus = rs.getString("status")
                        val isOpen = pkStatus in setOf("ASSIGNED", "ARRIVED")
                        val name = rs.getString("patient_name").ifBlank { rs.getString("patient_phone") }
                        val city = rs.getString("city")
                        add(
                            PickerPickupDto(
                                id = rs.getString("id"),
                                bookingId = rs.getString("booking_id"),
                                patientName = name,
                                patientPhone = if (isOpen) rs.getString("patient_phone") else "",
                                packageName = rs.getString("package_name"),
                                dateLabel = formatDateLabel(rs.getString("date_iso")),
                                slotLabel = rs.getString("slot_label"),
                                address = if (isOpen) rs.getString("address_line") else "$city (completed)",
                                city = city,
                                status = pkStatus,
                                sampleCode = rs.getString("sample_barcode"),
                                arrivedAtMs = rs.getObject("arrived_at_ms")?.let { (it as Number).toLong() },
                                hasPhotoProof = !rs.getString("doorway_photo_key").isNullOrBlank(),
                            ),
                        )
                    }
                }
            }
        }
    }
}

fun loadPickerPickupById(pickupId: String, pickerId: String): PickerPickupDto? =
    loadPickerPickups(pickerId).firstOrNull { it.id == pickupId }
