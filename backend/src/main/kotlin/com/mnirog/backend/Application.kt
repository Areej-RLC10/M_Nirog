package com.mnirog.backend

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.jwt.jwt
import io.ktor.server.auth.principal
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.routing
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import io.ktor.server.routing.delete

fun main() {
    JwtService.validateProductionSecret()
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8085
    embeddedServer(Netty, port = port, host = "0.0.0.0", module = Application::module)
        .start(wait = true)
}

fun Application.module() {
    Database.init()
    ensureNotificationsTable()

    install(CallLogging)
    install(ContentNegotiation) {
        json(Json { ignoreUnknownKeys = true; encodeDefaults = true })
    }
    install(StatusPages) {
        exception<IllegalArgumentException> { call, cause ->
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("BAD_REQUEST", cause.message ?: "Invalid request"))
        }
        exception<Throwable> { call, cause ->
            cause.printStackTrace()
            val detail = if (ServerConfig.enableDevRoutes) {
                cause.message ?: "Unexpected error"
            } else {
                "An unexpected server error occurred."
            }
            call.respond(HttpStatusCode.InternalServerError, ErrorResponse("SERVER_ERROR", detail))
        }
    }
    install(Authentication) {
        jwt("auth-jwt") {
            verifier(JwtService.verifier)
            validate { credential ->
                val userId = credential.payload.subject?.takeIf { it.isNotBlank() } ?: return@validate null
                val activeUser = Database.useConnection { conn ->
                    conn.prepareStatement(
                        "SELECT phone, full_name, role, is_active, is_owner, city, nmc_number FROM users WHERE id = ?",
                    ).use { ps ->
                        ps.setString(1, userId)
                        ps.executeQuery().use { rs ->
                            if (!rs.next()) null else {
                                val role = UserRole.fromString(rs.getString("role")) ?: return@use null
                                ActiveUser(
                                    id = userId,
                                    phone = rs.getString("phone"),
                                    fullName = rs.getString("full_name"),
                                    role = role,
                                    isActive = rs.getBoolean("is_active"),
                                    isOwner = rs.getBoolean("is_owner"),
                                    city = rs.getString("city"),
                                    nmcNumber = rs.getString("nmc_number"),
                                )
                            }
                        }
                    }
                } ?: return@validate null
                if (!activeUser.isActive) return@validate null
                attributes.put(ActiveUserKey, activeUser)
                JWTPrincipal(credential.payload)
            }
        }
    }

    launch(Dispatchers.IO) {
        while (isActive) {
            runCatching { BookingLifecycleService.ensureRollingSlotsIfNeeded() }
                .onFailure { it.printStackTrace() }
            runCatching { expireHeldBookings() }
                .onFailure { it.printStackTrace() }
            runCatching { autoAdvanceExpiredVerifications() }
                .onFailure { it.printStackTrace() }
            runCatching { AuditService.cleanupOldDoorwayPhotos() }
                .onFailure { it.printStackTrace() }
            delay(30_000L)
        }
    }

    routing {
        get("/health") {
            val ok = Database.useConnection { conn ->
                conn.createStatement().use { it.executeQuery("SELECT 1").next() }
            }
            call.respond(mapOf("status" to if (ok) "ok" else "error"))
        }

        post("/auth/otp/send") {
            val req = call.receive<SendOtpRequest>()
            val (status, body) = OtpService.sendOtp(req.phone, req.appType)
            call.respond(status, body)
        }

        post("/auth/otp/verify") {
            val req = call.receive<VerifyOtpRequest>()
            val (status, body) = OtpService.verifyOtp(req.phone, req.code)
            call.respond(status, body)
        }

        registerPublicAuthRefreshRoute()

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

        get("/slots/days") {
            val today = LocalDate.now(ZoneId.of("Asia/Kathmandu"))
            val days = (1..5).map { offset ->
                val iso = today.plusDays(offset.toLong()).toString()
                SlotDayDto(dateIso = iso, label = formatDateLabel(iso))
            }
            call.respond(days)
        }

        get("/slots") {
            val city = (call.request.queryParameters["city"] ?: "KTM").uppercase(Locale.US)
            val dateIso = call.request.queryParameters["date"]
            if (city !in setOf("KTM", "PKR")) {
                call.respond(HttpStatusCode.BadRequest, ErrorResponse("UNSUPPORTED_CITY", "Only Kathmandu (KTM) and Pokhara (PKR) are supported"))
                return@get
            }
            val todayNptIso = LocalDate.now(ZoneId.of("Asia/Kathmandu")).toString()
            val list = Database.useConnection { conn ->
                val sql = if (dateIso.isNullOrBlank()) {
                    "SELECT id, city, date_iso, label, (capacity - booked_count) AS remaining FROM slots WHERE city = ? AND date_iso >= ? ORDER BY date_iso, label"
                } else {
                    "SELECT id, city, date_iso, label, (capacity - booked_count) AS remaining FROM slots WHERE city = ? AND date_iso = ? ORDER BY label"
                }
                conn.prepareStatement(sql).use { ps ->
                    ps.setString(1, city)
                    ps.setString(2, if (dateIso.isNullOrBlank()) todayNptIso else dateIso)

                    ps.executeQuery().use { rs ->
                        buildList {
                            while (rs.next()) {
                                add(
                                    SlotDto(
                                        id = rs.getString("id"),
                                        city = rs.getString("city"),
                                        dateIso = rs.getString("date_iso"),
                                        label = rs.getString("label"),
                                        remaining = rs.getInt("remaining").coerceAtLeast(0),
                                    ),
                                )
                            }
                        }
                    }
                }
            }
            call.respond(list)
        }

        authenticate("auth-jwt") {
            install(PatientBoundaryPlugin)

            get("/me/session") {
                val actor = call.activeUser()
                val consent = Database.useConnection { conn ->
                    conn.prepareStatement("SELECT consent_version FROM users WHERE id = ?").use { ps ->
                        ps.setString(1, actor.id)
                        ps.executeQuery().use { rs -> if (rs.next()) rs.getString("consent_version") else null }
                    }
                }
                call.respond(
                    SessionInfoResponse(
                        userId = actor.id,
                        phone = actor.phone,
                        fullName = actor.fullName,
                        role = actor.role.name,
                        isOwner = actor.isOwner,
                        city = actor.city,
                        nmcNumber = actor.nmcNumber,
                        consentVersion = consent,
                    ),
                )
            }
            post("/auth/consent") {
                val userId = call.principal<JWTPrincipal>()!!.subject!!
                val req = call.receive<ConsentRequest>()
                val now = System.currentTimeMillis()
                Database.useConnection { conn ->
                    conn.prepareStatement(
                        "UPDATE users SET consent_version = ?, consented_at_ms = ? WHERE id = ?",
                    ).use { ps ->
                        ps.setString(1, req.version)
                        ps.setLong(2, now)
                        ps.setString(3, userId)
                        ps.executeUpdate()
                    }
                }
                call.respond(mapOf("saved" to true, "version" to req.version))
            }

            get("/me/profile") {
                val userId = call.principal<JWTPrincipal>()!!.subject!!
                val profile = loadProfile(userId)
                if (profile == null) {
                    call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "User not found"))
                } else {
                    call.respond(profile)
                }
            }

            put("/me/profile") {
                val userId = call.principal<JWTPrincipal>()!!.subject!!
                val req = call.receive<UpdateProfileRequest>()
                val name = req.fullName.trim()
                val email = req.email.trim().lowercase()
                if (name.isBlank()) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("VALIDATION_ERROR", "Full name is required."))
                    return@put
                }
                if (!BookingLifecycleService.isValidEmailOrBlank(email)) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("VALIDATION_ERROR", "Enter a valid email address."))
                    return@put
                }
                Database.useConnection { conn ->
                    val existing = conn.prepareStatement(
                        "SELECT email, email_verified FROM users WHERE id = ?",
                    ).use { ps ->
                        ps.setString(1, userId)
                        ps.executeQuery().use { rs ->
                            if (rs.next()) {
                                rs.getString("email").trim().lowercase() to rs.getBoolean("email_verified")
                            } else {
                                "" to false
                            }
                        }
                    }
                    val keepVerified = email.isNotBlank() && email == existing.first && existing.second
                    conn.prepareStatement(
                        "UPDATE users SET full_name = ?, email = ?, email_verified = ?, dob = ?, gender = ? WHERE id = ?",
                    ).use { ps ->
                        ps.setString(1, name)
                        ps.setString(2, email)
                        ps.setBoolean(3, keepVerified)
                        ps.setString(4, req.dob.trim())
                        ps.setString(5, req.gender.trim())
                        ps.setString(6, userId)
                        ps.executeUpdate()
                    }
                }
                call.respond(loadProfile(userId)!!)
            }

            post("/me/email/otp/send") {
                val userId = call.principal<JWTPrincipal>()!!.subject!!
                val req = call.receive<SendEmailOtpRequest>()
                val (status, body) = EmailOtpService.sendOtp(userId, req.email)
                call.respond(status, body)
            }

            post("/me/email/otp/verify") {
                val userId = call.principal<JWTPrincipal>()!!.subject!!
                val req = call.receive<VerifyEmailOtpRequest>()
                val (status, body) = EmailOtpService.verifyOtp(userId, req.email, req.code)
                call.respond(status, body)
            }


            post("/me/addresses") {
                val userId = call.principal<JWTPrincipal>()!!.subject!!
                val req = call.receive<CreateAddressRequest>()
                val rawCity = req.city.trim()
                val cityCode = when {
                    rawCity.equals("Kathmandu", ignoreCase = true) || rawCity.equals("KTM", ignoreCase = true) -> "KTM"
                    rawCity.equals("Pokhara", ignoreCase = true) || rawCity.equals("PKR", ignoreCase = true) -> "PKR"
                    else -> {
                        call.respond(
                            HttpStatusCode.BadRequest,
                            ErrorResponse("UNSUPPORTED_CITY", "Service is not available in $rawCity yet."),
                        )
                        return@post
                    }
                }
                val street = req.street.trim()
                if (street.isBlank()) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("VALIDATION_ERROR", "Please enter an address."))
                    return@post
                }
                val addressId = UUID.randomUUID().toString()
                val now = System.currentTimeMillis()
                Database.useConnection { conn ->
                    conn.prepareStatement(
                        "INSERT INTO addresses (id, user_id, city, street, landmark, created_at_ms) VALUES (?, ?, ?, ?, ?, ?)",
                    ).use { ps ->
                        ps.setString(1, addressId)
                        ps.setString(2, userId)
                        ps.setString(3, cityCode)
                        ps.setString(4, street)
                        ps.setString(5, req.landmark.trim())
                        ps.setLong(6, now)
                        ps.executeUpdate()
                    }
                }
                call.respond(HttpStatusCode.Created, AddressDto(addressId, cityCode, street, req.landmark.trim()))
            }

            get("/me/records") {
                val userId = call.principal<JWTPrincipal>()!!.subject!!
                val list = Database.useConnection { conn ->
                    conn.prepareStatement(
                        "SELECT id, title, record_type, record_date, file_key, mime_type, created_at_ms FROM health_records WHERE user_id = ? ORDER BY created_at_ms DESC",
                    ).use { ps ->
                        ps.setString(1, userId)
                        ps.executeQuery().use { rs ->
                            buildList {
                                while (rs.next()) {
                                    val id = rs.getString("id")
                                    val fileKey = rs.getString("file_key")
                                    add(
                                        HealthRecordDto(
                                            id = id,
                                            title = rs.getString("title"),
                                            recordType = rs.getString("record_type"),
                                            recordDate = rs.getString("record_date"),
                                            fileUrl = if (fileKey.isNotBlank()) "/me/records/$id/file" else null,
                                            mimeType = rs.getString("mime_type"),
                                            createdAtMs = rs.getLong("created_at_ms"),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
                call.respond(list)
            }

            post("/me/records") {
                val userId = call.principal<JWTPrincipal>()!!.subject!!
                val req = call.receive<CreateHealthRecordRequest>()
                val title = req.title.trim()
                val date = req.recordDate.trim()
                if (title.isBlank() || date.isBlank() || title.length > 200) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("VALIDATION_ERROR", "Valid title and date are required."))
                    return@post
                }
                val recordId = UUID.randomUUID().toString()
                val now = System.currentTimeMillis()
                var fileKey = ""
                if (req.fileBase64.isNotBlank()) {
                    if (req.fileBase64.length > 14_000_000) {
                        call.respond(HttpStatusCode.PayloadTooLarge, ErrorResponse("FILE_TOO_LARGE", "Attachment exceeds 10 MB limit."))
                        return@post
                    }
                    val bytes = try {
                        Base64.getDecoder().decode(req.fileBase64)
                    } catch (_: IllegalArgumentException) {
                        call.respond(HttpStatusCode.BadRequest, ErrorResponse("INVALID_FILE", "Invalid attachment encoding."))
                        return@post
                    }
                    if (bytes.size > 10 * 1024 * 1024) {
                        call.respond(HttpStatusCode.PayloadTooLarge, ErrorResponse("FILE_TOO_LARGE", "Attachment exceeds 10 MB limit."))
                        return@post
                    }
                    val dir = File("uploads/records/$userId").apply { mkdirs() }
                    val ext = when {
                        req.mimeType.contains("pdf", ignoreCase = true) -> "pdf"
                        req.mimeType.contains("png", ignoreCase = true) -> "png"
                        req.mimeType.contains("image", ignoreCase = true) -> "jpg"
                        else -> "bin"
                    }
                    val target = File(dir, "$recordId.$ext")
                    target.writeBytes(bytes)
                    fileKey = target.path
                }
                Database.useConnection { conn ->
                    conn.prepareStatement(
                        """
                        INSERT INTO health_records (id, user_id, title, record_type, record_date, file_key, mime_type, created_at_ms)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        """.trimIndent(),
                    ).use { ps ->
                        ps.setString(1, recordId)
                        ps.setString(2, userId)
                        ps.setString(3, title)
                        ps.setString(4, req.recordType.trim())
                        ps.setString(5, date)
                        ps.setString(6, fileKey)
                        ps.setString(7, req.mimeType.ifBlank { "application/octet-stream" })
                        ps.setLong(8, now)
                        ps.executeUpdate()
                    }
                }
                call.respond(
                    HttpStatusCode.Created,
                    HealthRecordDto(
                        id = recordId,
                        title = title,
                        recordType = req.recordType.trim(),
                        recordDate = date,
                        fileUrl = if (fileKey.isNotBlank()) "/me/records/$recordId/file" else null,
                        mimeType = req.mimeType,
                        createdAtMs = now,
                    ),
                )
            }

            get("/me/records/{id}/file") {
                val userId = call.principal<JWTPrincipal>()!!.subject!!
                val recordId = call.parameters["id"]!!
                val row = Database.useConnection { conn ->
                    conn.prepareStatement(
                        "SELECT title, file_key, mime_type FROM health_records WHERE id = ? AND user_id = ?",
                    ).use { ps ->
                        ps.setString(1, recordId)
                        ps.setString(2, userId)
                        ps.executeQuery().use { rs ->
                            if (!rs.next()) null else Triple(
                                rs.getString("title"),
                                rs.getString("file_key"),
                                rs.getString("mime_type"),
                            )
                        }
                    }
                }
                if (row == null || row.second.isBlank()) {
                    call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "File not found"))
                    return@get
                }
                val rawKey = row.second
                val file = listOf(File(rawKey), File("..", rawKey), File("backend", rawKey)).firstOrNull { it.isFile }
                if (file == null) {
                    call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Record file is no longer available on the server."))
                    return@get
                }
                val contentType = runCatching { ContentType.parse(row.third) }.getOrDefault(ContentType.Application.OctetStream)
                call.response.header(HttpHeaders.ContentDisposition, "inline; filename=\"${file.name}\"")
                call.respondBytes(file.readBytes(), contentType)
            }

            delete("/me/records/{id}") {
                val userId = call.principal<JWTPrincipal>()!!.subject!!
                val recordId = call.parameters["id"]!!
                val deletedFileKey = Database.transaction { conn ->
                    conn.prepareStatement(
                        "DELETE FROM health_records WHERE id = ? AND user_id = ? RETURNING file_key",
                    ).use { ps ->
                        ps.setString(1, recordId)
                        ps.setString(2, userId)
                        ps.executeQuery().use { rs ->
                            if (rs.next()) rs.getString("file_key") else null
                        }
                    }
                }
                if (deletedFileKey == null) {
                    call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Health record not found"))
                    return@delete
                }
                if (deletedFileKey.isNotBlank()) {
                    listOf(File(deletedFileKey), File("..", deletedFileKey), File("backend", deletedFileKey))
                        .firstOrNull { it.isFile }
                        ?.let { f -> runCatching { f.delete() } }
                }
                call.respond(mapOf("deleted" to true))
            }

            registerReportAndBookingDevRoutes()
            registerKhaltiPaymentRoutes()
            registerNotificationRoutes()

            get("/bookings") {
                val userId = call.principal<JWTPrincipal>()!!.subject!!
                call.respond(loadUserBookings(userId))
            }

            get("/bookings/{id}") {
                val userId = call.principal<JWTPrincipal>()!!.subject!!
                val bookingId = call.parameters["id"]!!
                val found = loadBookingDto(bookingId, userId)
                if (found == null) {
                    call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Booking not found"))
                } else {
                    call.respond(found)
                }
            }

            post("/bookings") {
                val userId = call.principal<JWTPrincipal>()!!.subject!!
                val req = call.receive<CreateBookingRequest>()
                val city = req.city.uppercase(Locale.US)
                if (city !in setOf("KTM", "PKR")) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("UNSUPPORTED_CITY", "Only KTM and PKR are supported"))
                    return@post
                }
                if (req.packageId.isBlank() || req.slotId.isBlank() || req.addressLine.isBlank()) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("VALIDATION_ERROR", "Package, time slot, and pickup address are required."))
                    return@post
                }
                val now = System.currentTimeMillis()
                val holdExpiresAt = now + 15 * 60_000L
                val bookingId = UUID.randomUUID().toString()

                val created = Database.transaction { conn ->
                    val pkg = conn.prepareStatement("SELECT name, price_npr, is_active FROM packages WHERE id = ?").use { ps ->
                        ps.setString(1, req.packageId)
                        ps.executeQuery().use { rs ->
                            if (!rs.next()) null else Triple(rs.getString("name"), rs.getInt("price_npr"), rs.getBoolean("is_active"))
                        }
                    } ?: throw IllegalArgumentException("Package not found")
                    if (!pkg.third) throw IllegalArgumentException("Package is currently unavailable")

                    val slot = conn.prepareStatement(
                        "SELECT date_iso, label, capacity, booked_count FROM slots WHERE id = ? FOR UPDATE",
                    ).use { ps ->
                        ps.setString(1, req.slotId)
                        ps.executeQuery().use { rs ->
                            if (!rs.next()) null else Triple(
                                rs.getString("date_iso"),
                                rs.getString("label"),
                                rs.getInt("capacity") - rs.getInt("booked_count"),
                            )
                        }
                    } ?: throw IllegalArgumentException("Slot not found")

                    if (slot.third <= 0) {
                        return@transaction null
                    }

                    conn.prepareStatement("UPDATE slots SET booked_count = booked_count + 1 WHERE id = ?").use { ps ->
                        ps.setString(1, req.slotId)
                        ps.executeUpdate()
                    }

                    conn.prepareStatement(
                        """
                        INSERT INTO bookings (id, user_id, package_id, slot_id, city, address_line, total_npr, status, hold_expires_at_ms, created_at_ms, updated_at_ms)
                        VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING_PAYMENT', ?, ?, ?)
                        """.trimIndent(),
                    ).use { ps ->
                        ps.setString(1, bookingId)
                        ps.setString(2, userId)
                        ps.setString(3, req.packageId)
                        ps.setString(4, req.slotId)
                        ps.setString(5, city)
                        ps.setString(6, req.addressLine.trim())
                        ps.setInt(7, pkg.second)
                        ps.setLong(8, holdExpiresAt)
                        ps.setLong(9, now)
                        ps.setLong(10, now)
                        ps.executeUpdate()
                    }

                    BookingLifecycleService.recordStatusHistory(
                        conn = conn,
                        bookingId = bookingId,
                        fromStatus = null,
                        toStatus = "PENDING_PAYMENT",
                        actorUserId = userId,
                        note = "Slot held for 15 minutes",
                        now = now,
                    )

                    BookingDto(
                        id = bookingId,
                        packageId = req.packageId,
                        packageName = pkg.first,
                        slotId = req.slotId,
                        city = city,
                        dateLabel = formatDateLabel(slot.first),
                        slotLabel = slot.second,
                        addressLine = req.addressLine.trim(),
                        totalNpr = pkg.second,
                        pricePaisa = pkg.second * 100,
                        status = "PENDING_PAYMENT",
                        holdExpiresAtMs = holdExpiresAt,
                        updatedAtMs = now,
                    )
                }

                if (created == null) {
                    call.respond(HttpStatusCode.Conflict, ErrorResponse("SLOT_FULL", "Selected slot is no longer available"))
                } else {
                    call.respond(HttpStatusCode.Created, created)
                }
            }

            post("/bookings/{id}/pay/dev") {
                if (!ServerConfig.enableDevRoutes) {
                    call.respond(HttpStatusCode.NotFound, ErrorResponse("DEV_ROUTES_DISABLED", "Dev routes are disabled"))
                    return@post
                }
                val userId = call.principal<JWTPrincipal>()!!.subject!!
                val bookingId = call.parameters["id"]!!
                val now = System.currentTimeMillis()
                val updated = Database.transaction { conn ->
                    val amountPaisa = conn.prepareStatement(
                        "SELECT total_npr FROM bookings WHERE id = ? AND user_id = ? AND status = 'PENDING_PAYMENT' FOR UPDATE",
                    ).use { ps ->
                        ps.setString(1, bookingId)
                        ps.setString(2, userId)
                        ps.executeQuery().use { rs ->
                            if (!rs.next()) null else rs.getInt("total_npr") * 100
                        }
                    } ?: return@transaction 0

                    conn.prepareStatement(
                        """
                        UPDATE bookings
                        SET status = 'PAID', hold_expires_at_ms = NULL, updated_at_ms = ?
                        WHERE id = ?
                        """.trimIndent(),
                    ).use { ps ->
                        ps.setLong(1, now)
                        ps.setString(2, bookingId)
                        ps.executeUpdate()
                    }

                    conn.prepareStatement(
                        """
                        INSERT INTO payments (id, booking_id, provider, pidx, transaction_id, amount_paisa, status, created_at_ms, verified_at_ms)
                        VALUES (?, ?, 'DEV_KHALTI', ?, ?, ?, 'COMPLETED', ?, ?)
                        """.trimIndent(),
                    ).use { ps ->
                        ps.setString(1, UUID.randomUUID().toString())
                        ps.setString(2, bookingId)
                        ps.setString(3, "dev_${bookingId.take(8)}")
                        ps.setString(4, "devtx_${bookingId.take(8)}")
                        ps.setInt(5, amountPaisa)
                        ps.setLong(6, now)
                        ps.setLong(7, now)
                        ps.executeUpdate()
                    }
                    BookingLifecycleService.recordStatusHistory(
                        conn = conn,
                        bookingId = bookingId,
                        fromStatus = "PENDING_PAYMENT",
                        toStatus = "PAID",
                        actorUserId = userId,
                        note = "Dev payment completed",
                        now = now,
                    )
                    val assigned = BookingLifecycleService.autoAssignPicker(conn, bookingId, userId, now)
                    if (assigned) 2 else 1
                }
                if (updated == 0) {
                    call.respond(HttpStatusCode.Conflict, ErrorResponse("PAYMENT_CONFLICT", "Booking is not awaiting payment"))
                } else {
                    notifyStatusTransition(userId, bookingId, "PAID")
                    if (updated == 2) {
                        notifyStatusTransition(userId, bookingId, "PICKER_ASSIGNED")
                    }
                    call.respond(mapOf("status" to if (updated == 2) "PICKER_ASSIGNED" else "PAID"))
                }
            }


            post("/bookings/{id}/expire") {
                val userId = call.principal<JWTPrincipal>()!!.subject!!
                val bookingId = call.parameters["id"]!!
                val now = System.currentTimeMillis()
                val found = Database.transaction { conn ->
                    val row = conn.prepareStatement(
                        "SELECT status, slot_id FROM bookings WHERE id = ? AND user_id = ? FOR UPDATE",
                    ).use { ps ->
                        ps.setString(1, bookingId)
                        ps.setString(2, userId)
                        ps.executeQuery().use { rs ->
                            if (!rs.next()) null else rs.getString("status") to rs.getString("slot_id")
                        }
                    } ?: return@transaction false

                    if (row.first == "PENDING_PAYMENT") {
                        conn.prepareStatement(
                            "UPDATE bookings SET status = 'EXPIRED', hold_expires_at_ms = NULL, updated_at_ms = ? WHERE id = ?",
                        ).use { ps ->
                            ps.setLong(1, now)
                            ps.setString(2, bookingId)
                            ps.executeUpdate()
                        }
                        conn.prepareStatement(
                            "UPDATE slots SET booked_count = GREATEST(booked_count - 1, 0) WHERE id = ?",
                        ).use { ps ->
                            ps.setString(1, row.second)
                            ps.executeUpdate()
                        }
                    }
                    true
                }

                if (!found) {
                    call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Booking not found"))
                } else {
                    val dto = loadBookingDto(bookingId, userId)
                    if (dto == null) {
                        call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Booking not found"))
                    } else {
                        call.respond(dto)
                    }
                }
            }

            post("/bookings/{id}/reschedule") {
                val userId = call.principal<JWTPrincipal>()!!.subject!!
                val bookingId = call.parameters["id"]!!
                val req = call.receive<RescheduleBookingRequest>()
                val newSlotId = req.slotId.trim()
                if (newSlotId.isBlank()) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("VALIDATION_ERROR", "Target slotId is required"))
                    return@post
                }
                val requestedCity = req.city?.trim()?.takeIf { it.isNotEmpty() }?.uppercase(Locale.US)
                if (requestedCity != null && requestedCity !in setOf("KTM", "PKR")) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("UNSUPPORTED_CITY", "Only KTM and PKR are supported"))
                    return@post
                }
                val now = System.currentTimeMillis()
                val outcome = Database.transaction { conn ->
                    val current = conn.prepareStatement(
                        """
                        SELECT b.status, b.slot_id, b.city, b.address_line, pk.status AS pickup_status
                        FROM bookings b
                        LEFT JOIN pickups pk ON pk.booking_id = b.id
                        WHERE b.id = ? AND b.user_id = ?
                        FOR UPDATE OF b
                        """.trimIndent(),
                    ).use { ps ->
                        ps.setString(1, bookingId)
                        ps.setString(2, userId)
                        ps.executeQuery().use { rs ->
                            if (!rs.next()) null else listOf(
                                rs.getString("status"),
                                rs.getString("slot_id"),
                                rs.getString("city"),
                                rs.getString("address_line"),
                                rs.getString("pickup_status"),
                            )
                        }
                    } ?: return@transaction "NOT_FOUND"

                    val currentStatus = current[0]!!
                    val oldSlotId = current[1]!!
                    val currentCity = current[2]!!
                    val currentAddress = current[3]!!
                    val pickupStatus = current[4]

                    if (!BookingLifecycleService.canRescheduleBooking(currentStatus, pickupStatus)) {
                        return@transaction "RESCHEDULE_NOT_ALLOWED"
                    }

                    val targetSlot = conn.prepareStatement(
                        "SELECT id, city, capacity, booked_count FROM slots WHERE id = ? FOR UPDATE",
                    ).use { ps ->
                        ps.setString(1, newSlotId)
                        ps.executeQuery().use { rs ->
                            if (!rs.next()) null else Triple(
                                rs.getString("city"),
                                rs.getInt("capacity"),
                                rs.getInt("booked_count"),
                            )
                        }
                    } ?: return@transaction "SLOT_NOT_FOUND"

                    val resolvedCity = requestedCity ?: targetSlot.first
                    if (targetSlot.first != resolvedCity) {
                        return@transaction "SLOT_CITY_MISMATCH"
                    }
                    if (newSlotId != oldSlotId && targetSlot.third >= targetSlot.second) {
                        return@transaction "SLOT_FULL"
                    }

                    val resolvedAddress = req.addressLine?.trim()?.takeIf { it.isNotEmpty() } ?: currentAddress

                    if (newSlotId != oldSlotId) {
                        conn.prepareStatement(
                            "UPDATE slots SET booked_count = GREATEST(booked_count - 1, 0) WHERE id = ?",
                        ).use { ps ->
                            ps.setString(1, oldSlotId)
                            ps.executeUpdate()
                        }
                        conn.prepareStatement(
                            "UPDATE slots SET booked_count = booked_count + 1 WHERE id = ?",
                        ).use { ps ->
                            ps.setString(1, newSlotId)
                            ps.executeUpdate()
                        }
                    }

                    if (currentStatus == "RECOLLECTION_REQUIRED") {
                        val resetPickupCount = if (pickupStatus != null) {
                            conn.prepareStatement(
                                """
                                UPDATE pickups
                                SET status = 'ASSIGNED', arrived_at_ms = NULL, sample_barcode = NULL, updated_at_ms = ?
                                WHERE booking_id = ?
                                """.trimIndent(),
                            ).use { ps ->
                                ps.setLong(1, now)
                                ps.setString(2, bookingId)
                                ps.executeUpdate()
                            }
                        } else {
                            0
                        }
                        val nextStatus = if (resetPickupCount > 0) "PICKER_ASSIGNED" else "PAID"
                        conn.prepareStatement(
                            """
                            UPDATE bookings
                            SET slot_id = ?, city = ?, address_line = ?, status = ?, recollection_reason = NULL, updated_at_ms = ?
                            WHERE id = ?
                            """.trimIndent(),
                        ).use { ps ->
                            ps.setString(1, newSlotId)
                            ps.setString(2, resolvedCity)
                            ps.setString(3, resolvedAddress)
                            ps.setString(4, nextStatus)
                            ps.setLong(5, now)
                            ps.setString(6, bookingId)
                            ps.executeUpdate()
                        }
                        BookingLifecycleService.recordStatusHistory(
                            conn = conn,
                            bookingId = bookingId,
                            fromStatus = currentStatus,
                            toStatus = nextStatus,
                            actorUserId = userId,
                            note = "Patient rescheduled recollection to $newSlotId",
                            now = now,
                        )
                        if (nextStatus == "PAID") {
                            BookingLifecycleService.autoAssignPicker(conn, bookingId, userId, now)
                        }
                    } else {
                        conn.prepareStatement(
                            """
                            UPDATE bookings
                            SET slot_id = ?, city = ?, address_line = ?, updated_at_ms = ?
                            WHERE id = ?
                            """.trimIndent(),
                        ).use { ps ->
                            ps.setString(1, newSlotId)
                            ps.setString(2, resolvedCity)
                            ps.setString(3, resolvedAddress)
                            ps.setLong(4, now)
                            ps.setString(5, bookingId)
                            ps.executeUpdate()
                        }
                        BookingLifecycleService.recordStatusHistory(
                            conn = conn,
                            bookingId = bookingId,
                            fromStatus = currentStatus,
                            toStatus = currentStatus,
                            actorUserId = userId,
                            note = "Rescheduled pickup slot to $newSlotId",
                            now = now,
                        )
                    }
                    "OK"
                }

                when (outcome) {
                    "NOT_FOUND" -> call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Booking not found"))
                    "SLOT_NOT_FOUND" -> call.respond(HttpStatusCode.BadRequest, ErrorResponse("SLOT_NOT_FOUND", "Selected time slot does not exist"))
                    "SLOT_CITY_MISMATCH" -> call.respond(HttpStatusCode.BadRequest, ErrorResponse("SLOT_CITY_MISMATCH", "Selected slot belongs to a different city"))
                    "SLOT_FULL" -> call.respond(HttpStatusCode.Conflict, ErrorResponse("SLOT_FULL", "Selected slot is no longer available"))
                    "RESCHEDULE_NOT_ALLOWED" -> call.respond(HttpStatusCode.Conflict, ErrorResponse("RESCHEDULE_NOT_ALLOWED", "Cannot reschedule after sample collector has arrived"))
                    else -> {
                        val dto = loadBookingDto(bookingId, userId)
                        if (dto == null) {
                            call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Booking not found"))
                        } else {
                            notifyUser(
                                userId,
                                bookingId,
                                "Pickup rescheduled",
                                "Your home sample pickup is now set for ${dto.dateLabel} (${dto.slotLabel}).",
                                "BOOKING",
                            )
                            call.respond(dto)
                        }
                    }
                }
            }

            post("/bookings/{id}/cancel") {
                val userId = call.principal<JWTPrincipal>()!!.subject!!
                val bookingId = call.parameters["id"]!!
                val now = System.currentTimeMillis()
                val result = Database.transaction { conn ->
                    val row = conn.prepareStatement(
                        """
                        SELECT b.status, b.slot_id, pk.status AS pickup_status
                        FROM bookings b
                        LEFT JOIN pickups pk ON pk.booking_id = b.id
                        WHERE b.id = ? AND b.user_id = ?
                        FOR UPDATE OF b
                        """.trimIndent(),
                    ).use { ps ->
                        ps.setString(1, bookingId)
                        ps.setString(2, userId)
                        ps.executeQuery().use { rs ->
                            if (!rs.next()) null else Triple(
                                rs.getString("status"),
                                rs.getString("slot_id"),
                                rs.getString("pickup_status"),
                            )
                        }
                    } ?: return@transaction "NOT_FOUND"

                    if (!BookingLifecycleService.canCancelBooking(row.first, row.third)) {
                        return@transaction "CANCEL_NOT_ALLOWED"
                    }

                    conn.prepareStatement(
                        "UPDATE bookings SET status = 'CANCELLED', hold_expires_at_ms = NULL, updated_at_ms = ? WHERE id = ?",
                    ).use { ps ->
                        ps.setLong(1, now)
                        ps.setString(2, bookingId)
                        ps.executeUpdate()
                    }
                    if (row.third == "ASSIGNED") {
                        conn.prepareStatement(
                            "UPDATE pickups SET status = 'CANCELLED', updated_at_ms = ? WHERE booking_id = ? AND status = 'ASSIGNED'",
                        ).use { ps ->
                            ps.setLong(1, now)
                            ps.setString(2, bookingId)
                            ps.executeUpdate()
                        }
                    }
                    conn.prepareStatement(
                        "UPDATE slots SET booked_count = GREATEST(booked_count - 1, 0) WHERE id = ?",
                    ).use { ps ->
                        ps.setString(1, row.second)
                        ps.executeUpdate()
                    }

                    val refundedCount = conn.prepareStatement(
                        """
                        UPDATE payments
                        SET status = 'REFUND_REQUESTED',
                            refund_reason = 'Cancelled by patient',
                            refunded_at_ms = ?
                        WHERE booking_id = ? AND status = 'COMPLETED'
                        """.trimIndent(),
                    ).use { ps ->
                        ps.setLong(1, now)
                        ps.setString(2, bookingId)
                        ps.executeUpdate()
                    }

                    BookingLifecycleService.recordStatusHistory(
                        conn = conn,
                        bookingId = bookingId,
                        fromStatus = row.first,
                        toStatus = "CANCELLED",
                        actorUserId = userId,
                        note = if (refundedCount > 0) "Cancelled by patient; refund requested" else "Cancelled by patient",
                        now = now,
                    )

                    if (refundedCount > 0) "OK_REFUND" else "OK"
                }

                when (result) {
                    "NOT_FOUND" -> call.respond(HttpStatusCode.NotFound, ErrorResponse("NOT_FOUND", "Booking not found"))
                    "CANCEL_NOT_ALLOWED" -> call.respond(HttpStatusCode.Conflict, ErrorResponse("CANCEL_NOT_ALLOWED", "Cannot cancel after sample pickup has arrived or collected"))
                    "OK_REFUND" -> {
                        notifyStatusTransition(
                            userId,
                            bookingId,
                            "CANCELLED",
                            reason = "Your booking was cancelled and your refund has been initiated.",
                        )
                        call.respond(CancelBookingResponse(status = "CANCELLED", refundInitiated = true))
                    }
                    else -> {
                        notifyStatusTransition(userId, bookingId, "CANCELLED")
                        call.respond(CancelBookingResponse(status = "CANCELLED", refundInitiated = false))
                    }
                }
            }


            protectedRoute("/picker", UserRole.PICKER, UserRole.ADMIN) {
                registerPickerRoutes()
            }
            protectedRoute("/dispatcher", UserRole.DISPATCHER, UserRole.ADMIN) {
                registerDispatcherRoutes()
            }
            protectedRoute("/lab", UserRole.LAB, UserRole.ADMIN) {
                registerLabRoutes()
            }
            protectedRoute("/doctor", UserRole.DOCTOR, UserRole.ADMIN) {
                registerDoctorRoutes()
            }
            protectedRoute("/admin", UserRole.ADMIN) {
                registerAdminRoutes()
            }
        }
    }
}

private fun loadProfile(userId: String): ProfileDto? {
    return Database.useConnection { conn ->
        var fullName = ""
        var email = ""
        var emailVerified = false
        var dob = ""
        var gender = ""
        val found = conn.prepareStatement(
            "SELECT full_name, email, email_verified, dob, gender FROM users WHERE id = ?",
        ).use { ps ->
            ps.setString(1, userId)
            ps.executeQuery().use { rs ->
                if (!rs.next()) {
                    false
                } else {
                    fullName = rs.getString("full_name")
                    email = rs.getString("email")
                    emailVerified = rs.getBoolean("email_verified")
                    dob = rs.getString("dob")
                    gender = rs.getString("gender")
                    true
                }
            }
        }
        if (!found) return@useConnection null

        val addresses = conn.prepareStatement(
            "SELECT id, city, street, landmark FROM addresses WHERE user_id = ? ORDER BY created_at_ms ASC",
        ).use { ps ->
            ps.setString(1, userId)
            ps.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(
                            AddressDto(
                                id = rs.getString("id"),
                                city = rs.getString("city"),
                                street = rs.getString("street"),
                                landmark = rs.getString("landmark"),
                            ),
                        )
                    }
                }
            }
        }

        ProfileDto(
            fullName = fullName,
            email = email,
            emailVerified = emailVerified,
            dob = dob,
            gender = gender,
            addresses = addresses,
        )
    }
}


private fun expireHeldBookings(): Int {
    val now = System.currentTimeMillis()
    val expiredRows = Database.transaction { conn ->
        val rows = mutableListOf<Triple<String, String, String>>()
        conn.prepareStatement(
            """
            UPDATE bookings
            SET status = 'EXPIRED', hold_expires_at_ms = NULL, updated_at_ms = ?
            WHERE status = 'PENDING_PAYMENT' AND hold_expires_at_ms IS NOT NULL AND hold_expires_at_ms < ?
            RETURNING id, user_id, slot_id
            """.trimIndent(),
        ).use { ps ->
            ps.setLong(1, now)
            ps.setLong(2, now)
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    rows.add(Triple(rs.getString("id"), rs.getString("user_id"), rs.getString("slot_id")))
                }
            }
        }
        if (rows.isNotEmpty()) {
            conn.prepareStatement(
                "UPDATE slots SET booked_count = GREATEST(booked_count - 1, 0) WHERE id = ?",
            ).use { ps ->
                rows.forEach { (_, _, slotId) ->
                    ps.setString(1, slotId)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
        }
            rows.forEach { (bookingId, _, _) ->
                BookingLifecycleService.recordStatusHistory(
                    conn = conn,
                    bookingId = bookingId,
                    fromStatus = "PENDING_PAYMENT",
                    toStatus = "EXPIRED",
                    note = "15-minute payment hold expired",
                    now = now,
                )
            }

        rows
    }
    expiredRows.forEach { (bookingId, userId, _) ->
        notifyStatusTransition(userId, bookingId, "EXPIRED")
    }
    return expiredRows.size
}

fun formatDateLabel(dateIso: String): String {
    return runCatching {
        LocalDate.parse(dateIso).format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH))
    }.getOrDefault(dateIso)
}
