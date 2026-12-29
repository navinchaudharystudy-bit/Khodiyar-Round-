package com.example.util

import com.example.data.model.UserRole
import java.security.MessageDigest
import java.security.SecureRandom

object PinSecurityHelper {
    private val secureRandom = SecureRandom()

    fun requiresPin(role: UserRole): Boolean = true

    fun isForesterPinTier(role: UserRole): Boolean =
        role == UserRole.OFFICER || role == UserRole.FORESTER

    fun isValidPinFormat(pin: String): Boolean =
        pin.length == 4 && pin.all { it.isDigit() }

    fun hashPin(pin: String): String {
        require(isValidPinFormat(pin)) { "PIN must be exactly 4 digits" }
        val salt = ByteArray(16)
        secureRandom.nextBytes(salt)
        val saltHex = salt.joinToString("") { "%02x".format(it) }
        val digestHex = sha256Hex("$saltHex:$pin")
        return "$saltHex:$digestHex"
    }

    fun verifyPin(pin: String, storedHash: String): Boolean {
        if (!isValidPinFormat(pin) || storedHash.isBlank()) return false
        val parts = storedHash.split(":")
        if (parts.size != 2) return false
        val saltHex = parts[0]
        val expectedHex = parts[1]
        val computedHex = sha256Hex("$saltHex:$pin")
        return MessageDigest.isEqual(
            expectedHex.toByteArray(Charsets.UTF_8),
            computedHex.toByteArray(Charsets.UTF_8)
        )
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
