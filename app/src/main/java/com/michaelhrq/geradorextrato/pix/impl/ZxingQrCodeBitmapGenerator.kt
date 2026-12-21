package com.michaelhrq.geradorextrato.pix.impl

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.pix.QrCodeBitmapGenerator

/** Converte texto em QR Code (ZXing Core) para [Bitmap] preto sobre branco. */
class ZxingQrCodeBitmapGenerator : QrCodeBitmapGenerator {

    override fun generateQrCodeBitmap(content: String, sizePx: Int): Bitmap {
        if (content.isEmpty()) throw DomainException.PixGenerationException("Conteúdo do QR Code vazio.")
        if (sizePx !in 64..2048) throw DomainException.PixGenerationException("Tamanho do QR Code inválido: $sizePx.")
        try {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1,
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val pixels = IntArray(matrix.width * matrix.height)
            for (y in 0 until matrix.height) {
                val offset = y * matrix.width
                for (x in 0 until matrix.width) {
                    pixels[offset + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
                }
            }
            return Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
        } catch (e: WriterException) {
            throw DomainException.PixGenerationException("Não foi possível gerar o QR Code.", e)
        }
    }
}