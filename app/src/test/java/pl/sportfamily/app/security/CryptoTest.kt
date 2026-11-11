package pl.sportfamily.app.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CryptoTest {
    @Test fun passwordHashMatchesOnlyRightPassword() {
        val salt = Crypto.salt()
        val h = Crypto.hash("tenis2026", salt)
        assertTrue(Crypto.matches("tenis2026", salt, h))
        assertFalse(Crypto.matches("tenis2025", salt, h))
        assertFalse(Crypto.matches("tenis2026", Crypto.salt(), h)) // inna sól, inny skrót
    }

    @Test fun encryptDecryptRoundTrip() {
        val data = "Szkoła, Tenis, Mama, Tata — zażółć gęślą jaźń".toByteArray() + ByteArray(5000) { it.toByte() }
        val enc = Crypto.encrypt(data, "hasło")
        assertTrue(Crypto.isEncrypted(enc))
        assertFalse(Crypto.isEncrypted(data))
        assertArrayEquals(data, Crypto.decrypt(enc, "hasło"))
    }

    @Test fun wrongPasswordOrTamperedFileFails() {
        val enc = Crypto.encrypt("dane".toByteArray(), "hasło")
        assertNull(Crypto.decrypt(enc, "Hasło"))
        val broken = enc.copyOf().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }
        assertNull(Crypto.decrypt(broken, "hasło"))
        assertNull(Crypto.decrypt("zwykły plik".toByteArray(), "hasło"))
    }

    @Test fun sameDataGivesDifferentFiles() {
        val a = Crypto.encrypt("x".toByteArray(), "p1234")
        val b = Crypto.encrypt("x".toByteArray(), "p1234")
        assertFalse(a.contentEquals(b)) // losowa sól i IV
    }
}
