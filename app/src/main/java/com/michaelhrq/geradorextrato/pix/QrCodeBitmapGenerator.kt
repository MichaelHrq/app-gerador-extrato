package com.michaelhrq.geradorextrato.pix

import android.graphics.Bitmap
import com.michaelhrq.geradorextrato.domain.error.DomainException

/**
 * Contrato de renderização do payload PIX BR Code em [Bitmap] quadrado monocromático.
 * Implementado pelo Back-end (Issue #2) com ZXing Core (`QRCodeWriter`).
 */
interface QrCodeBitmapGenerator {

    /**
     * Gera um [Bitmap] quadrado (`ARGB_8888`) de dimensão [sizePx] x [sizePx] a partir do [content] EMV.
     *
     * @param content Payload PIX BR Code não vazio.
     * @param sizePx Dimensão lateral em pixels (`>= 120`, padrão `512` para alta nitidez no PDF A4).
     * @throws DomainException.PixGenerationException se [content] estiver em branco ou [sizePx] for inválido.
     */
    fun generateQrCodeBitmap(
        content: String,
        sizePx: Int = 512
    ): Bitmap
}
