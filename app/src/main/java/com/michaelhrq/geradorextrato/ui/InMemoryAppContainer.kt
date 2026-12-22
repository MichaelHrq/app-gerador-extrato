package com.michaelhrq.geradorextrato.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.michaelhrq.geradorextrato.backup.DriveBackupManager
import com.michaelhrq.geradorextrato.di.AppContainer
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.model.ServiceRecord
import com.michaelhrq.geradorextrato.domain.repository.ActivityRepository
import com.michaelhrq.geradorextrato.domain.repository.ClientRepository
import com.michaelhrq.geradorextrato.domain.repository.CompanyProfileRepository
import com.michaelhrq.geradorextrato.domain.repository.ServiceRepository
import com.michaelhrq.geradorextrato.pdf.ServicePdfGenerator
import com.michaelhrq.geradorextrato.pix.PixPayloadGenerator
import com.michaelhrq.geradorextrato.pix.PixPayloadRequest
import com.michaelhrq.geradorextrato.pix.QrCodeBitmapGenerator
import java.io.File
import java.io.IOException

/**
 * Fallback de [AppContainer] usado quando nenhum `AppContainerFactory` é encontrado via `ServiceLoader`
 * (branch #3 isolada). Dados vivem só na memória do processo e o PDF é um documento simples de pré-visualização,
 * NÃO o layout final do Back-end (#2).
 */
class InMemoryAppContainer : AppContainer {
    private val clients = InMemoryClientRepository()
    override val companyProfileRepository: CompanyProfileRepository = InMemoryCompanyProfileRepository()
    override val clientRepository: ClientRepository = clients
    override val activityRepository: ActivityRepository = InMemoryActivityRepository()
    override val serviceRepository: ServiceRepository =
        InMemoryServiceRepository(companyProfileRepository, clientRepository, clients)

    override val pixPayloadGenerator: PixPayloadGenerator = object : PixPayloadGenerator {
        override fun generatePayload(request: PixPayloadRequest): String = "PREVIEW-${request.pixKey}"
        override fun computeCrc16(payloadWithCrcHeader: String): String = "0000"
    }

    override val qrCodeBitmapGenerator: QrCodeBitmapGenerator = object : QrCodeBitmapGenerator {
        override fun generateQrCodeBitmap(content: String, sizePx: Int): Bitmap =
            Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    }

    override val servicePdfGenerator: ServicePdfGenerator = PreviewPdfGenerator()
    override val driveBackupManager: DriveBackupManager = DriveBackupManager.Disabled
}

private class PreviewPdfGenerator : ServicePdfGenerator {
    override suspend fun generatePdf(service: ServiceRecord, outputDirectory: File): File {
        try {
            outputDirectory.mkdirs()
            val name = "${service.documentType.filePrefix}_${service.id}_${service.serviceDate.toString().replace("-", "")}.pdf"
            val file = File(outputDirectory, name)
            val doc = PdfDocument()
            val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
            val paint = Paint().apply { textSize = 14f }
            var y = 60f
            fun line(text: String) { page.canvas.drawText(text, 40f, y, paint); y += 22f }
            line("${service.documentType.pdfTitle} (pré-visualização) nº ${service.id}")
            line("Empresa: ${service.companySnapshot.companyName}")
            line("Cliente: ${service.clientSnapshot.name}")
            line("Data: ${service.serviceDate}")
            service.items.forEach { line("${it.quantity}x ${it.description} - ${it.lineTotalCents / 100},${(it.lineTotalCents % 100).toString().padStart(2, '0')}") }
            line("Total (centavos): ${service.totalAmountCents}")
            doc.finishPage(page)
            file.outputStream().use { doc.writeTo(it) }
            doc.close()
            return file
        } catch (e: IOException) {
            throw DomainException.PdfGenerationException("Falha ao gerar o PDF de pré-visualização.", e)
        }
    }
}
