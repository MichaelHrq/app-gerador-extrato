package com.michaelhrq.geradorextrato.di.impl

import android.content.Context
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

/** Contêiner real (Room + PIX EMV + ZXing + PdfDocument). Descoberto via `ServiceLoader`. */
class RoomAppContainer(
    database: AppDatabase,
    applicationContext: Context? = null
) : AppContainer {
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
        AndroidServicePdfGenerator(pixPayloadGenerator, qrCodeBitmapGenerator, applicationContext)
}

/** Construtor vazio público, exigido pelo `ServiceLoader`. */
class RoomAppContainerFactory : AppContainerFactory {
    override fun create(applicationContext: Context): AppContainer =
        RoomAppContainer(AppDatabase.getInstance(applicationContext), applicationContext)
}