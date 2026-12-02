package com.mnirog.backend

import com.auth0.jwt.JWT
import com.auth0.jwt.JWTVerifier
import com.auth0.jwt.algorithms.Algorithm
import java.util.Date

object JwtService {
    private const val DEFAULT_DEV_SECRET = "mnirog-dev-secret-change-in-production"
    private val secret = ServerConfig.env("JWT_SECRET") ?: DEFAULT_DEV_SECRET

    fun validateProductionSecret(
        rawSecret: String? = ServerConfig.env("JWT_SECRET"),
        enableDevRoutes: Boolean = ServerConfig.enableDevRoutes,
    ) {
        if (!enableDevRoutes && (rawSecret.isNullOrBlank() || rawSecret == DEFAULT_DEV_SECRET || rawSecret.length < 32)) {
            throw IllegalStateException("JWT_SECRET must be set (min 32 chars) when ENABLE_DEV_ROUTES is false.")
        }
    }
    private const val ISSUER = "mnirog-api"
    private const val AUDIENCE = "mnirog-clients"
    private val algorithm = Algorithm.HMAC256(secret)

    val verifier: JWTVerifier = JWT
        .require(algorithm)
        .withIssuer(ISSUER)
        .withAudience(AUDIENCE)
        .build()

    fun generateAccessToken(userId: String, phone: String, role: String): String {
        val now = System.currentTimeMillis()
        return JWT.create()
            .withIssuer(ISSUER)
            .withAudience(AUDIENCE)
            .withSubject(userId)
            .withClaim("phone", phone)
            .withClaim("role", role)
            .withIssuedAt(Date(now))
            .withExpiresAt(Date(now + 3_600_000L))
            .sign(algorithm)
    }

    fun generateRefreshToken(userId: String): String {
        val now = System.currentTimeMillis()
        return JWT.create()
            .withIssuer(ISSUER)
            .withAudience(AUDIENCE)
            .withSubject(userId)
            .withClaim("type", "refresh")
            .withIssuedAt(Date(now))
            .withExpiresAt(Date(now + 30L * 86_400_000L))
            .sign(algorithm)
    }
}
