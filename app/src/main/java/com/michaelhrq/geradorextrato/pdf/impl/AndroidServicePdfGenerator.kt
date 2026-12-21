package com.michaelhrq.geradorextrato.pdf.impl

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.model.ServiceRecord
import com.michaelhrq.geradorextrato.pdf.ServicePdfGenerator
import com.michaelhrq.geradorextrato.pix.PixPayloadGenerator
import com.michaelhrq.geradorextrato.pix.PixPayloadRequest
import com.michaelhrq.geradorextrato.pix.QrCodeBitmapGenerator
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Gerador de PDF A4 (595x842 pt) com tipografia Inter embutida, layout corporativo limpo,
 * logo condicional (sem espaço vazio quando ausente) e QR Code PIX estático (sem data de vencimento).
 */
class AndroidServicePdfGenerator(
    private val pixPayloadGenerator: PixPayloadGenerator,
    private val qrCodeBitmapGenerator: QrCodeBitmapGenerator,
    private val context: Context? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ServicePdfGenerator {

    private val fonts: PdfFonts by lazy { loadFonts(context) }

    override suspend fun generatePdf(service: ServiceRecord, outputDirectory: File): File =
        withContext(ioDispatcher) {
            val target = prepareTarget(service, outputDirectory)
            // Gera o QR antes de abrir o documento: falha de PIX não deixa arquivo parcial.
            val qr = buildQr(service)
            val logo = decodeLogoIfAvailable(service.companySnapshot.logoPath)
            val document = PdfDocument()
            try {
                PageRenderer(document, service, qr, logo, fonts).render()
                FileOutputStream(target).use { document.writeTo(it) }
            } catch (e: DomainException) {
                target.delete()
                throw e
            } catch (e: IOException) {
                target.delete()
                throw DomainException.PdfGenerationException("Não foi possível gravar o PDF.", e)
            } catch (e: RuntimeException) {
                target.delete()
                throw DomainException.PdfGenerationException("Falha ao renderizar o PDF.", e)
            } finally {
                document.close()
                qr.recycle()
                logo?.recycle()
            }
            target
        }

    private fun prepareTarget(service: ServiceRecord, dir: File): File {
        try {
            if (!dir.exists() && !dir.mkdirs() && !dir.exists()) {
                throw DomainException.PdfGenerationException("Não foi possível criar a pasta de PDFs.")
            }
            val file = File(dir, PdfFormatters.fileName(service))
            if (!file.canonicalPath.startsWith(dir.canonicalPath + File.separator)) {
                throw DomainException.PdfGenerationException("Caminho de saída do PDF inválido.")
            }
            return file
        } catch (e: IOException) {
            throw DomainException.PdfGenerationException("Caminho de saída do PDF inválido.", e)
        }
    }

    private fun buildQr(service: ServiceRecord): Bitmap {
        val company = service.companySnapshot
        val payload = pixPayloadGenerator.generatePayload(
            PixPayloadRequest(
                pixKey = company.pixKey,
                merchantName = company.companyName,
                merchantCity = company.city,
                amountCents = service.totalAmountCents
            )
        )
        return qrCodeBitmapGenerator.generateQrCodeBitmap(payload, 512)
    }

    /**
     * Decodifica a logo com `inSampleSize` para limitar a no máximo ~512 px (proteção contra OOM).
     * Retorna `null` se não houver caminho válido/legível — nesse caso a coluna da logo é omitida.
     */
    private fun decodeLogoIfAvailable(path: String?): Bitmap? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.isFile || !file.canRead()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > MAX_LOGO_PX || bounds.outHeight / sample > MAX_LOGO_PX) {
            sample *= 2
        }
        return BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample }
        )
    }

    private fun loadFonts(ctx: Context?): PdfFonts {
        val regular = loadTypeface(ctx, "fonts/Inter-Regular.ttf", Typeface.NORMAL)
        val medium = loadTypeface(ctx, "fonts/Inter-Medium.ttf", Typeface.NORMAL)
        val semiBold = loadTypeface(ctx, "fonts/Inter-SemiBold.ttf", Typeface.BOLD)
        val bold = loadTypeface(ctx, "fonts/Inter-Bold.ttf", Typeface.BOLD)
        return PdfFonts(regular = regular, medium = medium, semiBold = semiBold, bold = bold)
    }

    private fun loadTypeface(ctx: Context?, assetPath: String, fallbackStyle: Int): Typeface =
        try {
            ctx?.assets?.let { Typeface.createFromAsset(it, assetPath) }
                ?: Typeface.create(Typeface.SANS_SERIF, fallbackStyle)
        } catch (_: RuntimeException) {
            Typeface.create(Typeface.SANS_SERIF, fallbackStyle)
        }

    private data class PdfFonts(
        val regular: Typeface,
        val medium: Typeface,
        val semiBold: Typeface,
        val bold: Typeface
    )

    // ---------------------------------------------------------------------------------------

    private class PageRenderer(
        private val doc: PdfDocument,
        private val service: ServiceRecord,
        private val qr: Bitmap,
        private val logo: Bitmap?,
        private val fonts: PdfFonts
    ) {
        private var pageNumber = 0
        private var page: PdfDocument.Page? = null
        private var canvas: Canvas = Canvas()
        private var y = PdfLayoutSpec.MARGIN

        private val tableSpec = PdfLayoutSpec.computeTableLayout()

        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.75f
            color = BORDER_LIGHT
        }
        private val qrPaint = Paint().apply { isFilterBitmap = false }
        private val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }

        fun render() {
            newPage()
            drawTopBanner()
            drawHeaderCard()
            drawClientCard()
            drawItemsTable()
            drawNotesCard()
            drawFooterCard()
            finishPage()
        }

        // --- paginação ---

        private fun newPage() {
            pageNumber++
            val info = PdfDocument.PageInfo.Builder(
                PdfLayoutSpec.PAGE_W,
                PdfLayoutSpec.PAGE_H,
                pageNumber
            ).create()
            val started = doc.startPage(info)
            page = started
            canvas = started.canvas
            y = PdfLayoutSpec.MARGIN
        }

        private fun finishPage() {
            page?.let { doc.finishPage(it) }
            page = null
        }

        private fun ensureSpace(height: Float): Boolean {
            if (y + height <= PdfLayoutSpec.BOTTOM) return false
            finishPage()
            newPage()
            return true
        }

        // --- primitivas de desenho ---

        private fun newTextPaint(
            size: Float,
            typeface: Typeface,
            color: Int,
            align: Paint.Align = Paint.Align.LEFT
        ) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.typeface = typeface
            this.color = color
            textAlign = align
        }

        private fun ellipsized(text: String, paint: TextPaint, maxWidth: Float): String =
            TextUtils.ellipsize(text, paint, maxWidth.coerceAtLeast(1f), TextUtils.TruncateAt.END).toString()

        /**
         * Constrói [StaticLayout] sempre com `TextPaint` próprio em [Paint.Align.LEFT],
         * evitando qualquer vazamento de alinhamento (`CENTER`/`RIGHT`) de chamadas vizinhas.
         */
        private fun buildLeftLayout(
            text: String,
            size: Float,
            typeface: Typeface,
            color: Int,
            widthPx: Int,
            maxLines: Int = Int.MAX_VALUE
        ): StaticLayout {
            val leftPaint = newTextPaint(size, typeface, color, Paint.Align.LEFT)
            return StaticLayout.Builder.obtain(text, 0, text.length, leftPaint, widthPx.coerceAtLeast(1))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(false)
                .setLineSpacing(2f, 1f)
                .apply {
                    if (maxLines < Int.MAX_VALUE) {
                        setMaxLines(maxLines)
                        setEllipsize(TextUtils.TruncateAt.END)
                    }
                }
                .build()
        }

        private fun drawStaticLayout(layout: StaticLayout, left: Float, top: Float) {
            canvas.save()
            canvas.translate(left, top)
            layout.draw(canvas)
            canvas.restore()
        }

        private fun drawCard(
            left: Float,
            top: Float,
            width: Float,
            height: Float,
            bgColor: Int = SURFACE_SUBTLE,
            borderColor: Int = BORDER_LIGHT,
            radius: Float = CARD_RADIUS
        ) {
            val rect = RectF(left, top, left + width, top + height)
            fillPaint.color = bgColor
            canvas.drawRoundRect(rect, radius, radius, fillPaint)
            strokePaint.color = borderColor
            strokePaint.strokeWidth = 0.75f
            canvas.drawRoundRect(rect, radius, radius, strokePaint)
        }

        private fun drawRectBox(
            left: Float,
            top: Float,
            width: Float,
            height: Float,
            bgColor: Int? = null,
            borderColor: Int? = null
        ) {
            if (bgColor != null) {
                fillPaint.color = bgColor
                canvas.drawRect(left, top, left + width, top + height, fillPaint)
            }
            if (borderColor != null) {
                strokePaint.color = borderColor
                strokePaint.strokeWidth = 0.75f
                canvas.drawRect(left, top, left + width, top + height, strokePaint)
            }
        }

        private fun drawHLine(x1: Float, x2: Float, yPos: Float, color: Int = DIVIDER, width: Float = 0.75f) {
            strokePaint.color = color
            strokePaint.strokeWidth = width
            canvas.drawLine(x1, yPos, x2, yPos, strokePaint)
        }

        private fun drawVLine(xPos: Float, y1: Float, y2: Float, color: Int = DIVIDER, width: Float = 0.75f) {
            strokePaint.color = color
            strokePaint.strokeWidth = width
            canvas.drawLine(xPos, y1, xPos, y2, strokePaint)
        }

        // --- blocos do documento ---

        private fun drawTopBanner() {
            // Faixa superior corporativa limpa
            fillPaint.color = ACCENT_BLUE
            canvas.drawRect(PdfLayoutSpec.MARGIN, y, PdfLayoutSpec.CONTENT_RIGHT, y + 3f, fillPaint)
            y += 24f

            val titlePaint = newTextPaint(18f, fonts.bold, NAVY, Paint.Align.CENTER)
            canvas.drawText(
                service.documentType.pdfTitle,
                PdfLayoutSpec.PAGE_W / 2f,
                y,
                titlePaint
            )
            y += 14f
        }

        private fun drawHeaderCard() {
            val company = service.companySnapshot
            val top = y
            val headerH = PdfLayoutSpec.HEADER_HEIGHT
            val spec = PdfLayoutSpec.computeHeaderLayout(hasLogo = logo != null, top = top)

            drawCard(PdfLayoutSpec.MARGIN, top, PdfLayoutSpec.CONTENT_W, headerH)

            // Logo apenas quando existir e for legível — sem coluna ou borda vazia caso ausente
            if (logo != null && spec.logoBox != null) {
                drawLogo(logo, spec.logoBox)
            }

            // Dados da empresa (expandem a partir da margem esquerda quando não há logo)
            val compX = spec.companyLeft
            val compW = spec.companyWidth

            val namePaint = newTextPaint(12f, fonts.bold, NAVY)
            canvas.drawText(ellipsized(company.companyName, namePaint, compW), compX, top + 24f, namePaint)

            val metaPaint = newTextPaint(8.5f, fonts.regular, TEXT_SECONDARY)
            val phoneText = ellipsized(company.phone, metaPaint, 110f)
            val phoneWidth = metaPaint.measureText(phoneText)
            val cnpjMaxW = (compW - phoneWidth - 10f).coerceAtLeast(90f)
            canvas.drawText(ellipsized("CNPJ: ${company.cnpj}", metaPaint, cnpjMaxW), compX, top + 41f, metaPaint)

            val phoneRightPaint = newTextPaint(8.5f, fonts.medium, TEXT_SECONDARY, Paint.Align.RIGHT)
            canvas.drawText(phoneText, spec.companyRight, top + 41f, phoneRightPaint)

            val addrPaint = newTextPaint(8.5f, fonts.medium, TEXT_PRIMARY)
            canvas.drawText(
                ellipsized(PdfFormatters.addressLine(company.address, company.city), addrPaint, compW),
                compX,
                top + 58f,
                addrPaint
            )

            canvas.drawText(ellipsized("CEP: ${company.cep}", metaPaint, compW), compX, top + 74f, metaPaint)

            // Coluna direita: Data de criação (sem data de vencimento)
            drawVLine(spec.dateDividerX, top + 12f, top + headerH - 12f, DIVIDER, 0.75f)
            val dateLabelPaint = newTextPaint(8f, fonts.semiBold, ACCENT_BLUE, Paint.Align.CENTER)
            val dateValuePaint = newTextPaint(10f, fonts.bold, NAVY, Paint.Align.CENTER)
            canvas.drawText("DATA DE CRIAÇÃO", spec.dateCenterX, top + 40f, dateLabelPaint)
            canvas.drawText(
                PdfFormatters.formatDate(service.serviceDate),
                spec.dateCenterX,
                top + 57f,
                dateValuePaint
            )

            y = top + headerH + SECTION_GAP
        }

        private fun drawLogo(bmp: Bitmap, box: PdfLayoutSpec.RectBounds) {
            val scale = minOf(box.width / bmp.width, box.height / bmp.height)
            val drawW = bmp.width * scale
            val drawH = bmp.height * scale
            val l = box.left + (box.width - drawW) / 2f
            val t = box.top + (box.height - drawH) / 2f
            canvas.drawBitmap(bmp, null, RectF(l, t, l + drawW, t + drawH), logoPaint)
        }

        private fun drawClientCard() {
            val client = service.clientSnapshot
            val textWidth = (PdfLayoutSpec.CONTENT_W - 28f).toInt()
            val locLayout = buildLeftLayout(client.location, 8.5f, fonts.regular, TEXT_PRIMARY, textWidth)
            val cardHeight = maxOf(68f, 54f + locLayout.height + 12f)

            ensureSpace(cardHeight)
            val top = y
            drawCard(PdfLayoutSpec.MARGIN, top, PdfLayoutSpec.CONTENT_W, cardHeight)

            // Barra sutil de acento na lateral esquerda
            fillPaint.color = ACCENT_BLUE
            canvas.drawRoundRect(
                RectF(PdfLayoutSpec.MARGIN, top, PdfLayoutSpec.MARGIN + 3.5f, top + cardHeight),
                2f,
                2f,
                fillPaint
            )

            val x = PdfLayoutSpec.MARGIN + 14f
            val maxW = PdfLayoutSpec.CONTENT_W - 28f

            val sectionPaint = newTextPaint(7.5f, fonts.semiBold, ACCENT_BLUE)
            canvas.drawText("CLIENTE", x, top + 16f, sectionPaint)

            val namePaint = newTextPaint(10.5f, fonts.bold, TEXT_PRIMARY)
            canvas.drawText(ellipsized(client.name, namePaint, maxW), x, top + 32f, namePaint)

            val docPaint = newTextPaint(8.5f, fonts.regular, TEXT_SECONDARY)
            val taxLine = if (client.phone.isNotBlank()) {
                "CNPJ/CPF: ${client.taxId}   •   Tel: ${client.phone}"
            } else {
                "CNPJ/CPF: ${client.taxId}"
            }
            canvas.drawText(ellipsized(taxLine, docPaint, maxW), x, top + 46f, docPaint)

            drawStaticLayout(locLayout, x, top + 53f)
            y = top + cardHeight + SECTION_GAP
        }

        private fun drawTableHeader() {
            val h = 26f
            drawRectBox(PdfLayoutSpec.MARGIN, y, PdfLayoutSpec.CONTENT_W, h, bgColor = NAVY)

            val baseline = y + 16.5f
            val centerPaint = newTextPaint(8f, fonts.semiBold, WHITE, Paint.Align.CENTER)
            val leftPaint = newTextPaint(8f, fonts.semiBold, WHITE, Paint.Align.LEFT)
            val rightPaint = newTextPaint(8f, fonts.semiBold, WHITE, Paint.Align.RIGHT)

            canvas.drawText("QTD", tableSpec.qty.centerX, baseline, centerPaint)
            canvas.drawText("DESCRIÇÃO", tableSpec.descriptionTextLeft, baseline, leftPaint)
            canvas.drawText(
                "VL. UNIT.",
                tableSpec.unitPrice.right - PdfLayoutSpec.TABLE_CELL_PAD_X,
                baseline,
                rightPaint
            )
            canvas.drawText(
                "VALOR TOTAL",
                tableSpec.lineTotal.right - PdfLayoutSpec.TABLE_CELL_PAD_X,
                baseline,
                rightPaint
            )
            y += h
        }

        private fun drawItemsTable() {
            ensureSpace(26f + 26f + 30f)
            drawTableHeader()

            val qtyPaint = newTextPaint(9f, fonts.medium, TEXT_PRIMARY, Paint.Align.CENTER)
            val moneyPaint = newTextPaint(9f, fonts.regular, TEXT_PRIMARY, Paint.Align.RIGHT)
            val totalItemPaint = newTextPaint(9f, fonts.medium, TEXT_PRIMARY, Paint.Align.RIGHT)

            for ((index, item) in service.items.withIndex()) {
                val descLayout = buildLeftLayout(
                    text = item.description,
                    size = 9f,
                    typeface = fonts.regular,
                    color = TEXT_PRIMARY,
                    widthPx = tableSpec.descriptionTextWidth.toInt()
                )
                val rowH = maxOf(26f, descLayout.height + 12f)
                if (ensureSpace(rowH + 30f)) {
                    drawTableHeader()
                }

                val rowBg = if (index % 2 == 1) SURFACE_SUBTLE else WHITE
                drawRectBox(PdfLayoutSpec.MARGIN, y, PdfLayoutSpec.CONTENT_W, rowH, bgColor = rowBg)
                drawHLine(PdfLayoutSpec.MARGIN, PdfLayoutSpec.CONTENT_RIGHT, y + rowH, DIVIDER, 0.75f)
                drawVLine(PdfLayoutSpec.MARGIN, y, y + rowH, BORDER_LIGHT, 0.75f)
                drawVLine(PdfLayoutSpec.CONTENT_RIGHT, y, y + rowH, BORDER_LIGHT, 0.75f)

                val baseline = y + (rowH / 2f) + 3.2f
                canvas.drawText(item.quantity.toString(), tableSpec.qty.centerX, baseline, qtyPaint)
                drawStaticLayout(descLayout, tableSpec.descriptionTextLeft, y + (rowH - descLayout.height) / 2f)
                canvas.drawText(
                    PdfFormatters.formatCents(item.unitPriceCents),
                    tableSpec.unitPrice.right - PdfLayoutSpec.TABLE_CELL_PAD_X,
                    baseline,
                    moneyPaint
                )
                canvas.drawText(
                    PdfFormatters.formatCents(item.lineTotalCents),
                    tableSpec.lineTotal.right - PdfLayoutSpec.TABLE_CELL_PAD_X,
                    baseline,
                    totalItemPaint
                )

                y += rowH
            }

            // Linha TOTAL em destaque
            ensureSpace(32f)
            val totalH = 30f
            val labelW = tableSpec.qty.width + tableSpec.description.width + tableSpec.unitPrice.width
            drawRectBox(PdfLayoutSpec.MARGIN, y, labelW, totalH, bgColor = NAVY)
            drawRectBox(
                tableSpec.lineTotal.left,
                y,
                tableSpec.lineTotal.width,
                totalH,
                bgColor = SURFACE_HIGHLIGHT,
                borderColor = NAVY
            )

            val totalLabelPaint = newTextPaint(10f, fonts.bold, WHITE, Paint.Align.RIGHT)
            val totalValuePaint = newTextPaint(10.5f, fonts.bold, NAVY, Paint.Align.RIGHT)
            canvas.drawText(
                "TOTAL",
                tableSpec.lineTotal.left - 12f,
                y + 19f,
                totalLabelPaint
            )
            canvas.drawText(
                PdfFormatters.formatCurrency(service.totalAmountCents),
                tableSpec.lineTotal.right - PdfLayoutSpec.TABLE_CELL_PAD_X,
                y + 19f,
                totalValuePaint
            )

            y += totalH
        }

        private fun drawNotesCard() {
            val notes = service.notes?.trim()
            if (notes.isNullOrEmpty()) return

            val bodyWidth = (PdfLayoutSpec.CONTENT_W - 28f).toInt()
            val bodyLayout = buildLeftLayout(notes, 9f, fonts.regular, TEXT_PRIMARY, bodyWidth)
            val cardHeight = maxOf(50f, 26f + bodyLayout.height + 12f)

            y += 14f
            ensureSpace(cardHeight)
            val top = y
            drawCard(PdfLayoutSpec.MARGIN, top, PdfLayoutSpec.CONTENT_W, cardHeight)

            val titlePaint = newTextPaint(8f, fonts.semiBold, ACCENT_BLUE)
            canvas.drawText("OBSERVAÇÕES", PdfLayoutSpec.MARGIN + 14f, top + 17f, titlePaint)
            drawStaticLayout(bodyLayout, PdfLayoutSpec.MARGIN + 14f, top + 24f)
            y = top + cardHeight
        }

        private fun drawFooterCard() {
            val footerH = 136f
            y += SECTION_GAP
            ensureSpace(footerH)
            val top = y

            drawCard(PdfLayoutSpec.MARGIN, top, PdfLayoutSpec.CONTENT_W, footerH)

            val dividerX = PdfLayoutSpec.MARGIN + 245f
            drawVLine(dividerX, top + 14f, top + footerH - 14f, DIVIDER, 0.75f)

            // Coluna esquerda: QR Code PIX + valor total
            val qrSize = 104f
            val qrLeft = PdfLayoutSpec.MARGIN + 16f
            val qrTop = top + (footerH - qrSize) / 2f
            drawCard(qrLeft - 4f, qrTop - 4f, qrSize + 8f, qrSize + 8f, bgColor = WHITE, borderColor = DIVIDER, radius = 4f)
            canvas.drawBitmap(qr, null, RectF(qrLeft, qrTop, qrLeft + qrSize, qrTop + qrSize), qrPaint)

            val pixInfoX = qrLeft + qrSize + 14f
            val pixInfoW = dividerX - pixInfoX - 10f
            val pixTitlePaint = newTextPaint(8f, fonts.semiBold, ACCENT_BLUE)
            val pixSubPaint = newTextPaint(8f, fonts.regular, TEXT_SECONDARY)
            val pixAmountPaint = newTextPaint(10.5f, fonts.bold, NAVY)

            canvas.drawText("PAGAMENTO VIA PIX", pixInfoX, top + 46f, pixTitlePaint)
            canvas.drawText(ellipsized("Escaneie o QR Code", pixSubPaint, pixInfoW), pixInfoX, top + 62f, pixSubPaint)
            canvas.drawText(
                ellipsized(PdfFormatters.formatCurrency(service.totalAmountCents), pixAmountPaint, pixInfoW),
                pixInfoX,
                top + 82f,
                pixAmountPaint
            )

            // Coluna direita: Dados bancários
            val company = service.companySnapshot
            val bankX = dividerX + 18f
            val bankW = PdfLayoutSpec.CONTENT_RIGHT - bankX - 14f

            val bankHeaderPaint = newTextPaint(8f, fonts.semiBold, ACCENT_BLUE)
            val bankFieldPaint = newTextPaint(9.5f, fonts.medium, TEXT_PRIMARY)
            val bankPixPaint = newTextPaint(8f, fonts.regular, TEXT_SECONDARY)

            canvas.drawText("DADOS BANCÁRIOS", bankX, top + 28f, bankHeaderPaint)
            canvas.drawText(ellipsized("Agência: ${company.agency}", bankFieldPaint, bankW), bankX, top + 48f, bankFieldPaint)
            canvas.drawText(ellipsized("Conta: ${company.checkingAccount}", bankFieldPaint, bankW), bankX, top + 66f, bankFieldPaint)

            val bankNameLayout = buildLeftLayout(
                text = company.bankName,
                size = 9.5f,
                typeface = fonts.semiBold,
                color = NAVY,
                widthPx = bankW.toInt(),
                maxLines = 2
            )
            drawStaticLayout(bankNameLayout, bankX, top + 74f)

            val pixKeyY = top + 74f + bankNameLayout.height + 14f
            if (pixKeyY < top + footerH - 8f) {
                canvas.drawText(ellipsized("Chave PIX: ${company.pixKey}", bankPixPaint, bankW), bankX, pixKeyY, bankPixPaint)
            }

            y = top + footerH
        }
    }

    private companion object {
        const val MAX_LOGO_PX = 512
        const val CARD_RADIUS = 6f
        const val SECTION_GAP = 16f

        val NAVY = Color.rgb(15, 41, 66)             // #0F2942
        val ACCENT_BLUE = Color.rgb(29, 111, 165)    // #1D6FA5
        val TEXT_PRIMARY = Color.rgb(15, 23, 42)     // #0F172A
        val TEXT_SECONDARY = Color.rgb(71, 85, 105)  // #475569
        val SURFACE_SUBTLE = Color.rgb(248, 250, 252)// #F8FAFC
        val SURFACE_HIGHLIGHT = Color.rgb(239, 246, 255) // #EFF6FF
        val BORDER_LIGHT = Color.rgb(203, 213, 225)  // #CBD5E1
        val DIVIDER = Color.rgb(226, 232, 240)       // #E2E8F0
        val WHITE = Color.WHITE
    }
}
