package com.mnirog.backend

import java.io.File

object ServerConfig {
    const val OTP_TTL_MS = 5 * 60_000L
    const val OTP_RESEND_COOLDOWN_MS = 60_000L
    const val OTP_SEND_WINDOW_MS = 15 * 60_000L
    const val OTP_MAX_SENDS_PER_WINDOW = 5
    const val OTP_MAX_VERIFY_ATTEMPTS = 5
    const val OTP_LOCKOUT_MS = 15 * 60_000L

    fun parseDotEnv(raw: String): Map<String, String> {
        val out = linkedMapOf<String, String>()
        for (line in raw.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            val clean = if (trimmed.startsWith("export ")) trimmed.removePrefix("export ").trim() else trimmed
            val eq = clean.indexOf('=')
            if (eq <= 0) continue
            val key = clean.substring(0, eq).trim()
            var value = clean.substring(eq + 1).trim()
            if (value.length >= 2 &&
                ((value.startsWith("\"") && value.endsWith("\"")) ||
                    (value.startsWith("'") && value.endsWith("'")))
            ) {
                value = value.substring(1, value.length - 1)
            }
            if (key.isNotEmpty() && value.isNotEmpty()) {
                out[key] = value
            }
        }
        return out
    }

    private val dotEnvValues: Map<String, String> by lazy {
        val candidates = listOf(File(".env"), File("backend/.env"))
        val file = candidates.firstOrNull { it.isFile && it.canRead() } ?: return@lazy emptyMap()
        runCatching { parseDotEnv(file.readText()) }.getOrDefault(emptyMap())
    }

    fun env(
        key: String,
        systemEnv: Map<String, String> = System.getenv(),
        dotEnv: Map<String, String> = dotEnvValues,
    ): String? {
        val fromSystem = systemEnv[key]?.trim()?.takeIf { it.isNotBlank() }
        if (fromSystem != null) return fromSystem
        return dotEnv[key]?.trim()?.takeIf { it.isNotBlank() }
    }

    fun isDevRoutesEnabled(rawEnv: String? = env("ENABLE_DEV_ROUTES")): Boolean =
        rawEnv?.trim()?.equals("true", ignoreCase = true) == true

    val enableDevRoutes: Boolean
        get() = isDevRoutesEnabled()

    val smsProviderPreference: String?
        get() = env("SMS_PROVIDER")?.lowercase()

    val sparrowToken: String?
        get() = env("SPARROW_SMS_TOKEN")

    val sparrowFrom: String
        get() = env("SPARROW_SMS_FROM") ?: "TheAlert"

    val sparrowUrl: String
        get() = env("SPARROW_SMS_URL") ?: "https://api.sparrowsms.com/v2/sms/"

    val aakashToken: String?
        get() = env("AAKASH_SMS_AUTH_TOKEN")

    val aakashUrl: String
        get() = env("AAKASH_SMS_URL") ?: "https://sms.aakashsms.com/sms/v3/send"

    val khaltiSecretKey: String?
        get() = env("KHALTI_SECRET_KEY")

    val khaltiBaseUrl: String
        get() = env("KHALTI_BASE_URL")?.trimEnd('/') ?: "https://dev.khalti.com/api/v2"

    val khaltiWebsiteUrl: String
        get() = env("KHALTI_WEBSITE_URL") ?: "https://mnirog.example.com"

    val khaltiReturnUrl: String
        get() = env("KHALTI_RETURN_URL") ?: "https://mnirog.example.com/khalti/callback"

    val resendApiKey: String?
        get() = env("RESEND_API_KEY")

    val resendUrl: String
        get() = env("RESEND_API_URL") ?: "https://api.resend.com/emails"

    val emailFrom: String
        get() = env("EMAIL_FROM") ?: "M-Nirog <noreply@mnirog.com>"

    val googleApplicationCredentials: String?
        get() = env("GOOGLE_APPLICATION_CREDENTIALS")
}
