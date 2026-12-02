package com.mnirog.backend

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ServerConfigEnvTest {
    @Test
    fun `parseDotEnv handles quotes exports and comments`() {
        val parsed = ServerConfig.parseDotEnv(
            """
            # comment line
            KHALTI_SECRET_KEY="live_secret_123"
            export SPARROW_SMS_TOKEN='tok-456'
            SPARROW_SMS_FROM=TheAlert
            EMPTY_VAR=
            """.trimIndent(),
        )
        assertEquals("live_secret_123", parsed["KHALTI_SECRET_KEY"])
        assertEquals("tok-456", parsed["SPARROW_SMS_TOKEN"])
        assertEquals("TheAlert", parsed["SPARROW_SMS_FROM"])
        assertNull(parsed["EMPTY_VAR"])
    }

    @Test
    fun `system environment overrides dotenv values`() {
        val dot = mapOf("KHALTI_SECRET_KEY" to "from-dotenv", "SPARROW_SMS_TOKEN" to "tok-dotenv")
        val sys = mapOf("KHALTI_SECRET_KEY" to "from-shell", "SPARROW_SMS_TOKEN" to "   ")
        assertEquals("from-shell", ServerConfig.env("KHALTI_SECRET_KEY", sys, dot))
        assertEquals("tok-dotenv", ServerConfig.env("SPARROW_SMS_TOKEN", sys, dot))
        assertNull(ServerConfig.env("MISSING_KEY", sys, dot))
    }

    @Test
    fun `validateProductionSecret enforces strong secret when dev routes disabled`() {
        assertFailsWith<IllegalStateException> {
            JwtService.validateProductionSecret(rawSecret = null, enableDevRoutes = false)
        }
        assertFailsWith<IllegalStateException> {
            JwtService.validateProductionSecret(rawSecret = "short-secret", enableDevRoutes = false)
        }
        JwtService.validateProductionSecret(
            rawSecret = "0123456789abcdef0123456789abcdef",
            enableDevRoutes = false,
        )
        JwtService.validateProductionSecret(rawSecret = null, enableDevRoutes = true)
    }
}
