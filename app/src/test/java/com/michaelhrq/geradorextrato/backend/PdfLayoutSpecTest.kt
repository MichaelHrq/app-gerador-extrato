package com.michaelhrq.geradorextrato.backend

import com.michaelhrq.geradorextrato.pdf.impl.PdfLayoutSpec
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfLayoutSpecTest {

    @Test
    fun tableColumns_sumToExactContentWidth_andDescriptionNeverOverlapsNeighbors() {
        val table = PdfLayoutSpec.computeTableLayout()
        val totalWidth = table.allColumns.sumOf { it.width.toDouble() }.toFloat()

        assertEquals(PdfLayoutSpec.CONTENT_W, totalWidth, 0.01f)
        assertEquals(PdfLayoutSpec.MARGIN, table.qty.left, 0.01f)
        assertEquals(PdfLayoutSpec.CONTENT_RIGHT, table.lineTotal.right, 0.01f)

        // Descrição fica estritamente dentro da sua coluna, com folga em relação a QUANTIDADE e VL. UNIT
        assertTrue(table.descriptionTextLeft > table.qty.right)
        assertTrue(table.descriptionTextRight < table.unitPrice.left)
        assertTrue(table.descriptionTextWidth > 200f)
    }

    @Test
    fun headerWithoutLogo_expandsCompanyFromLeftMarginWithoutEmptySlot() {
        val withoutLogo = PdfLayoutSpec.computeHeaderLayout(hasLogo = false)
        val withLogo = PdfLayoutSpec.computeHeaderLayout(hasLogo = true)

        assertNull(withoutLogo.logoBox)
        assertEquals(PdfLayoutSpec.MARGIN + PdfLayoutSpec.HEADER_INNER_PAD, withoutLogo.companyLeft, 0.01f)
        assertTrue(withoutLogo.companyWidth > withLogo.companyWidth + PdfLayoutSpec.LOGO_BOX_W)
        assertTrue(withoutLogo.companyRight < withoutLogo.dateDividerX)
    }

    @Test
    fun headerWithLogo_keepsLogoAndCompanyDisjointAndInsideCard() {
        val withLogo = PdfLayoutSpec.computeHeaderLayout(hasLogo = true, top = 50f)
        val logoBox = withLogo.logoBox

        assertNotNull(logoBox)
        assertTrue(logoBox!!.left >= PdfLayoutSpec.MARGIN)
        assertTrue(logoBox.right < withLogo.companyLeft)
        assertTrue(withLogo.companyRight < withLogo.dateDividerX)
    }

    @Test
    fun interFontAssets_existAndHaveValidTrueTypeHeader() {
        val assetsRoot = listOf(
            File("src/main/assets"),
            File("app/src/main/assets")
        ).firstOrNull { it.isDirectory }
        assertNotNull("Pasta src/main/assets não encontrada", assetsRoot)

        for (relativePath in PdfLayoutSpec.INTER_FONT_ASSETS) {
            val fontFile = File(assetsRoot!!, relativePath)
            assertTrue("Arquivo de fonte ausente: ${fontFile.path}", fontFile.isFile)
            assertTrue("Arquivo de fonte vazio: ${fontFile.path}", fontFile.length() > 10_000L)

            val header = fontFile.inputStream().use { input ->
                ByteArray(4).also { input.read(it) }
            }
            val isTrueType = header[0] == 0x00.toByte() &&
                header[1] == 0x01.toByte() &&
                header[2] == 0x00.toByte() &&
                header[3] == 0x00.toByte()
            assertTrue("Cabeçalho TrueType inválido em ${fontFile.name}", isTrueType)
        }
    }
}
