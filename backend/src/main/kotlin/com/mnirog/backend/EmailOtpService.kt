package com.mnirog.backend

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

object EmailOtpService {
    private val emailHttp = HttpClient(CIO)

    fun normalizeEmail(raw: String): String = raw.trim().lowercase()

    fun isValidNonBlankEmail(raw: String): Boolean {
        val email = normalizeEmail(raw)
        return email.isNotBlank() && BookingLifecycleService.isValidEmailOrBlank(email)
    }

    fun hashEmailOtp(userId: String, email: String, code: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${userId.trim()}:${normalizeEmail(email)}:${code.trim()}".toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifyEmailOtpHash(userId: String, email: String, rawCode: String, expectedHex: String): Boolean {
        val actual = hashEmailOtp(userId, email, rawCode).toByteArray(StandardCharsets.UTF_8)
        val expected = expectedHex.toByteArray(StandardCharsets.UTF_8)
        return MessageDigest.isEqual(actual, expected)
    }

    suspend fun sendOtp(userId: String, rawEmail: String): Pair<HttpStatusCode, Any> {
        val email = normalizeEmail(rawEmail)
        if (!isValidNonBlankEmail(email)) {
            return HttpStatusCode.BadRequest to ErrorResponse("INVALID_EMAIL", "Enter a valid email address.")
        }
        val now = System.currentTimeMillis()
        val existing = Database.useConnection { conn -> loadState(conn, userId) }
        val eligibility = OtpService.evaluateSendEligibility(existing, now)
        if (eligibility is OtpSendEligibility.Blocked) {
            return eligibility.status to eligibility.error
        }
        val allowed = eligibility as OtpSendEligibility.Allowed

        val code = OtpService.generateCode()
        val dispatchResult = dispatchEmail(email, code)
        if (dispatchResult is SmsDispatchResult.Error) {
            return dispatchResult.status to dispatchResult.error
        }

        val sentResult = dispatchResult as SmsDispatchResult.Sent
        val hashed = hashEmailOtp(userId, email, code)
        val expiresAt = now + ServerConfig.OTP_TTL_MS

        Database.useConnection { conn ->
            conn.prepareStatement(
                """
                INSERT INTO email_otp_codes (user_id, email, code, expires_at_ms, attempts, send_count, window_start_ms, last_sent_at_ms, locked_until_ms)
                VALUES (?, ?, ?, ?, 0, ?, ?, ?, 0)
                ON CONFLICT (user_id) DO UPDATE SET
                    email = EXCLUDED.email,
                    code = EXCLUDED.code,
                    expires_at_ms = EXCLUDED.expires_at_ms,
                    attempts = 0,
                    send_count = EXCLUDED.send_count,
                    window_start_ms = EXCLUDED.window_start_ms,
                    last_sent_at_ms = EXCLUDED.last_sent_at_ms,
                    locked_until_ms = 0
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, userId)
                ps.setString(2, email)
                ps.setString(3, hashed)
                ps.setLong(4, expiresAt)
                ps.setInt(5, allowed.nextSendCount)
                ps.setLong(6, allowed.nextWindowStartMs)
                ps.setLong(7, now)
                ps.executeUpdate()
            }
        }

        return HttpStatusCode.OK to SendEmailOtpResponse(
            sent = true,
            email = email,
            devOtp = sentResult.devOtp,
        )
    }

    fun verifyOtp(
        userId: String,
        rawEmail: String,
        rawCode: String,
    ): Pair<HttpStatusCode, Any> {
        val email = normalizeEmail(rawEmail)
        val trimmedCode = rawCode.trim()
        if (!isValidNonBlankEmail(email) || trimmedCode.length != 6 || trimmedCode.any { !it.isDigit() }) {
            return HttpStatusCode.BadRequest to ErrorResponse("INVALID_INPUT", "Valid email address and 6-digit code are required.")
        }
        val now = System.currentTimeMillis()

        return Database.transaction { conn ->
            val existingRow = loadEmailAndState(conn, userId, forUpdate = true)
            val state = existingRow?.second
            val emailMatches = existingRow != null && existingRow.first == email
            val matched = emailMatches && state != null && verifyEmailOtpHash(userId, email, trimmedCode, state.codeHash)

            when (val eval = OtpService.evaluateVerifyAttempt(state, matched, now)) {
                is OtpVerifyEvaluation.Failed -> {
                    if (eval.nextAttempts != null) {
                        conn.prepareStatement(
                            """
                            UPDATE email_otp_codes
                            SET attempts = ?, locked_until_ms = COALESCE(?, locked_until_ms)
                            WHERE user_id = ?
                            """.trimIndent(),
                        ).use { ps ->
                            ps.setInt(1, eval.nextAttempts)
                            if (eval.nextLockedUntilMs == null) {
                                ps.setNull(2, java.sql.Types.BIGINT)
                            } else {
                                ps.setLong(2, eval.nextLockedUntilMs)
                            }
                            ps.setString(3, userId)
                            ps.executeUpdate()
                        }
                    }
                    eval.status to eval.error
                }

                OtpVerifyEvaluation.Verified -> {
                    conn.prepareStatement("DELETE FROM email_otp_codes WHERE user_id = ?").use { ps ->
                        ps.setString(1, userId)
                        ps.executeUpdate()
                    }
                    conn.prepareStatement("UPDATE users SET email = ?, email_verified = TRUE WHERE id = ?").use { ps ->
                        ps.setString(1, email)
                        ps.setString(2, userId)
                        ps.executeUpdate()
                    }
                    HttpStatusCode.OK to (loadUserProfile(conn, userId)
                        ?: ErrorResponse("NOT_FOUND", "User not found"))
                }
            }
        }
    }

    private suspend fun dispatchEmail(email: String, code: String): SmsDispatchResult {
        val resendKey = ServerConfig.resendApiKey
        return when {
            resendKey != null -> sendViaResend(resendKey, ServerConfig.emailFrom, email, code)
            ServerConfig.enableDevRoutes -> {
                println("[DEV EMAIL OTP] $email -> $code")
                SmsDispatchResult.Sent(devOtp = code)
            }
            else -> SmsDispatchResult.Error(
                HttpStatusCode.ServiceUnavailable,
                ErrorResponse(
                    "EMAIL_NOT_CONFIGURED",
                    "Email OTP provider is not configured. Set RESEND_API_KEY.",
                ),
            )
        }
    }

    private suspend fun sendViaResend(
        apiKey: String,
        from: String,
        toEmail: String,
        code: String,
    ): SmsDispatchResult {
        return runCatching {
            val payload = buildJsonObject {
                put("from", from)
                put("to", buildJsonArray { add(toEmail) })
                put("subject", "Your M-Nirog email verification code")
                put(
                    "text",
                    "Your M-Nirog email verification code is $code. It is valid for 5 minutes. Do not share this code.",
                )
            }
            val resp = emailHttp.post(ServerConfig.resendUrl) {
                header(HttpHeaders.Authorization, "Bearer $apiKey")
                contentType(ContentType.Application.Json)
                setBody(payload.toString())
            }
            if (resp.status.isSuccess()) {
                SmsDispatchResult.Sent(devOtp = null)
            } else {
                System.err.println("Resend email failed (${resp.status.value}): ${resp.bodyAsText()}")
                SmsDispatchResult.Error(
                    HttpStatusCode.BadGateway,
                    ErrorResponse("EMAIL_DELIVERY_FAILED", "Could not send verification email."),
                )
            }
        }.getOrElse { ex ->
            ex.printStackTrace()
            SmsDispatchResult.Error(
                HttpStatusCode.BadGateway,
                ErrorResponse("EMAIL_DELIVERY_FAILED", "Could not reach email provider."),
            )
        }
    }

    private fun loadState(conn: java.sql.Connection, userId: String): OtpRecordState? =
        loadEmailAndState(conn, userId, forUpdate = false)?.second

    private fun loadEmailAndState(
        conn: java.sql.Connection,
        userId: String,
        forUpdate: Boolean,
    ): Pair<String, OtpRecordState>? {
        val lockClause = if (forUpdate) " FOR UPDATE" else ""
        return conn.prepareStatement(
            """
            SELECT email, code, expires_at_ms, attempts, send_count, window_start_ms, last_sent_at_ms, locked_until_ms
            FROM email_otp_codes
            WHERE user_id = ?$lockClause
            """.trimIndent(),
        ).use { ps ->
            ps.setString(1, userId)
            ps.executeQuery().use { rs ->
                if (!rs.next()) {
                    null
                } else {
                    normalizeEmail(rs.getString("email")) to OtpRecordState(
                        codeHash = rs.getString("code"),
                        expiresAtMs = rs.getLong("expires_at_ms"),
                        attempts = rs.getInt("attempts"),
                        sendCount = rs.getInt("send_count"),
                        windowStartMs = rs.getLong("window_start_ms"),
                        lastSentAtMs = rs.getLong("last_sent_at_ms"),
                        lockedUntilMs = rs.getLong("locked_until_ms"),
                    )
                }
            }
        }
    }

    private fun loadUserProfile(conn: java.sql.Connection, userId: String): ProfileDto? {
        val user = conn.prepareStatement(
            "SELECT full_name, email, email_verified, dob, gender FROM users WHERE id = ?",
        ).use { ps ->
            ps.setString(1, userId)
            ps.executeQuery().use { rs ->
                if (!rs.next()) {
                    null
                } else {
                    Triple(
                        rs.getString("full_name"),
                        rs.getString("email") to rs.getBoolean("email_verified"),
                        rs.getString("dob") to rs.getString("gender"),
                    )
                }
            }
        } ?: return null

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

        return ProfileDto(
            fullName = user.first,
            email = user.second.first,
            emailVerified = user.second.second,
            dob = user.third.first,
            gender = user.third.second,
            addresses = addresses,
        )
    }
}
