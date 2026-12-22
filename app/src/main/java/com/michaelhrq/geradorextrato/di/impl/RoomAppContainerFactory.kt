package com.michaelhrq.geradorextrato.di.impl

import android.content.Context
import com.michaelhrq.geradorextrato.backup.DriveBackupManager
import com.michaelhrq.geradorextrato.backup.impl.AndroidKeyStoreBackupMetadataStore
import com.michaelhrq.geradorextrato.backup.impl.DriveBackupManagerImpl
import com.michaelhrq.geradorextrato.backup.impl.HttpDriveRemoteClient
import com.michaelhrq.geradorextrato.backup.impl.PlayServicesGoogleAuthProvider
import com.michaelhrq.geradorextrato.backup.impl.RoomDatabaseBackupEngine
import com.michaelhrq.geradorextrato.backup.impl.WorkManagerDailyBackupScheduler
import com.michaelhrq.geradorextrato.data.local.AppDatabase
import com.michaelhrq.geradorextrato.data.repository.RoomActivityRepository
import com.michaelhrq.geradorextrato.data.repository.RoomClientRepository
import com.michaelhrq.geradorextrato.data.repository.RoomCompanyProfileRepository
import com.michaelhrq.geradorextrato.data.repository.RoomServiceRepository
import com.michaelhrq.geradorextrato.di.AppContainer
import com.michaelhrq.geradorextrato.di.AppContainerFactory
import com.michaelhrq.geradorextrato.domain.repository.ActivityRepository
import com.michaelhrq.geradorextrato.domain.repository.ClientRepository
import com.michaelhrq.geradorextrato.domain.repository.CompanyProfileRepository
import com.michaelhrq.geradorextrato.domain.repository.ServiceRepository
import com.michaelhrq.geradorextrato.pdf.ServicePdfGenerator
import com.michaelhrq.geradorextrato.pdf.impl.AndroidServicePdfGenerator
import com.michaelhrq.geradorextrato.pix.PixPayloadGenerator
import com.michaelhrq.geradorextrato.pix.QrCodeBitmapGenerator
import com.michaelhrq.geradorextrato.pix.impl.EmvPixPayloadGenerator
import com.michaelhrq.geradorextrato.pix.impl.ZxingQrCodeBitmapGenerator
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Contêiner real (Room + PIX EMV + ZXing + PdfDocument + Backup Google Drive). Descoberto via `ServiceLoader`. */
class RoomAppContainer(
    database: AppDatabase,
    applicationContext: Context? = null
) : AppContainer {
    private val appContext = applicationContext?.applicationContext

    override val companyProfileRepository: CompanyProfileRepository =
        RoomCompanyProfileRepository(database.companyProfileDao())
    override val clientRepository: ClientRepository = RoomClientRepository(database.clientDao())
    override val activityRepository: ActivityRepository = RoomActivityRepository(database.activityDao())
    override val serviceRepository: ServiceRepository = RoomServiceRepository(
        database.serviceDao(), database.clientDao(), database.companyProfileDao(), database.activityDao()
    )
    override val pixPayloadGenerator: PixPayloadGenerator = EmvPixPayloadGenerator()
    override val qrCodeBitmapGenerator: QrCodeBitmapGenerator = ZxingQrCodeBitmapGenerator()
    override val servicePdfGenerator: ServicePdfGenerator =
        AndroidServicePdfGenerator(pixPayloadGenerator, qrCodeBitmapGenerator, appContext)

    override val driveBackupManager: DriveBackupManager = if (appContext != null) {
        DriveBackupManagerImpl(
            authProvider = PlayServicesGoogleAuthProvider(appContext),
            remoteClient = HttpDriveRemoteClient(),
            metadataStore = AndroidKeyStoreBackupMetadataStore(appContext),
            databaseEngine = RoomDatabaseBackupEngine(appContext, database),
            scheduler = WorkManagerDailyBackupScheduler(appContext)
        )
    } else {
        DriveBackupManager.Disabled
    }

    init {
        if (appContext != null) {
            cleanupLegacyCompanyLogoDirAsync(appContext)
        }
    }

    private fun cleanupLegacyCompanyLogoDirAsync(context: Context) {
        cleanupScope.launch {
            runCatching {
                val legacyDir = File(context.filesDir, LEGACY_LOGO_DIR_NAME)
                if (legacyDir.exists()) {
                    legacyDir.deleteRecursively()
                }
            }
        }
    }

    private companion object {
        const val LEGACY_LOGO_DIR_NAME = "company_logo"
        val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

/** Construtor vazio público, exigido pelo `ServiceLoader`. */
class RoomAppContainerFactory : AppContainerFactory {
    override fun create(applicationContext: Context): AppContainer =
        getOrCreate(applicationContext)

    companion object {
        @Volatile
        private var instance: RoomAppContainer? = null

        fun getOrCreate(applicationContext: Context): RoomAppContainer {
            val appCtx = applicationContext.applicationContext
            return instance ?: synchronized(this) {
                instance ?: RoomAppContainer(
                    database = AppDatabase.getInstance(appCtx),
                    applicationContext = appCtx
                ).also { instance = it }
            }
        }
    }
}