package com.michaelhrq.geradorextrato.share.impl

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.share.WhatsAppPdfSharer
import java.io.File

/** Abre o PDF gerado no leitor de PDF instalado (`ACTION_VIEW` + `FileProvider`). */
class AndroidPdfViewer(private val context: Context) {

    fun open(pdfFile: File) {
        val uri = pdfUriFor(context, pdfFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, WhatsAppPdfSharer.PDF_MIME_TYPE)
            clipData = ClipData.newRawUri(pdfFile.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            throw DomainException.PdfShareException(
                "Nenhum aplicativo para abrir PDF foi encontrado. Use \"Enviar por WhatsApp\" ou instale um leitor de PDF.", e
            )
        }
    }
}
