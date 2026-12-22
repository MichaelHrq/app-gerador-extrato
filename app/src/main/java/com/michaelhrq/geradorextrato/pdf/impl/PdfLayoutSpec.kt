package com.michaelhrq.geradorextrato.pdf.impl

/**
 * Especificação geométrica pura (em pontos PDF A4: 595 x 842 pt) do cabeçalho e da tabela.
 * Mantida fora de classes Android para permitir validação determinística em testes unitários JVM.
 */
internal object PdfLayoutSpec {
    const val PAGE_W = 595
    const val PAGE_H = 842
    const val MARGIN = 36f
    const val CONTENT_W = PAGE_W - (MARGIN * 2f) // 523 pt
    const val CONTENT_RIGHT = MARGIN + CONTENT_W // 559 pt
    const val BOTTOM = PAGE_H - MARGIN // 806 pt

    const val HEADER_HEIGHT = 90f
    const val HEADER_INNER_PAD = 14f
    const val HEADER_DATE_W = 114f
    const val LOGO_BOX_W = 92f
    const val LOGO_BOX_H = 62f
    const val LOGO_GAP = 14f

    const val TABLE_CELL_PAD_X = 8f

    const val COL_QTY_W = 56f
    const val COL_DESC_W = 279f
    const val COL_UNIT_W = 90f
    const val COL_TOTAL_W = 98f

    val INTER_FONT_ASSETS = listOf(
        "fonts/Inter-Regular.ttf",
        "fonts/Inter-Medium.ttf",
        "fonts/Inter-SemiBold.ttf",
        "fonts/Inter-Bold.ttf"
    )

    data class RectBounds(val left: Float, val top: Float, val width: Float, val height: Float) {
        val right: Float get() = left + width
        val bottom: Float get() = top + height
    }

    data class HeaderLayout(
        val hasLogo: Boolean,
        val logoBox: RectBounds?,
        val companyLeft: Float,
        val companyWidth: Float,
        val dateDividerX: Float,
        val dateCenterX: Float
    ) {
        val companyRight: Float get() = companyLeft + companyWidth
    }

    data class ColumnSpan(val left: Float, val width: Float) {
        val right: Float get() = left + width
        val centerX: Float get() = left + width / 2f
    }

    data class TableLayout(
        val qty: ColumnSpan,
        val description: ColumnSpan,
        val unitPrice: ColumnSpan,
        val lineTotal: ColumnSpan,
        val descriptionTextLeft: Float,
        val descriptionTextWidth: Float
    ) {
        val descriptionTextRight: Float get() = descriptionTextLeft + descriptionTextWidth
        val allColumns: List<ColumnSpan> get() = listOf(qty, description, unitPrice, lineTotal)
    }

    fun computeHeaderLayout(hasLogo: Boolean, top: Float = 0f): HeaderLayout {
        val dateDividerX = CONTENT_RIGHT - HEADER_DATE_W
        val dateCenterX = dateDividerX + HEADER_DATE_W / 2f
        val companyRightLimit = dateDividerX - HEADER_INNER_PAD

        if (!hasLogo) {
            val companyLeft = MARGIN + HEADER_INNER_PAD
            return HeaderLayout(
                hasLogo = false,
                logoBox = null,
                companyLeft = companyLeft,
                companyWidth = companyRightLimit - companyLeft,
                dateDividerX = dateDividerX,
                dateCenterX = dateCenterX
            )
        }

        val logoLeft = MARGIN + HEADER_INNER_PAD
        val logoTop = top + (HEADER_HEIGHT - LOGO_BOX_H) / 2f
        val companyLeft = logoLeft + LOGO_BOX_W + LOGO_GAP
        return HeaderLayout(
            hasLogo = true,
            logoBox = RectBounds(logoLeft, logoTop, LOGO_BOX_W, LOGO_BOX_H),
            companyLeft = companyLeft,
            companyWidth = companyRightLimit - companyLeft,
            dateDividerX = dateDividerX,
            dateCenterX = dateCenterX
        )
    }

    fun computeTableLayout(): TableLayout {
        val qty = ColumnSpan(MARGIN, COL_QTY_W)
        val desc = ColumnSpan(qty.right, COL_DESC_W)
        val unit = ColumnSpan(desc.right, COL_UNIT_W)
        val total = ColumnSpan(unit.right, COL_TOTAL_W)
        val descTextLeft = desc.left + TABLE_CELL_PAD_X
        val descTextWidth = desc.width - (TABLE_CELL_PAD_X * 2f)
        return TableLayout(
            qty = qty,
            description = desc,
            unitPrice = unit,
            lineTotal = total,
            descriptionTextLeft = descTextLeft,
            descriptionTextWidth = descTextWidth
        )
    }
}
