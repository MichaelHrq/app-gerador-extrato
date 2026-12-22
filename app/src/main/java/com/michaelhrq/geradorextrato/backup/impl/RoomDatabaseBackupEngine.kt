package com.michaelhrq.geradorextrato.backup.impl

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import com.michaelhrq.geradorextrato.data.local.AppDatabase
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.error.DomainException.BackupErrorKind
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal interface DatabaseBackupEngine {
    suspend fun createConsistentSnapshot(): ByteArray
    suspend fun restoreFromSnapshot(snapshotBytes: ByteArray)
}

/**
 * Sentenças SQL determinísticas de restauração atômica via `ATTACH DATABASE` (compatível com SQLite 3.19 / minSdk 26).
 * Separadas em objeto puro para validação direta em testes unitários com `sqlite-jdbc`.
 */
internal object RoomBackupSql {
    const val ROOM_V1_IDENTITY_HASH = "436f8dcd6ce502d82f05937877cc0e7a"
    const val QUERY_ROOM_IDENTITY_HASH = "SELECT identity_hash FROM room_master_table WHERE id = 42"

    /** Ordem filho -> pai respeitando chaves estrangeiras. */
    val DELETE_STATEMENTS: List<String> = listOf(
        "DELETE FROM main.service_items",
        "DELETE FROM main.services",
        "DELETE FROM main.activities",
        "DELETE FROM main.clients",
        "DELETE FROM main.company_profile"
    )

    /**
     * Ordem pai -> filho preservando IDs originais e limpando caminhos locais do aparelho antigo
     * (`logo_path = NULL`, `company_logo_path = NULL`, `pdf_file_path = NULL`).
     */
    val RESTORE_INSERT_STATEMENTS: List<String> = listOf(
        """
        INSERT INTO main.company_profile (
            id, company_name, cnpj, address, city, cep, agency, checking_account,
            bank_name, pix_key, phone, logo_path, updated_at_epoch_millis
        )
        SELECT
            id, company_name, cnpj, address, city, cep, agency, checking_account,
            bank_name, pix_key, phone, NULL, updated_at_epoch_millis
        FROM backup_src.company_profile
        """.trimIndent(),
        """
        INSERT INTO main.clients (
            id, name, tax_id, phone, location, created_at_epoch_millis, updated_at_epoch_millis
        )
        SELECT
            id, name, tax_id, phone, location, created_at_epoch_millis, updated_at_epoch_millis
        FROM backup_src.clients
        """.trimIndent(),
        """
        INSERT INTO main.activities (
            id, description, unit_price_cents, created_at_epoch_millis, updated_at_epoch_millis
        )
        SELECT
            id, description, unit_price_cents, created_at_epoch_millis, updated_at_epoch_millis
        FROM backup_src.activities
        """.trimIndent(),
        """
        INSERT INTO main.services (
            id, document_type, service_date, notes, client_id,
            company_name, company_cnpj, company_address, company_city, company_cep,
            company_agency, company_checking_account, company_bank_name, company_pix_key,
            company_phone, company_logo_path,
            client_name, client_tax_id, client_phone, client_location,
            total_amount_cents, pdf_file_path, created_at_epoch_millis
        )
        SELECT
            id, document_type, service_date, notes, client_id,
            company_name, company_cnpj, company_address, company_city, company_cep,
            company_agency, company_checking_account, company_bank_name, company_pix_key,
            company_phone, NULL,
            client_name, client_tax_id, client_phone, client_location,
            total_amount_cents, NULL, created_at_epoch_millis
        FROM backup_src.services
        """.trimIndent(),
        """
        INSERT INTO main.service_items (
            id, service_id, activity_id, position, description,
            quantity, unit_price_cents, line_total_cents
        )
        SELECT
            id, service_id, activity_id, position, description,
            quantity, unit_price_cents, line_total_cents
        FROM backup_src.service_items
        """.trimIndent()
    )
}

/**
 * Motor de snapshot consistente do Room (`PRAGMA wal_checkpoint(TRUNCATE)` + `PRAGMA quick_check`)
 * e restauração transacional in-place via `ATTACH DATABASE` + `invalidationTracker.refreshVersionsAsync()`.
 */
internal class RoomDatabaseBackupEngine(
    private val context: Context,
    private val appDatabase: AppDatabase,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : DatabaseBackupEngine {

    override suspend fun createConsistentSnapshot(): ByteArray = withContext(ioDispatcher) {
        val stagingDir = prepareStagingDir()
        try {
            val writableDb = appDatabase.openHelper.writableDatabase
            writableDb.query("PRAGMA wal_checkpoint(TRUNCATE)").use { cursor ->
                cursor.moveToFirst()
            }

            val sourceDb = context.getDatabasePath(AppDatabase.DATABASE_NAME)
            if (!sourceDb.isFile) {
                throw DomainException.BackupException(
                    kind = BackupErrorKind.STORAGE_OR_DB_ERROR,
                    reason = "Banco de dados local ainda não inicializado para backup."
                )
            }

            val snapshotFile = File(stagingDir, "snapshot.db")
            sourceDb.copyTo(snapshotFile, overwrite = true)

            val sourceWal = File(sourceDb.path + "-wal")
            if (sourceWal.isFile && sourceWal.length() > 0L) {
                val stagingWal = File(snapshotFile.path + "-wal")
                sourceWal.copyTo(stagingWal, overwrite = true)
                val sourceShm = File(sourceDb.path + "-shm")
                if (sourceShm.isFile) {
                    sourceShm.copyTo(File(snapshotFile.path + "-shm"), overwrite = true)
                }
                // Abre e fecha em modo RW para consolidar os frames WAL no arquivo .db único.
                SQLiteDatabase.openDatabase(
                    snapshotFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READWRITE
                ).close()
            }

            validateQuickCheck(snapshotFile)
            snapshotFile.readBytes()
        } catch (e: DomainException.BackupException) {
            throw e
        } catch (e: IOException) {
            throw DomainException.BackupException(
                kind = BackupErrorKind.STORAGE_OR_DB_ERROR,
                reason = "Falha ao ler o banco de dados local para backup.",
                cause = e
            )
        } catch (e: SQLiteException) {
            throw DomainException.BackupException(
                kind = BackupErrorKind.STORAGE_OR_DB_ERROR,
                reason = "Erro ao preparar o snapshot do banco de dados local.",
                cause = e
            )
        } finally {
            stagingDir.deleteRecursively()
        }
    }

    override suspend fun restoreFromSnapshot(snapshotBytes: ByteArray) = withContext(ioDispatcher) {
        val stagingDir = prepareStagingDir()
        try {
            val candidateFile = File(stagingDir, "restore_candidate.db")
            candidateFile.writeBytes(snapshotBytes)
            validateRestoreCandidate(candidateFile)

            val db = appDatabase.openHelper.writableDatabase
            db.execSQL("ATTACH DATABASE ? AS backup_src", arrayOf(candidateFile.absolutePath))
            try {
                db.beginTransaction()
                try {
                    for (sql in RoomBackupSql.DELETE_STATEMENTS) {
                        db.execSQL(sql)
                    }
                    for (sql in RoomBackupSql.RESTORE_INSERT_STATEMENTS) {
                        db.execSQL(sql)
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            } finally {
                runCatching { db.execSQL("DETACH DATABASE backup_src") }
            }

            appDatabase.invalidationTracker.refreshVersionsAsync()
        } catch (e: DomainException.BackupException) {
            throw e
        } catch (e: IOException) {
            throw DomainException.BackupException(
                kind = BackupErrorKind.STORAGE_OR_DB_ERROR,
                reason = "Falha ao gravar arquivo temporário de restauração.",
                cause = e
            )
        } catch (e: SQLiteException) {
            throw DomainException.BackupException(
                kind = BackupErrorKind.STORAGE_OR_DB_ERROR,
                reason = "Falha ao restaurar os dados no banco local.",
                cause = e
            )
        } finally {
            stagingDir.deleteRecursively()
        }
    }

    private fun prepareStagingDir(): File {
        val dir = File(context.cacheDir, STAGING_DIR_NAME)
        dir.deleteRecursively()
        if (!dir.mkdirs() && !dir.isDirectory) {
            throw DomainException.BackupException(
                kind = BackupErrorKind.STORAGE_OR_DB_ERROR,
                reason = "Não foi possível criar diretório temporário de backup."
            )
        }
        return dir
    }

    private fun validateQuickCheck(dbFile: File) {
        val db = SQLiteDatabase.openDatabase(
            dbFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY
        )
        try {
            val ok = db.rawQuery("PRAGMA quick_check", null).use { cursor ->
                cursor.moveToFirst() && cursor.getString(0).equals("ok", ignoreCase = true)
            }
            if (!ok) {
                throw DomainException.BackupException(
                    kind = BackupErrorKind.STORAGE_OR_DB_ERROR,
                    reason = "Snapshot do banco local falhou na verificação de integridade."
                )
            }
        } finally {
            db.close()
        }
    }

    private fun validateRestoreCandidate(candidateFile: File) {
        val db = try {
            SQLiteDatabase.openDatabase(
                candidateFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            )
        } catch (e: SQLiteException) {
            throw DomainException.BackupException(
                kind = BackupErrorKind.CORRUPTED_OR_INVALID_KEY,
                reason = "Arquivo de backup restaurado não é um banco SQLite válido.",
                cause = e
            )
        }

        try {
            val integrityOk = db.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                cursor.moveToFirst() && cursor.getString(0).equals("ok", ignoreCase = true)
            }
            if (!integrityOk) {
                throw DomainException.BackupException(
                    kind = BackupErrorKind.CORRUPTED_OR_INVALID_KEY,
                    reason = "O arquivo de backup está corrompido (integrity_check falhou)."
                )
            }

            val identityHash = runCatching {
                db.rawQuery(RoomBackupSql.QUERY_ROOM_IDENTITY_HASH, null).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull()

            if (identityHash != RoomBackupSql.ROOM_V1_IDENTITY_HASH) {
                throw DomainException.BackupException(
                    kind = BackupErrorKind.CORRUPTED_OR_INVALID_KEY,
                    reason = "Esquema do backup incompatível com esta versão do aplicativo."
                )
            }
        } finally {
            db.close()
        }
    }

    private companion object {
        const val STAGING_DIR_NAME = "backup_staging"
    }
}
