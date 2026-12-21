package com.michaelhrq.geradorextrato.ui.screens.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Importa a logo escolhida no Photo Picker em `Dispatchers.IO`:
 * 1. Lê apenas as dimensões (`inJustDecodeBounds`) e calcula o alvo proporcional via [LogoResizeSpec] (máx. 300x180 px).
 * 2. Decodifica já reduzida com `inSampleSize`, redimensiona exatamente com `createScaledBitmap` e recicla intermediários.
 * 3. Salva comprimida (PNG quando há transparência, JPEG 88% quando opaca) em `filesDir/company_logo/` e limpa arquivos
 *    anteriores para não acumular lixo em disco.
 */
class AndroidLogoStore(private val context: Context) : LogoStore {

    override suspend fun importLogo(sourceUri: String): String = withContext(Dispatchers.IO) {
        val uri = Uri.parse(sourceUri)
        val resolver = context.contentResolver

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: error("Não foi possível abrir a imagem selecionada.")
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            error("O arquivo selecionado não é uma imagem válida.")
        }

        val targetSize = LogoResizeSpec.calculateTargetSize(bounds.outWidth, bounds.outHeight)
        val sample = LogoResizeSpec.calculateInSampleSize(
            srcWidth = bounds.outWidth,
            srcHeight = bounds.outHeight,
            reqWidth = targetSize.width,
            reqHeight = targetSize.height
        )

        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("Não foi possível ler a imagem selecionada.")

        val finalBitmap = if (decoded.width != targetSize.width || decoded.height != targetSize.height) {
            try {
                Bitmap.createScaledBitmap(decoded, targetSize.width, targetSize.height, true)
            } finally {
                decoded.recycle()
            }
        } else {
            decoded
        }

        val dir = File(context.filesDir, "company_logo").apply { mkdirs() }
        val preserveAlpha = finalBitmap.hasAlpha()
        val ext = if (preserveAlpha) "png" else "jpg"
        val format = if (preserveAlpha) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val quality = if (preserveAlpha) 100 else 88
        val target = File(dir, "logo_${System.currentTimeMillis()}.$ext")

        try {
            target.outputStream().use { out ->
                if (!finalBitmap.compress(format, quality, out)) {
                    error("Não foi possível salvar a logo redimensionada.")
                }
            }
        } finally {
            finalBitmap.recycle()
        }

        if (target.length() > 512L * 1024) {
            target.delete()
            error("A imagem ficou muito pesada. Escolha uma logo mais simples.")
        }

        // Remove arquivos anteriores para não acumular lixo em disco.
        dir.listFiles()?.forEach { old ->
            if (old.isFile && old.name != target.name) {
                old.delete()
            }
        }

        target.absolutePath
    }
}
