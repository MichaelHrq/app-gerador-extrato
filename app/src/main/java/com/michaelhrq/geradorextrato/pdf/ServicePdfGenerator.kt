package com.michaelhrq.geradorextrato.pdf

import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.model.ServiceRecord
import java.io.File

/**
 * Contrato do motor de geração do documento PDF A4 (`595 x 842 pt`) fiel ao layout `Orcamento_Michael.pdf`,
 * sem data de vencimento, utilizando `android.graphics.pdf.PdfDocument`.
 *
 * Implementado pelo Back-end (Issue #2).
 */
interface ServicePdfGenerator {

    /**
     * Renderiza o [service] (usando seus snapshots imutáveis de empresa, cliente e itens, além do QR Code PIX)
     * e grava o arquivo PDF A4 dentro de [outputDirectory] (ex.: `File(context.filesDir, "pdfs")`).
     *
     * Padrão de nome seguro do arquivo gerado:
     * `<filePrefix>_<id>_<yyyyMMdd>.pdf` (ex.: `orcamento_12_20261221.pdf` ou `recibo_12_20261221.pdf`).
     *
     * @return [File] existente e não vazio pronto para visualização ou compartilhamento via `FileProvider`.
     * @throws DomainException.PdfGenerationException em caso de erro de renderização ou I/O.
     */
    suspend fun generatePdf(
        service: ServiceRecord,
        outputDirectory: File
    ): File
}
