package com.michaelhrq.geradorextrato.backend

import com.michaelhrq.geradorextrato.backup.DriveBackupContract
import com.michaelhrq.geradorextrato.backup.impl.BackupCrypto
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.error.DomainException.BackupErrorKind
import java.security.SecureRandom
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Test

class BackupCryptoTest {

    private val accountSub = "108456789012345678901"

    @Test
    fun encryptAndDecrypt_roundTripPreservesBytesAndHeaderContract() {
        val plain = "SQLite format 3\u0000dados-confidenciais-do-banco".toByteArray(Charsets.UTF_8)
        val encrypted = BackupCrypto.encrypt(plain, accountSub, SecureRandom())

        // Cabeçalho GEBK + versão 0x01 + salt 16B + IV 12B = 33 bytes
        assertEquals("GEBK", String(encrypted.copyOfRange(0, 4), Charsets.US_ASCII))
        assertEquals(DriveBackupContract.ENVELOPE_FORMAT_VERSION, encrypted[4])
        assertEquals(
            DriveBackupContract.ENVELOPE_HEADER_BYTES + plain.size + (DriveBackupContract.GCM_TAG_BITS / 8),
            encrypted.size
        )

        val decrypted = BackupCrypto.decrypt(encrypted, accountSub)
        assertArrayEquals(plain, decrypted)
    }

    @Test
    fun encrypt_usesUniqueSaltAndIvEachCall() {
        val plain = "mesmo conteudo".toByteArray(Charsets.UTF_8)
        val e1 = BackupCrypto.encrypt(plain, accountSub)
        val e2 = BackupCrypto.encrypt(plain, accountSub)

        val salt1 = e1.copyOfRange(5, 21)
        val salt2 = e2.copyOfRange(5, 21)
        val iv1 = e1.copyOfRange(21, 33)
        val iv2 = e2.copyOfRange(21, 33)

        assertFalse("Salt deve ser aleatório a cada backup", salt1.contentEquals(salt2))
        assertFalse("IV GCM nunca pode ser reutilizado", iv1.contentEquals(iv2))
        assertFalse("Ciphertext deve variar entre execuções", e1.contentEquals(e2))
    }

    @Test
    fun decrypt_rejectsWrongGoogleAccountSub() {
        val encrypted = BackupCrypto.encrypt("conteudo".toByteArray(), accountSub)
        assertCorrupted {
            BackupCrypto.decrypt(encrypted, "999999999999999999999")
        }
    }

    @Test
    fun decrypt_detectsTamperingInHeaderSaltIvCiphertextAndTag() {
        val encrypted = BackupCrypto.encrypt("payload-protegido-por-aad".toByteArray(), accountSub)

        // Adulterar MAGIC
        assertCorrupted { BackupCrypto.decrypt(flipByte(encrypted, 0), accountSub) }
        // Adulterar VERSION
        assertCorrupted { BackupCrypto.decrypt(flipByte(encrypted, 4), accountSub) }
        // Adulterar SALT (autenticado via AAD e derivação)
        assertCorrupted { BackupCrypto.decrypt(flipByte(encrypted, 10), accountSub) }
        // Adulterar IV (autenticado via AAD e GCM)
        assertCorrupted { BackupCrypto.decrypt(flipByte(encrypted, 25), accountSub) }
        // Adulterar ciphertext
        assertCorrupted { BackupCrypto.decrypt(flipByte(encrypted, 35), accountSub) }
        // Adulterar auth tag (último byte)
        assertCorrupted { BackupCrypto.decrypt(flipByte(encrypted, encrypted.lastIndex), accountSub) }
    }

    @Test
    fun encryptAndDecrypt_rejectBlankSubOrTruncatedEnvelope() {
        assertCorrupted { BackupCrypto.encrypt("x".toByteArray(), "   ") }
        assertCorrupted { BackupCrypto.decrypt(ByteArray(10), accountSub) }
        assertCorrupted { BackupCrypto.decrypt(ByteArray(48), accountSub) }
    }

    private fun flipByte(source: ByteArray, index: Int): ByteArray =
        source.copyOf().also { it[index] = (it[index].toInt() xor 0x01).toByte() }

    private fun assertCorrupted(block: () -> Unit) {
        try {
            block()
            fail("Esperava BackupException(CORRUPTED_OR_INVALID_KEY)")
        } catch (e: DomainException.BackupException) {
            assertEquals(BackupErrorKind.CORRUPTED_OR_INVALID_KEY, e.kind)
        }
    }
}
