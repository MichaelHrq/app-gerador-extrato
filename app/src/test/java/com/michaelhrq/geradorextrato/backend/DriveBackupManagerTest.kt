package com.michaelhrq.geradorextrato.backend

import android.content.Intent
import com.michaelhrq.geradorextrato.backup.BackupAuthorizationOutcome
import com.michaelhrq.geradorextrato.backup.BackupSnapshotInfo
import com.michaelhrq.geradorextrato.backup.DriveBackupContract
import com.michaelhrq.geradorextrato.backup.impl.AuthGrant
import com.michaelhrq.geradorextrato.backup.impl.BackupCrypto
import com.michaelhrq.geradorextrato.backup.impl.BackupMetadataStore
import com.michaelhrq.geradorextrato.backup.impl.DailyBackupScheduler
import com.michaelhrq.geradorextrato.backup.impl.DatabaseBackupEngine
import com.michaelhrq.geradorextrato.backup.impl.DriveBackupManagerImpl
import com.michaelhrq.geradorextrato.backup.impl.DriveRemoteClient
import com.michaelhrq.geradorextrato.backup.impl.GoogleAuthProvider
import com.michaelhrq.geradorextrato.backup.impl.GoogleUserInfo
import com.michaelhrq.geradorextrato.backup.impl.RoomBackupSql
import com.michaelhrq.geradorextrato.backup.impl.StoredBackupMetadata
import com.michaelhrq.geradorextrato.backup.impl.UnauthorizedTokenException
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.error.DomainException.BackupErrorKind
import java.io.File
import java.nio.file.Files
import java.sql.DriverManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class DriveBackupManagerTest {

    @Test
    fun init_withStoredAccount_restoresStateAndSchedulesKeepPolicy() {
        val store = InMemoryMetadataStore(
            StoredBackupMetadata(
                accountSub = "sub-123",
                email = "michael@example.com",
                displayName = "Michael",
                lastLocalBackupAtEpochMillis = 5000L
            )
        )
        val scheduler = FakeScheduler()
        val manager = createManager(store = store, scheduler = scheduler)

        val st = manager.state.value
        assertEquals("michael@example.com", st.connectedAccount?.email)
        assertTrue(st.isDailyScheduleActive)
        assertEquals(5000L, st.lastLocalBackupAtEpochMillis)
        assertEquals(listOf(false), scheduler.scheduleCalls) // KEEP policy
    }

    @Test
    fun beginAuthorization_tokenFlow_connectsFetchesRemoteAndSchedulesUpdatePolicy() = runTest {
        val remote = FakeDriveRemoteClient().apply {
            userInfo = GoogleUserInfo("sub-abc", "user@example.com", "User")
            seedFile("existing-1", 1000L, ByteArray(128))
        }
        val scheduler = FakeScheduler()
        val manager = createManager(remote = remote, scheduler = scheduler)

        val outcome = manager.beginAuthorization()
        assertTrue(outcome is BackupAuthorizationOutcome.Authorized)
        assertEquals("user@example.com", (outcome as BackupAuthorizationOutcome.Authorized).account.email)
        assertEquals("existing-1", manager.state.value.latestRemoteBackup?.remoteFileId)
        assertTrue(manager.state.value.isDailyScheduleActive)
        assertEquals(listOf(true), scheduler.scheduleCalls) // UPDATE policy
        assertNull(manager.state.value.operationInProgress)
    }

    @Test
    fun backupNow_encryptsUploadsAndPrunesBeyondRetentionLimit() = runTest {
        val store = InMemoryMetadataStore(
            StoredBackupMetadata(accountSub = "sub-777", email = "a@b.com")
        )
        val remote = FakeDriveRemoteClient().apply {
            seedFile("old-1", 1000L, ByteArray(64))
            seedFile("old-2", 2000L, ByteArray(64))
            seedFile("old-3", 3000L, ByteArray(64))
        }
        val dbBytes = "sqlite-db-bytes-v12".toByteArray()
        val engine = FakeDatabaseEngine(snapshotToProduce = dbBytes)
        val manager = createManager(
            store = store,
            remote = remote,
            engine = engine,
            nowMillis = { 999_000L }
        )

        val uploaded = manager.backupNow()
        assertEquals(999_000L, manager.state.value.lastLocalBackupAtEpochMillis)
        assertEquals(uploaded.remoteFileId, manager.state.value.latestRemoteBackup?.remoteFileId)

        // Create-then-Prune: mantém no máximo 3 arquivos na appDataFolder
        assertEquals(DriveBackupContract.MAX_REMOTE_BACKUPS_RETENTION, remote.files.size)
        assertEquals(listOf("old-1"), remote.deletedIds)

        // Confirma que o conteúdo enviado está realmente cifrado com AES-256-GCM e decifrável com o sub
        val storedCiphertext = remote.files.first { it.info.remoteFileId == uploaded.remoteFileId }.bytes
        assertFalse(dbBytes.contentEquals(storedCiphertext))
        assertArrayEquals(dbBytes, BackupCrypto.decrypt(storedCiphertext, "sub-777"))
    }

    @Test
    fun backupNow_retriesOnceSilentlyOnHttp401() = runTest {
        val store = InMemoryMetadataStore(
            StoredBackupMetadata(accountSub = "sub-401", email = "a@b.com")
        )
        val auth = FakeAuthProvider(tokens = ArrayDeque(listOf("expired-token", "fresh-token")))
        val remote = FakeDriveRemoteClient().apply {
            expiredTokens.add("expired-token")
        }
        val manager = createManager(auth = auth, remote = remote, store = store)

        val uploaded = manager.backupNow()
        assertNotNull(uploaded)
        assertEquals(listOf("expired-token"), auth.clearedTokens)
        assertEquals(1, remote.files.size)
    }

    @Test
    fun restoreLatestBackup_decryptsAndRestoresDatabase() = runTest {
        val sub = "sub-restore"
        val store = InMemoryMetadataStore(StoredBackupMetadata(accountSub = sub, email = "a@b.com"))
        val plainDb = "valid-sqlite-payload".toByteArray()
        val encrypted = BackupCrypto.encrypt(plainDb, sub)

        val remote = FakeDriveRemoteClient().apply {
            seedFile("snap-latest", 5000L, encrypted)
        }
        val engine = FakeDatabaseEngine()
        val manager = createManager(store = store, remote = remote, engine = engine, nowMillis = { 12345L })

        val result = manager.restoreLatestBackup()
        assertEquals("snap-latest", result.restoredSnapshot.remoteFileId)
        assertEquals(12345L, result.restoredAtEpochMillis)
        assertArrayEquals(plainDb, engine.lastRestoredBytes)
    }

    @Test
    fun restoreLatestBackup_noBackupFound_throwsTypedExceptionAndRecordsError() = runTest {
        val store = InMemoryMetadataStore(StoredBackupMetadata(accountSub = "sub-empty", email = "a@b.com"))
        val manager = createManager(store = store)

        try {
            manager.restoreLatestBackup()
            fail("Esperava NO_BACKUP_FOUND")
        } catch (e: DomainException.BackupException) {
            assertEquals(BackupErrorKind.NO_BACKUP_FOUND, e.kind)
            assertEquals(e.message, manager.state.value.lastErrorMessage)
        }

        manager.clearError()
        assertNull(manager.state.value.lastErrorMessage)
    }

    @Test
    fun disconnectAccount_cancelsScheduleAndResetsState() = runTest {
        val store = InMemoryMetadataStore(StoredBackupMetadata(accountSub = "sub-1", email = "a@b.com"))
        val scheduler = FakeScheduler()
        val manager = createManager(store = store, scheduler = scheduler)

        manager.disconnectAccount()

        assertEquals(1, scheduler.cancelCount)
        assertNull(manager.state.value.connectedAccount)
        assertFalse(manager.state.value.isDailyScheduleActive)
        assertNull(store.read().accountSub)
    }

    @Test
    fun roomBackupSql_attachRestore_preservesIdsAndClearsLegacyLogoAndPdfPaths() {
        val tempDir = Files.createTempDirectory("gebk_restore_test_").toFile()
        try {
            val mainDbFile = File(tempDir, "main.db")
            val backupDbFile = File(tempDir, "backup.db")
            val schemaStatements = loadRoomSchemaStatements()

            // Popula banco de backup com logo_path, company_logo_path e pdf_file_path antigos
            DriverManager.getConnection("jdbc:sqlite:${backupDbFile.absolutePath}").use { backupConn ->
                backupConn.createStatement().use { st ->
                    st.execute("PRAGMA foreign_keys = ON")
                    schemaStatements.forEach { st.execute(it) }
                    st.execute(
                        "INSERT INTO company_profile VALUES (1,'Empresa Backup','68989057000107','Rua B','Manaus','69021530','0001','1234-5','Banco B','68989057000107','92991602490','/old/logo.png',100)"
                    )
                    st.execute(
                        "INSERT INTO clients VALUES (42,'Cliente Backup','03877058213','92999990000','Manaus',10,20)"
                    )
                    st.execute(
                        "INSERT INTO activities VALUES (7,'Instalação',25000,10,20)"
                    )
                    st.execute(
                        "INSERT INTO services VALUES (99,'RECIBO','2026-12-21','Obs',42,'Empresa Backup','68989057000107','Rua B','Manaus','69021530','0001','1234-5','Banco B','68989057000107','92991602490','/old/logo.png','Cliente Backup','03877058213','92999990000','Manaus',25000,'/old/recibo_99.pdf',300)"
                    )
                    st.execute(
                        "INSERT INTO service_items VALUES (501,99,7,0,'Instalação',1,25000,25000)"
                    )
                }
            }

            // Popula banco principal com dados diferentes que devem ser substituídos
            DriverManager.getConnection("jdbc:sqlite:${mainDbFile.absolutePath}").use { mainConn ->
                mainConn.createStatement().use { st ->
                    st.execute("PRAGMA foreign_keys = ON")
                    schemaStatements.forEach { st.execute(it) }
                    st.execute(
                        "INSERT INTO company_profile VALUES (1,'Empresa Antiga','11111111111111','Rua A','Manaus','69000000','0001','0000-0','Banco A','11111111111111','92900000000',NULL,1)"
                    )
                    st.execute("INSERT INTO clients VALUES (1,'Cliente Antigo','11111111111','92900000000','Manaus',1,1)")
                }

                // Executa ATTACH + transação usando exatamente RoomBackupSql
                mainConn.prepareStatement("ATTACH DATABASE ? AS backup_src").use { ps ->
                    ps.setString(1, backupDbFile.absolutePath)
                    ps.execute()
                }
                mainConn.autoCommit = false
                try {
                    mainConn.createStatement().use { st ->
                        RoomBackupSql.DELETE_STATEMENTS.forEach { st.execute(it) }
                        RoomBackupSql.RESTORE_INSERT_STATEMENTS.forEach { st.execute(it) }
                    }
                    mainConn.commit()
                } finally {
                    mainConn.autoCommit = true
                    mainConn.createStatement().use { it.execute("DETACH DATABASE backup_src") }
                }

                // Verifica restauração fiel dos IDs e limpeza de logo_path / company_logo_path / pdf_file_path
                mainConn.createStatement().use { st ->
                    st.executeQuery("SELECT company_name, logo_path FROM company_profile WHERE id = 1").use { rs ->
                        assertTrue(rs.next())
                        assertEquals("Empresa Backup", rs.getString("company_name"))
                        assertNull(rs.getString("logo_path"))
                    }
                    st.executeQuery("SELECT id, name FROM clients").use { rs ->
                        assertTrue(rs.next())
                        assertEquals(42L, rs.getLong("id"))
                        assertEquals("Cliente Backup", rs.getString("name"))
                        assertFalse(rs.next())
                    }
                    st.executeQuery("SELECT id, company_logo_path, pdf_file_path, total_amount_cents FROM services").use { rs ->
                        assertTrue(rs.next())
                        assertEquals(99L, rs.getLong("id"))
                        assertNull(rs.getString("company_logo_path"))
                        assertNull(rs.getString("pdf_file_path"))
                        assertEquals(25000L, rs.getLong("total_amount_cents"))
                    }
                    st.executeQuery("SELECT id, service_id, activity_id FROM service_items").use { rs ->
                        assertTrue(rs.next())
                        assertEquals(501L, rs.getLong("id"))
                        assertEquals(99L, rs.getLong("service_id"))
                        assertEquals(7L, rs.getLong("activity_id"))
                    }
                }
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun loadRoomSchemaStatements(): List<String> {
        val candidates = listOf(
            File("schemas/com.michaelhrq.geradorextrato.data.local.AppDatabase/1.json"),
            File("app/schemas/com.michaelhrq.geradorextrato.data.local.AppDatabase/1.json")
        )
        val schemaFile = candidates.firstOrNull { it.isFile }
            ?: error("Schema Room 1.json não encontrado")
        val json = schemaFile.readText()
        val statements = mutableListOf<String>()
        val entityRegex = Regex(""""tableName"\s*:\s*"([^"]+)"\s*,\s*"createSql"\s*:\s*"([^"]+)"""")
        for (m in entityRegex.findAll(json)) {
            val table = m.groupValues[1]
            statements += m.groupValues[2].replace("\${TABLE_NAME}", table)
        }
        return statements
    }

    private fun createManager(
        auth: FakeAuthProvider = FakeAuthProvider(),
        remote: FakeDriveRemoteClient = FakeDriveRemoteClient(),
        store: InMemoryMetadataStore = InMemoryMetadataStore(),
        engine: FakeDatabaseEngine = FakeDatabaseEngine(),
        scheduler: FakeScheduler = FakeScheduler(),
        nowMillis: () -> Long = { 1000L }
    ) = DriveBackupManagerImpl(
        authProvider = auth,
        remoteClient = remote,
        metadataStore = store,
        databaseEngine = engine,
        scheduler = scheduler,
        nowMillis = nowMillis
    )

    private class FakeAuthProvider(
        private val tokens: ArrayDeque<String> = ArrayDeque(listOf("token-1"))
    ) : GoogleAuthProvider {
        val clearedTokens = mutableListOf<String>()
        override suspend fun authorize(): AuthGrant = AuthGrant.Token(
            if (tokens.size > 1) tokens.removeFirst() else tokens.first()
        )
        override suspend fun parseConsentResult(resultCode: Int, data: Intent?): String = "consent-token"
        override suspend fun clearToken(token: String) {
            clearedTokens.add(token)
        }
    }

    private class FakeDriveRemoteClient : DriveRemoteClient {
        data class Entry(val info: BackupSnapshotInfo, val bytes: ByteArray)

        var userInfo = GoogleUserInfo("sub-default", "default@example.com", "Default")
        val files = mutableListOf<Entry>()
        val deletedIds = mutableListOf<String>()
        val expiredTokens = mutableSetOf<String>()
        private var nextSeq = 1

        fun seedFile(id: String, modifiedMillis: Long, bytes: ByteArray) {
            files.add(Entry(BackupSnapshotInfo(id, modifiedMillis, bytes.size.toLong()), bytes))
        }

        private fun checkToken(token: String) {
            if (token in expiredTokens) throw UnauthorizedTokenException("expired")
        }

        override suspend fun fetchUserInfo(accessToken: String): GoogleUserInfo {
            checkToken(accessToken)
            return userInfo
        }

        override suspend fun listBackups(accessToken: String): List<BackupSnapshotInfo> {
            checkToken(accessToken)
            return files.sortedByDescending { it.info.modifiedAtEpochMillis }.map { it.info }
        }

        override suspend fun uploadBackup(accessToken: String, encryptedBytes: ByteArray): BackupSnapshotInfo {
            checkToken(accessToken)
            val id = "uploaded-${nextSeq++}"
            val info = BackupSnapshotInfo(id, 10_000L + nextSeq, encryptedBytes.size.toLong())
            files.add(Entry(info, encryptedBytes))
            return info
        }

        override suspend fun downloadBackup(accessToken: String, fileId: String): ByteArray {
            checkToken(accessToken)
            return files.first { it.info.remoteFileId == fileId }.bytes
        }

        override suspend fun deleteFile(accessToken: String, fileId: String) {
            checkToken(accessToken)
            deletedIds.add(fileId)
            files.removeAll { it.info.remoteFileId == fileId }
        }
    }

    private class InMemoryMetadataStore(
        private var current: StoredBackupMetadata = StoredBackupMetadata()
    ) : BackupMetadataStore {
        override fun read(): StoredBackupMetadata = current
        override fun saveAccount(sub: String, email: String, displayName: String?) {
            current = current.copy(accountSub = sub, email = email, displayName = displayName, lastErrorMessage = null)
        }
        override fun saveLastLocalBackup(epochMillis: Long) {
            current = current.copy(lastLocalBackupAtEpochMillis = epochMillis, lastErrorMessage = null)
        }
        override fun saveLastError(message: String?) {
            current = current.copy(lastErrorMessage = message)
        }
        override fun clearAccount() {
            current = StoredBackupMetadata()
        }
    }

    private class FakeDatabaseEngine(
        private val snapshotToProduce: ByteArray = "snapshot-default".toByteArray()
    ) : DatabaseBackupEngine {
        var lastRestoredBytes: ByteArray? = null
        override suspend fun createConsistentSnapshot(): ByteArray = snapshotToProduce
        override suspend fun restoreFromSnapshot(snapshotBytes: ByteArray) {
            lastRestoredBytes = snapshotBytes
        }
    }

    private class FakeScheduler : DailyBackupScheduler {
        val scheduleCalls = mutableListOf<Boolean>()
        var cancelCount = 0
        override fun scheduleDaily(replaceExisting: Boolean) {
            scheduleCalls.add(replaceExisting)
        }
        override fun cancel() {
            cancelCount++
        }
    }
}
