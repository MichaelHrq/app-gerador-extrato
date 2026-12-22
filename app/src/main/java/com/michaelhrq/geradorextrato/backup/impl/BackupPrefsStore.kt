package com.michaelhrq.geradorextrato.backup.impl

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal data class StoredBackupMetadata(
    val accountSub: String? = null,
    val email: String? = null,
    val displayName: String? = null,
    val lastLocalBackupAtEpochMillis: Long? = null,
    val lastErrorMessage: String? = null
)

internal interface BackupMetadataStore {
    fun read(): StoredBackupMetadata
    fun saveAccount(sub: String, email: String, displayName: String?)
    fun saveLastLocalBackup(epochMillis: Long)
    fun saveLastError(message: String?)
    fun clearAccount()
}

/**
 * Armazena metadados locais da conta Google conectada em `SharedPreferences` privado,
 * cifrando `accountSub`, `email` e `displayName` com chave AES-256-GCM no `AndroidKeyStore`.
 */
internal class AndroidKeyStoreBackupMetadataStore(
    context: Context
) : BackupMetadataStore {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun read(): StoredBackupMetadata {
        val sub = decryptField(prefs.getString(KEY_SUB_ENC, null))
        val email = decryptField(prefs.getString(KEY_EMAIL_ENC, null))
        val displayName = decryptField(prefs.getString(KEY_DISPLAY_NAME_ENC, null))
        val lastLocalBackup = if (prefs.contains(KEY_LAST_LOCAL_BACKUP)) {
            prefs.getLong(KEY_LAST_LOCAL_BACKUP, 0L).takeIf { it > 0L }
        } else {
            null
        }
        val lastError = prefs.getString(KEY_LAST_ERROR, null)?.takeIf { it.isNotBlank() }

        return if (sub.isNullOrBlank() || email.isNullOrBlank()) {
            StoredBackupMetadata(
                lastLocalBackupAtEpochMillis = lastLocalBackup,
                lastErrorMessage = lastError
            )
        } else {
            StoredBackupMetadata(
                accountSub = sub,
                email = email,
                displayName = displayName,
                lastLocalBackupAtEpochMillis = lastLocalBackup,
                lastErrorMessage = lastError
            )
        }
    }

    override fun saveAccount(sub: String, email: String, displayName: String?) {
        val editor = prefs.edit()
            .putString(KEY_SUB_ENC, encryptField(sub))
            .putString(KEY_EMAIL_ENC, encryptField(email))
            .remove(KEY_LAST_ERROR)
        if (!displayName.isNullOrBlank()) {
            editor.putString(KEY_DISPLAY_NAME_ENC, encryptField(displayName))
        } else {
            editor.remove(KEY_DISPLAY_NAME_ENC)
        }
        editor.apply()
    }

    override fun saveLastLocalBackup(epochMillis: Long) {
        prefs.edit()
            .putLong(KEY_LAST_LOCAL_BACKUP, epochMillis)
            .remove(KEY_LAST_ERROR)
            .apply()
    }

    override fun saveLastError(message: String?) {
        val editor = prefs.edit()
        if (message.isNullOrBlank()) {
            editor.remove(KEY_LAST_ERROR)
        } else {
            editor.putString(KEY_LAST_ERROR, message)
        }
        editor.apply()
    }

    override fun clearAccount() {
        prefs.edit()
            .remove(KEY_SUB_ENC)
            .remove(KEY_EMAIL_ENC)
            .remove(KEY_DISPLAY_NAME_ENC)
            .remove(KEY_LAST_LOCAL_BACKUP)
            .remove(KEY_LAST_ERROR)
            .apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encryptField(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + ciphertext.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptField(encoded: String?): String? {
        if (encoded.isNullOrBlank()) return null
        return runCatching {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size < 2) return null
            val ivLen = combined[0].toInt() and 0xFF
            if (ivLen <= 0 || combined.size <= 1 + ivLen) return null
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val ciphertext = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
        }.getOrNull()
    }

    private companion object {
        const val PREFS_NAME = "drive_backup_prefs"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "gerador_extrato_backup_prefs_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"

        const val KEY_SUB_ENC = "account_sub_enc"
        const val KEY_EMAIL_ENC = "account_email_enc"
        const val KEY_DISPLAY_NAME_ENC = "account_display_name_enc"
        const val KEY_LAST_LOCAL_BACKUP = "last_local_backup_epoch_millis"
        const val KEY_LAST_ERROR = "last_error_message"
    }
}
