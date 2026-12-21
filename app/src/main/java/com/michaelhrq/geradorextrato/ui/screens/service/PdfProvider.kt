package com.michaelhrq.geradorextrato.ui.screens.service

import com.michaelhrq.geradorextrato.domain.model.ServiceRecord
import com.michaelhrq.geradorextrato.domain.repository.ServiceRepository
import com.michaelhrq.geradorextrato.pdf.ServicePdfGenerator
import java.io.File

/**
 * Garante que existe um PDF válido para o serviço: reaproveita o arquivo salvo ou, se tiver sido apagado
 * (ou nunca gerado), gera de novo a partir dos snapshots imutáveis e atualiza o caminho.
 */
class PdfProvider(
    private val serviceRepository: ServiceRepository,
    private val generator: ServicePdfGenerator,
    private val outputDirectory: File
) {
    suspend fun ensurePdf(record: ServiceRecord): File {
        record.pdfFilePath?.let { path ->
            val existing = File(path)
            if (existing.exists() && existing.length() > 0L) return existing
        }
        val file = generator.generatePdf(record, outputDirectory)
        serviceRepository.updateGeneratedPdfPath(record.id, file.absolutePath)
        return file
    }
}
