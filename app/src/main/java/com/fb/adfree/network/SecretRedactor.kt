package com.fb.adfree.network

/**
 * Redacts credentials, OAuth tokens, and Meta session cookies before any value
 * enters exception messages, diagnostics, AdShieldStats, or Android Log output.
 */
object SecretRedactor {
    private val SENSITIVE_PARAM_REGEX = Regex(
        "(?i)\\b(password|pass|access_token|accessToken|xs|c_user|datr|fr|sig|session_key|secret|twofactor_code|first_factor)=([^&;\\s\",}]+)"
    )
    private val SENSITIVE_JSON_REGEX = Regex(
        "(?i)\"(password|access_token|accessToken|xs|c_user|datr|fr|sig|session_key|secret)\"\\s*:\\s*\"([^\"]+)\""
    )
    private val OAUTH_HEADER_REGEX = Regex("(?i)(Authorization\\s*:\\s*(?:OAuth|Bearer)\\s+)([^\\s,;]+)")
    private val COOKIE_VALUE_REGEX = Regex("(?i)\\b(xs|c_user|datr|fr|sb)=([^;\\s]+)")
    private val PWD_BROWSER_REGEX = Regex("#PWD_[^\\s&\"']+")

    fun redact(raw: String, vararg explicitSecrets: String?): String {
        if (raw.isEmpty()) return raw
        var sanitized = raw
        for (secret in explicitSecrets) {
            if (!secret.isNullOrBlank() && secret.length >= 3) {
                sanitized = sanitized.replace(secret, "***")
            }
        }
        sanitized = PWD_BROWSER_REGEX.replace(sanitized, "***")
        sanitized = SENSITIVE_PARAM_REGEX.replace(sanitized) { match ->
            "${match.groupValues[1]}=***"
        }
        sanitized = SENSITIVE_JSON_REGEX.replace(sanitized) { match ->
            "\"${match.groupValues[1]}\":\"***\""
        }
        sanitized = OAUTH_HEADER_REGEX.replace(sanitized) { match ->
            "${match.groupValues[1]}***"
        }
        sanitized = COOKIE_VALUE_REGEX.replace(sanitized) { match ->
            "${match.groupValues[1]}=***"
        }
        return sanitized
    }
}
