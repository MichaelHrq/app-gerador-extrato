package com.michaelhrq.geradorextrato.share

import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.model.ServiceRecord
import java.io.File

/**
 * Canal efetivamente acionado ao compartilhar o PDF no dispositivo Android.
 */
enum class ShareTargetUsed {
    /** Pacote `com.whatsapp` encontrado e acionado diretamente. */
    WHATSAPP_DIRECT,

    /** Pacote `com.whatsapp.w4b` (WhatsApp Business) encontrado e acionado diretamente. */
    WHATSAPP_BUSINESS,

    /** Fallback nativo `Intent.createChooser` quando nenhum pacote WhatsApp está instalado. */
    SYSTEM_CHOOSER
}

/**
 * Contrato de compartilhamento nativo gratuito do PDF A4 via Android `Intent.ACTION_SEND` + `FileProvider`.
 * Implementado pelo Front-end (Issue #3).
 */
interface WhatsAppPdfSharer {

    /**
     * Autoridade padrão do `FileProvider` declarada no `AndroidManifest.xml`.
     */
    companion object {
        const val FILE_PROVIDER_AUTHORITY_SUFFIX = ".fileprovider"
        const val WHATSAPP_PACKAGE = "com.whatsapp"
        const val WHATSAPP_BUSINESS_PACKAGE = "com.whatsapp.w4b"
        const val PDF_MIME_TYPE = "application/pdf"
    }

    /**
     * Expõe [pdfFile] com permissão temporária de leitura (`FLAG_GRANT_READ_URI_PERMISSION`)
     * e dispara o compartilhamento priorizando WhatsApp / WhatsApp Business, com fallback para o chooser do sistema.
     *
     * @throws DomainException.PdfShareException se [pdfFile] não existir, estiver fora dos caminhos do `FileProvider`
     *                                           ou não houver Activity disponível para receber o Intent.
     */
    fun sharePdf(
        pdfFile: File,
        service: ServiceRecord
    ): ShareTargetUsed
}
