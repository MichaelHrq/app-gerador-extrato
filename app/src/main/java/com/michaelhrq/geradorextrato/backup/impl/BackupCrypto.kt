package com.michaelhrq.geradorextrato.backup.impl

import com.michaelhrq.geradorextrato.backup.DriveBackupContract
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.error.DomainException.BackupErrorKind
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Criptografia autenticada AES-256-GCM com envelope binário `GEBK` v1 e derivação
 * `PBKDF2WithHmacSHA256` (120.000 iterações) vinculada ao `sub` imutável da conta Google.
 *
 * Layout do envelope (33 bytes de cabeçalho autenticados via AAD):
 * - Offset 0  (4B):  MAGIC "GEBK"
 * - Offset 4  (1B):  FORMAT_VERSION (0x01)
 * - Offset 5  (16B): SALT aleatório (SecureRandom)
 * - Offset 21 (12B): IV / Nonce GCM aleatório (SecureRandom)
 * - Offset 33 (NB):  Ciphertext + Auth Tag GCM (16B)
 */
internal object BackupCrypto {

    private const val KEY_MATERIAL_PREFIX = "gerador-extrato-v12|drive-appdata|com.michaelhrq.geradorextrato|"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BYTES = DriveBackupContract.GCM_TAG_BITS / 8

    private val MAGIC_BYTES: ByteArray =
        DriveBackupContract.ENVELOPE_MAGIC_ASCII.toByteArray(Charsets.US_ASCII)

    fun encrypt(
        plainBytes: ByteArray,
        googleAccountSub: String,
        random: SecureRandom = SecureRandom()
    ): ByteArray {
        val sub = googleAccountSub.trim()
        if (sub.isEmpty()) {
            throw DomainException.BackupException(
                kind = BackupErrorKind.CORRUPTED_OR_INVALID_KEY,
                reason = "Identificador da conta Google inválido para criptografia do backup."
            )
        }

        val salt = ByteArray(DriveBackupContract.PBKDF2_SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(DriveBackupContract.GCM_IV_BYTES).also { random.nextBytes(it) }
        val header = buildHeader(salt, iv)

        val keyBytes = deriveAesKeyBytes(sub, salt)
        try {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(DriveBackupContract.GCM_TAG_BITS, iv)
            )
            cipher.updateAAD(header)
            val ciphertextWithTag = cipher.doFinal(plainBytes)

            return ByteArray(header.size + ciphertextWithTag.size).also { out ->
                System.arraycopy(header, 0, out, 0, header.size)
                System.arraycopy(ciphertextWithTag, 0, out, header.size, ciphertextWithTag.size)
            }
        } catch (e: GeneralSecurityException) {
            throw DomainException.BackupException(
                kind = BackupErrorKind.CORRUPTED_OR_INVALID_KEY,
                reason = "Falha ao criptografar o backup local.",
                cause = e
            )
        } finally {
            keyBytes.fill(0)
        }
    }

    fun decrypt(
        envelope: ByteArray,
        googleAccountSub: String
    ): ByteArray {
        val sub = googleAccountSub.trim()
        if (sub.isEmpty()) {
            throw DomainException.BackupException(
                kind = BackupErrorKind.CORRUPTED_OR_INVALID_KEY,
                reason = "Identificador da conta Google inválido para descriptografia do backup."
            )
        }

        val minSize = DriveBackupContract.ENVELOPE_HEADER_BYTES + GCM_TAG_BYTES
        if (envelope.size < minSize) {
            throw DomainException.BackupException(
                kind = BackupErrorKind.CORRUPTED_OR_INVALID_KEY,
                reason = "Arquivo de backup inválido ou incompleto."
            )
        }

        for (i in MAGIC_BYTES.indices) {
            if (envelope[i] != MAGIC_BYTES[i]) {
                throw DomainException.BackupException(
                    kind = BackupErrorKind.CORRUPTED_OR_INVALID_KEY,
                    reason = "Cabeçalho do arquivo de backup não reconhecido."
                )
            }
        }

        val version = envelope[4]
        if (version != DriveBackupContract.ENVELOPE_FORMAT_VERSION) {
            throw DomainException.BackupException(
                kind = BackupErrorKind.CORRUPTED_OR_INVALID_KEY,
                reason = "Versão do formato de backup ($version) não suportada por este aplicativo."
            )
        }

        val header = envelope.copyOfRange(0, DriveBackupContract.ENVELOPE_HEADER_BYTES)
        val saltStart = 5
        val ivStart = saltStart + DriveBackupContract.PBKDF2_SALT_BYTES
        val salt = envelope.copyOfRange(saltStart, ivStart)
        val iv = envelope.copyOfRange(ivStart, DriveBackupContract.ENVELOPE_HEADER_BYTES)
        val ciphertextWithTag = envelope.copyOfRange(DriveBackupContract.ENVELOPE_HEADER_BYTES, envelope.size)

        val keyBytes = deriveAesKeyBytes(sub, salt)
        try {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(DriveBackupContract.GCM_TAG_BITS, iv)
            )
            cipher.updateAAD(header)
            return cipher.doFinal(ciphertextWithTag)
        } catch (e: GeneralSecurityException) {
            throw DomainException.BackupException(
                kind = BackupErrorKind.CORRUPTED_OR_INVALID_KEY,
                reason = "Backup corrompido ou pertencente a outra conta Google.",
                cause = e
            )
        } finally {
            keyBytes.fill(0)
        }
    }

    private fun buildHeader(salt: ByteArray, iv: ByteArray): ByteArray {
        val header = ByteArray(DriveBackupContract.ENVELOPE_HEADER_BYTES)
        System.arraycopy(MAGIC_BYTES, 0, header, 0, 4)
        header[4] = DriveBackupContract.ENVELOPE_FORMAT_VERSION
        System.arraycopy(salt, 0, header, 5, salt.size)
        System.arraycopy(iv, 0, header, 5 + salt.size, iv.size)
        return header
    }

    private fun deriveAesKeyBytes(googleAccountSub: String, salt: ByteArray): ByteArray {
        val chars = (KEY_MATERIAL_PREFIX + googleAccountSub).toCharArray()
        val spec = PBEKeySpec(
            chars,
            salt,
            DriveBackupContract.PBKDF2_ITERATIONS,
            DriveBackupContract.AES_KEY_BITS
        )
        return try {
            SecretKeyFactory.getInstance(DriveBackupContract.PBKDF2_ALGORITHM)
                .generateSecret(spec)
                .encoded
        } finally {
            chars.fill('\u0000')
            spec.clearPassword()
        }
    }
}
