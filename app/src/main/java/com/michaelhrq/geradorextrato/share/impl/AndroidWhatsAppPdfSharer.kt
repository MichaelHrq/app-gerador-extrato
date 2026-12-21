package com.michaelhrq.geradorextrato.share.impl

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.model.ServiceRecord
import com.michaelhrq.geradorextrato.share.ShareTargetUsed
import com.michaelhrq.geradorextrato.share.WhatsAppPdfSharer
import java.io.File

/** Resolve a `content://` URI segura (somente o PDF informado) via `FileProvider`. */
internal fun pdfUriFor(context: Context, pdfFile: File): Uri {
    if (!pdfFile.exists() || pdfFile.length() == 0L) {
        throw DomainException.PdfShareException("O arquivo PDF não foi encontrado. Gere o documento novamente.")
    }
    return try {
        FileProvider.getUriForFile(context, context.packageName + WhatsAppPdfSharer.FILE_PROVIDER_AUTHORITY_SUFFIX, pdfFile)
    } catch (e: IllegalArgumentException) {
        throw DomainException.PdfShareException("O arquivo PDF está fora das pastas permitidas para compartilhamento.", e)
    }
}

/**
 * Compartilhamento nativo gratuito: `ACTION_SEND` + `FileProvider`.
 * Ordem: WhatsApp (`com.whatsapp`), WhatsApp Business (`com.whatsapp.w4b`), depois o Share Sheet do Android.
 */
class AndroidWhatsAppPdfSharer(private val context: Context) : WhatsAppPdfSharer {

    override fun sharePdf(pdfFile: File, service: ServiceRecord): ShareTargetUsed {
        val uri = pdfUriFor(context, pdfFile)
        val text = "${service.documentType.displayLabel} - ${service.companySnapshot.companyName}"

        fun baseIntent() = Intent(Intent.ACTION_SEND).apply {
            type = WhatsAppPdfSharer.PDF_MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            clipData = ClipData.newRawUri(pdfFile.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val candidates = listOf(
            WhatsAppPdfSharer.WHATSAPP_PACKAGE to ShareTargetUsed.WHATSAPP_DIRECT,
            WhatsAppPdfSharer.WHATSAPP_BUSINESS_PACKAGE to ShareTargetUsed.WHATSAPP_BUSINESS
        )
        for ((pkg, target) in candidates) {
            try {
                context.startActivity(baseIntent().setPackage(pkg))
                return target
            } catch (_: ActivityNotFoundException) {
                // Pacote não instalado: tenta o próximo candidato.
            }
        }

        return try {
            val chooser = Intent.createChooser(baseIntent(), "Compartilhar PDF").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            ShareTargetUsed.SYSTEM_CHOOSER
        } catch (e: ActivityNotFoundException) {
            throw DomainException.PdfShareException("Nenhum aplicativo disponível para compartilhar o PDF.", e)
        }
    }
}
