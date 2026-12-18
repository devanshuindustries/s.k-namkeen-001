package com.example.security

import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object SecurityUtils {

    private const val PBKDF2_PREFIX = "v2$"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val PBKDF2_KEY_BITS = 256

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    fun generateSalt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.toHex()
    }

    fun hashPin(pin: String, salt: String): String {
        return hashWithPbkdf2(pin, salt)
    }

    private fun hashWithPbkdf2(secret: String, salt: String): String {
        val spec = PBEKeySpec(
            secret.toCharArray(),
            salt.toByteArray(Charsets.UTF_8),
            PBKDF2_ITERATIONS,
            PBKDF2_KEY_BITS
        )
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val derived = factory.generateSecret(spec).encoded
            "$PBKDF2_PREFIX${derived.toHex()}"
        } finally {
            spec.clearPassword()
        }
    }

    private fun legacySha256Hash(secret: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        var current = "$salt:$secret".toByteArray(Charsets.UTF_8)
        repeat(1000) {
            current = digest.digest(current)
        }
        return current.toHex()
    }

    fun verifyPin(pin: String, salt: String, expectedHash: String): Boolean {
        if (pin.isBlank() || salt.isBlank() || expectedHash.isBlank()) return false
        val actual = if (expectedHash.startsWith(PBKDF2_PREFIX)) {
            hashWithPbkdf2(pin, salt)
        } else {
            legacySha256Hash(pin, salt)
        }
        return constantTimeEquals(actual, expectedHash)
    }

    fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }

    /**
     * Sanitizes user inputs to neutralize script/HTML tags and control characters
     * before storing or sending to Google Sheets.
     */
    fun sanitizeInput(raw: String, maxLen: Int = 200): String {
        val cleaned = raw
            .replace(Regex("[<>]"), "")
            .replace(Regex("[\\u0000-\\u001F\\u007F]"), " ")
            .trim()
        return if (cleaned.length > maxLen) cleaned.substring(0, maxLen) else cleaned
    }

    /**
     * Prevents CSV/Spreadsheet formula injection (=, +, -, @, tab, CR) when exporting
     * or syncing text fields to Google Sheets / Excel.
     */
    fun sanitizeSpreadsheetCell(raw: String): String {
        val safe = sanitizeInput(raw, 500)
        if (safe.isEmpty()) return safe
        return when (safe.first()) {
            '=', '+', '-', '@', '\t', '\r' -> "'$safe"
            else -> safe
        }
    }

    fun isValidPinFormat(pin: String): Boolean {
        return pin.length in 4..6 && pin.all { it.isDigit() }
    }

    fun isValidPassword(password: String): Boolean {
        val trimmed = password.trim()
        return trimmed.length in 4..32
    }

    fun hashPassword(password: String, salt: String): String = hashPin(password.trim(), salt)

    fun verifyPassword(password: String, salt: String, expectedHash: String): Boolean =
        verifyPin(password.trim(), salt, expectedHash)

    fun isValidUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.length <= 12 || trimmed.any { it.isWhitespace() }) return false
        return try {
            val uri = URI(trimmed)
            if (!uri.scheme.equals("https", ignoreCase = true)) return false
            if (!uri.userInfo.isNullOrEmpty()) return false
            val host = uri.host?.lowercase() ?: return false
            isSafePublicHost(host)
        } catch (_: Exception) {
            false
        }
    }

    fun isSafePublicHost(rawHost: String): Boolean {
        val host = rawHost.trim().lowercase().trimEnd('.')
        if (host.isBlank() || host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) {
            return false
        }
        // Reject raw IPv4 / IPv6 literals or private ranges
        if (host.startsWith("[") || host.contains(":")) return false
        val ipv4Parts = host.split(".")
        if (ipv4Parts.size == 4 && ipv4Parts.all { p -> p.toIntOrNull() in 0..255 }) {
            val a = ipv4Parts[0].toInt()
            val b = ipv4Parts[1].toInt()
            if (a == 127 || a == 10 || a == 0) return false
            if (a == 169 && b == 254) return false
            if (a == 192 && b == 168) return false
            if (a == 172 && b in 16..31) return false
            // Disallow connecting by raw IP address altogether for safety
            return false
        }
        return host.contains(".") && !host.startsWith(".")
    }

    data class CompanySheetsConfig(val url: String, val token: String)

    private const val B64_URL_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    private fun base64UrlEncode(bytes: ByteArray): String {
        val out = StringBuilder((bytes.size * 4 + 2) / 3)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val has1 = i + 1 < bytes.size
            val has2 = i + 2 < bytes.size
            val b1 = if (has1) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (has2) bytes[i + 2].toInt() and 0xFF else 0

            out.append(B64_URL_CHARS[b0 ushr 2])
            out.append(B64_URL_CHARS[((b0 and 0x03) shl 4) or (b1 ushr 4)])
            if (has1) out.append(B64_URL_CHARS[((b1 and 0x0F) shl 2) or (b2 ushr 6)])
            if (has2) out.append(B64_URL_CHARS[b2 and 0x3F])
            i += 3
        }
        return out.toString()
    }

    private fun base64UrlDecode(input: String): ByteArray? {
        val clean = input.trim().trimEnd('=')
        if (clean.isEmpty()) return null
        val lookup = IntArray(128) { -1 }
        for (idx in B64_URL_CHARS.indices) lookup[B64_URL_CHARS[idx].code] = idx
        // Also accept standard + and /
        lookup['+'.code] = 62
        lookup['/'.code] = 63

        val bytes = ArrayList<Byte>((clean.length * 3) / 4)
        var buffer = 0
        var bitsLeft = 0
        for (ch in clean) {
            val code = ch.code
            if (code >= 128) return null
            val val6 = lookup[code]
            if (val6 < 0) return null
            buffer = (buffer shl 6) or val6
            bitsLeft += 6
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                bytes.add(((buffer ushr bitsLeft) and 0xFF).toByte())
            }
        }
        return bytes.toByteArray()
    }

    fun encodeCompanyConnectCode(url: String, token: String): String {
        val payload = "${url.trim()}\n${token.trim()}".toByteArray(Charsets.UTF_8)
        return "SKLINK:${base64UrlEncode(payload)}"
    }

    fun encodeCompanyDeepLink(url: String, token: String): String {
        val payload = "${url.trim()}\n${token.trim()}".toByteArray(Charsets.UTF_8)
        return "sknamkeen://connect?c=${base64UrlEncode(payload)}"
    }

    fun parseCompanyConnectInput(rawInput: String): CompanySheetsConfig? {
        val raw = rawInput.trim()
        if (raw.isBlank()) return null

        val encodedToken = when {
            raw.contains("sknamkeen://connect", ignoreCase = true) -> {
                Regex("""[?&]c=([A-Za-z0-9_\-+=]+)""").find(raw)?.groupValues?.getOrNull(1)
            }
            raw.contains("SKLINK:", ignoreCase = true) -> {
                Regex("""SKLINK:([A-Za-z0-9_\-+=]+)""", RegexOption.IGNORE_CASE)
                    .find(raw)?.groupValues?.getOrNull(1)
            }
            else -> raw
        } ?: return null

        val decodedBytes = base64UrlDecode(encodedToken) ?: return null
        val decoded = decodedBytes.toString(Charsets.UTF_8)
        val lines = decoded.split("\n", limit = 2)
        if (lines.size != 2) return null
        val url = lines[0].trim()
        val token = lines[1].trim()
        if (!isValidUrl(url) || token.isBlank()) return null
        return CompanySheetsConfig(url = url, token = token)
    }
}
