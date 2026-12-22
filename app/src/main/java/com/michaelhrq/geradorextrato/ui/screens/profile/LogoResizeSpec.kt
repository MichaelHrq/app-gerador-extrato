package com.michaelhrq.geradorextrato.ui.screens.profile

import kotlin.math.roundToInt

/**
 * Especificação pura para redimensionamento proporcional da logo da empresa antes de salvar em disco.
 * O bounding box padrão (300x180 px) garante nitidez no cabeçalho do PDF A4 mantendo arquivos de poucos KB.
 */
object LogoResizeSpec {

    const val MAX_WIDTH_PX = 300
    const val MAX_HEIGHT_PX = 180

    data class TargetSize(val width: Int, val height: Int)

    /**
     * Calcula dimensões finais mantendo o aspect ratio dentro de [maxWidth] x [maxHeight].
     * Imagens já menores ou iguais ao limite são mantidas intactas (não amplia nem distorce).
     */
    fun calculateTargetSize(
        srcWidth: Int,
        srcHeight: Int,
        maxWidth: Int = MAX_WIDTH_PX,
        maxHeight: Int = MAX_HEIGHT_PX
    ): TargetSize {
        require(srcWidth > 0 && srcHeight > 0) { "Dimensões de origem inválidas: ${srcWidth}x$srcHeight" }
        require(maxWidth > 0 && maxHeight > 0) { "Dimensões máximas inválidas: ${maxWidth}x$maxHeight" }

        if (srcWidth <= maxWidth && srcHeight <= maxHeight) {
            return TargetSize(srcWidth, srcHeight)
        }

        val scale = minOf(maxWidth.toDouble() / srcWidth, maxHeight.toDouble() / srcHeight)
        val targetW = (srcWidth * scale).roundToInt().coerceIn(1, maxWidth)
        val targetH = (srcHeight * scale).roundToInt().coerceIn(1, maxHeight)
        return TargetSize(targetW, targetH)
    }

    /**
     * Maior potência de 2 que mantém a imagem decodificada >= [reqWidth] x [reqHeight],
     * evitando decodificar fotos 4K inteiras na RAM antes do scale final.
     */
    fun calculateInSampleSize(srcWidth: Int, srcHeight: Int, reqWidth: Int, reqHeight: Int): Int {
        if (srcWidth <= reqWidth && srcHeight <= reqHeight) return 1
        var sample = 1
        val halfW = srcWidth / 2
        val halfH = srcHeight / 2
        while (halfW / sample >= reqWidth && halfH / sample >= reqHeight) {
            sample *= 2
        }
        return sample
    }
}
