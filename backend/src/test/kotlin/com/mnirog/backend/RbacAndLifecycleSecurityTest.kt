package com.mnirog.backend

import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RbacAndLifecycleSecurityTest {
    private fun findUserIdByPhone(phone: String): String {
        return Database.useConnection { conn ->
            conn.prepareStatement("SELECT id FROM users WHERE phone = ?").use { ps ->
                ps.setString(1, phone)
                ps.executeQuery().use { rs ->
                    check(rs.next()) { "Seeded user missing for $phone" }
                    rs.getString("id")
                }
            }
        }
    }

    @Test
    fun `state machine enforces TESTING and role boundaries`() {
        assertTrue(BookingLifecycleService.canTransition("AT_LAB", "TESTING", UserRole.LAB))
        assertTrue(BookingLifecycleService.canTransition("TESTING", "AWAITING_VERIFICATION", UserRole.LAB))
        assertTrue(BookingLifecycleService.canTransition("AWAITING_VERIFICATION", "CORRECTION_REQUIRED", UserRole.PATIENT))
        assertTrue(BookingLifecycleService.canTransition("CORRECTION_REQUIRED", "TESTING", UserRole.LAB))
        assertTrue(BookingLifecycleService.canTransition("DOCTOR_REVIEW", "COMPLETED", UserRole.DOCTOR))
        assertFalse(BookingLifecycleService.canTransition("AT_LAB", "COMPLETED", UserRole.DOCTOR))
        assertFalse(BookingLifecycleService.canTransition("SAMPLE_COLLECTED", "AT_LAB", UserRole.PICKER))
        assertFalse(BookingLifecycleService.canTransition("DOCTOR_REVIEW", "COMPLETED", UserRole.LAB))
    }

    @Test
    fun `rbac policy enforces owner and deactivation rules`() {
        val ownerAdmin = ActiveUser("a1", "+9779800000001", "Owner", UserRole.ADMIN, true, true, "", "")
        val subAdmin = ActiveUser("a2", "+9779800000099", "Sub", UserRole.ADMIN, true, false, "", "")
        assertNull(RbacPolicy.canCreateStaffUser(ownerAdmin, UserRole.ADMIN))
        assertNotNull(RbacPolicy.canCreateStaffUser(subAdmin, UserRole.ADMIN))
        assertNull(RbacPolicy.canCreateStaffUser(subAdmin, UserRole.LAB))
        assertNotNull(RbacPolicy.canToggleUserActive(ownerAdmin, "a1", UserRole.ADMIN, false))
        assertNotNull(RbacPolicy.canToggleUserActive(subAdmin, "a1", UserRole.ADMIN, false))
    }

    @Test
    fun `http endpoints enforce 401 403 and patient staff isolation`() = testApplication {
        application { module() }
        startApplication()

        val patientId = findUserIdByPhone("+9779841000001")
        val pickerId = findUserIdByPhone("+9779800000002")
        val labId = findUserIdByPhone("+9779800000005")

        val patientToken = JwtService.generateAccessToken(patientId, "+9779841000001", "PATIENT")
        val pickerToken = JwtService.generateAccessToken(pickerId, "+9779800000002", "PICKER")
        val labToken = JwtService.generateAccessToken(labId, "+9779800000005", "LAB")

        assertEquals(HttpStatusCode.Unauthorized, client.get("/admin/users").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/bookings").status)

        assertEquals(
            HttpStatusCode.Forbidden,
            client.get("/admin/users") { header(HttpHeaders.Authorization, "Bearer $patientToken") }.status,
        )
        assertEquals(
            HttpStatusCode.Forbidden,
            client.get("/dispatcher/overview") { header(HttpHeaders.Authorization, "Bearer $pickerToken") }.status,
        )
        assertEquals(
            HttpStatusCode.Forbidden,
            client.get("/bookings") { header(HttpHeaders.Authorization, "Bearer $pickerToken") }.status,
        )
        assertEquals(
            HttpStatusCode.OK,
            client.get("/me/session") { header(HttpHeaders.Authorization, "Bearer $labToken") }.status,
        )

        val tempSubAdminId = "u-test-subadmin"
        val tempInactiveId = "u-test-inactive"
        val now = System.currentTimeMillis()
        Database.useConnection { conn ->
            conn.prepareStatement(
                "INSERT INTO users (id, phone, full_name, role, is_active, is_owner, created_at_ms) VALUES (?, ?, 'Sub Admin', 'ADMIN', TRUE, FALSE, ?) ON CONFLICT (id) DO NOTHING",
            ).use { ps ->
                ps.setString(1, tempSubAdminId)
                ps.setString(2, "+9779800099901")
                ps.setLong(3, now)
                ps.executeUpdate()
            }
            conn.prepareStatement(
                "INSERT INTO users (id, phone, full_name, role, is_active, is_owner, created_at_ms) VALUES (?, ?, 'Disabled Lab', 'LAB', FALSE, FALSE, ?) ON CONFLICT (id) DO NOTHING",
            ).use { ps ->
                ps.setString(1, tempInactiveId)
                ps.setString(2, "+9779800099902")
                ps.setLong(3, now)
                ps.executeUpdate()
            }
        }
        try {
            val subToken = JwtService.generateAccessToken(tempSubAdminId, "+9779800099901", "ADMIN")
            val createAdminResp = client.post("/admin/users") {
                header(HttpHeaders.Authorization, "Bearer $subToken")
                contentType(ContentType.Application.Json)
                setBody("""{"phone":"+9779800099903","fullName":"Illegal Admin","role":"ADMIN"}""")
            }
            assertEquals(HttpStatusCode.Forbidden, createAdminResp.status)

            val inactiveAccess = JwtService.generateAccessToken(tempInactiveId, "+9779800099902", "LAB")
            val inactiveResp = client.get("/lab/queue") {
                header(HttpHeaders.Authorization, "Bearer $inactiveAccess")
            }
            assertTrue(inactiveResp.status == HttpStatusCode.Unauthorized || inactiveResp.status == HttpStatusCode.Forbidden)

            val inactiveRefresh = JwtService.generateRefreshToken(tempInactiveId)
            val refreshResp = client.post("/auth/refresh") {
                contentType(ContentType.Application.Json)
                setBody("""{"refreshToken":"$inactiveRefresh"}""")
            }
            assertEquals(HttpStatusCode.Forbidden, refreshResp.status)
            assertTrue(refreshResp.bodyAsText().contains("ACCOUNT_DEACTIVATED"))
        } finally {
            Database.useConnection { conn ->
                conn.prepareStatement("DELETE FROM audit_logs WHERE actor_user_id IN (?, ?) OR target_id IN (?, ?)").use { ps ->
                    ps.setString(1, tempSubAdminId)
                    ps.setString(2, tempInactiveId)
                    ps.setString(3, tempSubAdminId)
                    ps.setString(4, tempInactiveId)
                    ps.executeUpdate()
                }
                conn.prepareStatement("DELETE FROM users WHERE id IN (?, ?)").use { ps ->
                    ps.setString(1, tempSubAdminId)
                    ps.setString(2, tempInactiveId)
                    ps.executeUpdate()
                }
            }
        }
    }

    @Test
    fun `otp send enforces appType and email otp requires auth and valid email`() = testApplication {
        application { module() }
        startApplication()

        val staffOnPatientApp = client.post("/auth/otp/send") {
            contentType(ContentType.Application.Json)
            setBody("""{"phone":"+9779800000005","appType":"PATIENT"}""")
        }
        assertEquals(HttpStatusCode.Forbidden, staffOnPatientApp.status)
        assertTrue(staffOnPatientApp.bodyAsText().contains("STAFF_ACCOUNT"))

        val patientOnStaffApp = client.post("/auth/otp/send") {
            contentType(ContentType.Application.Json)
            setBody("""{"phone":"+9779841000001","appType":"STAFF"}""")
        }
        assertEquals(HttpStatusCode.Forbidden, patientOnStaffApp.status)
        assertTrue(patientOnStaffApp.bodyAsText().contains("STAFF_ACCESS_REQUIRED"))

        val unknownOnStaffApp = client.post("/auth/otp/send") {
            contentType(ContentType.Application.Json)
            setBody("""{"phone":"+9779899999999","appType":"STAFF"}""")
        }
        assertEquals(HttpStatusCode.Forbidden, unknownOnStaffApp.status)

        assertEquals(HttpStatusCode.Unauthorized, client.post("/me/email/otp/send").status)

        val patientId = findUserIdByPhone("+9779841000001")
        val patientToken = JwtService.generateAccessToken(patientId, "+9779841000001", "PATIENT")
        val badEmailResp = client.post("/me/email/otp/send") {
            header(HttpHeaders.Authorization, "Bearer $patientToken")
            contentType(ContentType.Application.Json)
            setBody("""{"email":"not-valid"}""")
        }
        assertEquals(HttpStatusCode.BadRequest, badEmailResp.status)
    }
}
