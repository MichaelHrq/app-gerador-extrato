package com.michaelhrq.geradorextrato.ui.screens.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Importa a logo escolhida no Photo Picker: decodifica com `inSampleSize` (limite 512x512 px), recomprime em PNG
 * (<= 2 MB) e grava em `filesDir/company_logo/logo_<timestamp>.png`.
 *
 * Usa nome único (e não `logo.png` fixo) para que a pré-visualização atualize e documentos já emitidos mantenham
 * a logo da época em que foram gerados.
 */
class AndroidLogoStore(private val context: Context) : LogoStore {

    override suspend fun importLogo(sourceUri: String): String = withContext(Dispatchers.IO) {
        val uri = Uri.parse(sourceUri)
        val resolver = context.contentResolver

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: error("Não foi possível abrir a imagem selecionada.")
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) error("O arquivo selecionado não é uma imagem válida.")

        var sample = 1
        while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) sample *= 2

        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("Não foi possível ler a imagem selecionada.")

        val dir = File(context.filesDir, "company_logo").apply { mkdirs() }
        val target = File(dir, "logo_${System.currentTimeMillis()}.png")
        try {
            target.outputStream().use { decoded.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            decoded.recycle()
        }
        if (target.length() > 2L * 1024 * 1024) {
            target.delete()
            error("A imagem ficou maior que 2 MB. Escolha uma logo mais simples ou menor.")
        }
        target.absolutePath
    }
}
