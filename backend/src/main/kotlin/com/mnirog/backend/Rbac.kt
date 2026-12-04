package com.mnirog.backend

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.createRouteScopedPlugin
import io.ktor.server.application.install
import io.ktor.server.auth.AuthenticationChecked
import io.ktor.server.request.path
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.route
import io.ktor.util.AttributeKey
import java.io.File
import java.sql.Connection
import java.util.UUID

enum class UserRole {
    PATIENT,
    PICKER,
    DISPATCHER,
    LAB,
    DOCTOR,
    ADMIN,
    ;

    companion object {
        fun fromString(raw: String?): UserRole? =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
    }
}

data class ActiveUser(
    val id: String,
    val phone: String,
    val fullName: String,
    val role: UserRole,
    val isActive: Boolean,
    val isOwner: Boolean,
    val city: String,
    val nmcNumber: String,
)

val ActiveUserKey = AttributeKey<ActiveUser>("mnirog-active-user")

fun ApplicationCall.activeUser(): ActiveUser = attributes[ActiveUserKey]

class RolePluginConfig {
    var allowedRoles: Set<UserRole> = emptySet()
}

val RequireRolePlugin = createRouteScopedPlugin(
    name = "RequireRolePlugin",
    createConfiguration = ::RolePluginConfig,
) {
    val allowed = pluginConfig.allowedRoles
    on(AuthenticationChecked) { call ->
        val user = call.attributes.getOrNull(ActiveUserKey)
        if (user == null) {
            call.respond(HttpStatusCode.Unauthorized, ErrorResponse("UNAUTHORIZED", "Authentication required."))
            return@on
        }
        if (!user.isActive) {
            call.respond(HttpStatusCode.Forbidden, ErrorResponse("ACCOUNT_DEACTIVATED", "Your account has been deactivated."))
            return@on
        }
        if (user.role !in allowed) {
            call.respond(HttpStatusCode.Forbidden, ErrorResponse("FORBIDDEN", "You do not have permission for this action."))
            return@on
        }
    }
}

val PatientBoundaryPlugin = createRouteScopedPlugin("PatientBoundaryPlugin") {
    on(AuthenticationChecked) { call ->
        val path = call.request.path()
        val isPatientPath = path == "/bookings" ||
            path.startsWith("/bookings/") ||
            path.startsWith("/me/profile") ||
            path.startsWith("/me/addresses") ||
            path.startsWith("/me/records")
        if (isPatientPath) {
            val user = call.attributes.getOrNull(ActiveUserKey)
            if (user == null) {
                call.respond(HttpStatusCode.Unauthorized, ErrorResponse("UNAUTHORIZED", "Authentication required."))
                return@on
            }
            if (!user.isActive) {
                call.respond(HttpStatusCode.Forbidden, ErrorResponse("ACCOUNT_DEACTIVATED", "Your account has been deactivated."))
                return@on
            }
            if (user.role != UserRole.PATIENT) {
                call.respond(HttpStatusCode.Forbidden, ErrorResponse("FORBIDDEN", "Patient account required."))
                return@on
            }
        }
    }
}

fun Route.protectedRoute(path: String, vararg roles: UserRole, block: Route.() -> Unit) {
    route(path) {
        install(RequireRolePlugin) {
            allowedRoles = roles.toSet()
        }
        block()
    }
}

object RbacPolicy {
    fun canCreateStaffUser(actor: ActiveUser, targetRole: UserRole): String? {
        if (actor.role != UserRole.ADMIN) return "Admin access required."
        if (targetRole == UserRole.PATIENT) return "Patients sign up via OTP login."
        if (targetRole == UserRole.ADMIN && !actor.isOwner) {
            return "Only an owner account can create admin users."
        }
        return null
    }

    fun canEditStaffUser(
        actor: ActiveUser,
        currentRole: UserRole,
        targetIsOwner: Boolean,
        nextRole: UserRole,
    ): String? {
        if (actor.role != UserRole.ADMIN) return "Admin access required."
        if (currentRole == UserRole.PATIENT) return "Patient accounts cannot be edited here."
        if (nextRole == UserRole.PATIENT) return "Cannot convert staff account to patient."
        if (targetIsOwner && nextRole != UserRole.ADMIN) return "Owner account role cannot be changed."
        if ((currentRole == UserRole.ADMIN || nextRole == UserRole.ADMIN) && !actor.isOwner) {
            return "Only an owner account can modify admin accounts or assign admin role."
        }
        return null
    }

    fun canToggleUserActive(
        actor: ActiveUser,
        targetUserId: String,
        targetRole: UserRole,
        nextActive: Boolean,
    ): String? {
        if (actor.role != UserRole.ADMIN) return "Admin access required."
        if (actor.id == targetUserId && !nextActive) {
            return "You cannot deactivate your own account."
        }
        if (targetRole == UserRole.ADMIN && !actor.isOwner) {
            return "Only an owner account can modify admin accounts."
        }
        return null
    }

    fun canAccessCity(actor: ActiveUser, bookingCity: String): Boolean {
        if (actor.role == UserRole.ADMIN) return true
        if (actor.city.isBlank()) return true
        return actor.city.equals(bookingCity, ignoreCase = true)
    }
}

object AuditService {
    fun log(
        conn: Connection,
        actor: ActiveUser?,
        action: String,
        targetType: String,
        targetId: String,
        reason: String = "",
        metadataJson: String = "{}",
        now: Long = System.currentTimeMillis(),
    ) {
        conn.prepareStatement(
            """
            INSERT INTO audit_logs (id, actor_user_id, actor_role, action, target_type, target_id, reason, metadata_json, created_at_ms)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
        ).use { ps ->
            ps.setString(1, UUID.randomUUID().toString())
            if (actor != null) ps.setString(2, actor.id) else ps.setNull(2, java.sql.Types.VARCHAR)
            ps.setString(3, actor?.role?.name ?: "SYSTEM")
            ps.setString(4, action)
            ps.setString(5, targetType)
            ps.setString(6, targetId)
            ps.setString(7, reason.trim())
            ps.setString(8, metadataJson)
            ps.setLong(9, now)
            ps.executeUpdate()
        }
    }

    fun resolvePrivateFile(rawKey: String?): File? {
        val clean = rawKey?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return listOf(File(clean), File("..", clean), File("backend", clean))
            .firstOrNull { it.isFile && it.canRead() }
    }

    fun cleanupOldDoorwayPhotos(retentionDays: Long = 30L): Int {
        val cutoff = System.currentTimeMillis() - retentionDays * 86_400_000L
        val keys = Database.transaction { conn ->
            conn.prepareStatement(
                """
                UPDATE pickups pk
                SET doorway_photo_key = NULL
                FROM bookings b
                WHERE pk.booking_id = b.id
                  AND pk.doorway_photo_key IS NOT NULL
                  AND pk.doorway_photo_key <> ''
                  AND b.status IN ('COMPLETED', 'CANCELLED', 'EXPIRED')
                  AND b.updated_at_ms < ?
                RETURNING pk.doorway_photo_key
                """.trimIndent(),
            ).use { ps ->
                ps.setLong(1, cutoff)
                ps.executeQuery().use { rs ->
                    buildList { while (rs.next()) add(rs.getString(1)) }
                }
            }
        }
        var deleted = 0
        keys.forEach { key ->
            resolvePrivateFile(key)?.let { f ->
                if (runCatching { f.delete() }.getOrDefault(false)) deleted++
            }
        }
        return deleted
    }
}
