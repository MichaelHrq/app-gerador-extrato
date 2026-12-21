package com.michaelhrq.geradorextrato.pdf.impl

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
 * PDF A4 (595x842 pt) fiel a `Orcamento_Michael.pdf` e à seção 6 de ARCHITECTURE.md
 * (sem data de vencimento).
 */
class AndroidServicePdfGenerator(
    private val pixPayloadGenerator: PixPayloadGenerator,
    private val qrCodeBitmapGenerator: QrCodeBitmapGenerator,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ServicePdfGenerator {

    override suspend fun generatePdf(service: ServiceRecord, outputDirectory: File): File =
        withContext(ioDispatcher) {
            val target = prepareTarget(service, outputDirectory)
            // Gera o QR antes de abrir o documento: falha de PIX não deixa arquivo parcial.
            val qr = buildQr(service)
            val document = PdfDocument()
            try {
                PageRenderer(document, service, qr).render()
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

    // ---------------------------------------------------------------------------------------

    private class PageRenderer(
        private val doc: PdfDocument,
        private val service: ServiceRecord,
        private val qr: Bitmap
    ) {
        private var pageNumber = 0
        private var page: PdfDocument.Page? = null
        private var canvas: Canvas = Canvas()
        private var y = MARGIN

        private val regular = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        private val bold = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)

        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 1f; color = BLACK
        }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val bitmapPaint = Paint().apply { isFilterBitmap = false }
        private val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }

        fun render() {
            newPage()
            drawTitle()
            drawHeader()
            drawClient()
            drawTable()
            drawNotes()
            drawFooter()
            finishPage()
        }

        // --- páginas ---
        private fun newPage() {
            pageNumber++
            val info = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create()
            val p = doc.startPage(info)
            page = p
            canvas = p.canvas
            y = MARGIN
        }

        private fun finishPage() {
            page?.let { doc.finishPage(it) }
            page = null
        }

        private fun ensureSpace(height: Float): Boolean {
            if (y + height <= BOTTOM) return false
            finishPage()
            newPage()
            return true
        }

        // --- primitivas ---
        private fun textPaint(size: Float, isBold: Boolean, color: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            typeface = if (isBold) bold else regular
            this.color = color
        }

        private fun ellipsized(text: String, paint: TextPaint, width: Float): String =
            TextUtils.ellipsize(text, paint, width, TextUtils.TruncateAt.END).toString()

        private fun layout(text: String, paint: TextPaint, width: Int, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL) =
            StaticLayout.Builder.obtain(text, 0, text.length, paint, width).setAlignment(align).setIncludePad(false).build()

        private fun drawLayout(l: StaticLayout, x: Float, top: Float) {
            canvas.save()
            canvas.translate(x, top)
            l.draw(canvas)
            canvas.restore()
        }

        private fun text(s: String, x: Float, baseline: Float, paint: TextPaint, align: Paint.Align = Paint.Align.LEFT) {
            paint.textAlign = align
            canvas.drawText(s, x, baseline, paint)
        }

        private fun box(x: Float, top: Float, w: Float, h: Float, bg: Int? = null) {
            if (bg != null) {
                fill.color = bg
                canvas.drawRect(x, top, x + w, top + h, fill)
            }
            canvas.drawRect(x, top, x + w, top + h, stroke)
        }

        private fun vline(x: Float, top: Float, h: Float, color: Int = BLACK) {
            stroke.color = color
            canvas.drawLine(x, top, x, top + h, stroke)
            stroke.color = BLACK
        }

        // --- blocos ---
        private fun drawTitle() {
            text(service.documentType.pdfTitle, PAGE_W / 2f, 45f, textPaint(16f, true, BLUE), Paint.Align.CENTER)
            y = 63f
        }

        private fun drawHeader() {
            val c = service.companySnapshot
            val top = y
            box(MARGIN, top, CONTENT_W, 80f)
            vline(164f, top, 80f)
            vline(431f, top, 80f)

            c.logoPath?.let { drawLogo(it, MARGIN, top, 134f, 80f) }

            val x = 173f
            text(ellipsized(c.companyName, textPaint(12f, true, BLACK), 249f), x, top + 17f, textPaint(12f, true, BLACK))
            val gray = textPaint(8f, false, DARK_GRAY)
            text(ellipsized("Cnpj: ${c.cnpj}", gray, 140f), x, top + 33f, gray)
            text(ellipsized(c.phone, gray, 105f), 422f, top + 33f, gray, Paint.Align.RIGHT)
            val addrPaint = textPaint(9f, true, BLACK)
            text(ellipsized(PdfFormatters.addressLine(c.address, c.city), addrPaint, 249f), x, top + 48f, addrPaint)
            text(ellipsized("Cep: ${c.cep}", gray, 249f), x, top + 63f, gray)

            text("Data de criação", 498f, top + 35f, textPaint(9f, true, BLACK), Paint.Align.CENTER)
            text(PdfFormatters.formatDate(service.serviceDate), 498f, top + 48f, textPaint(9f, false, BLACK), Paint.Align.CENTER)
            y = top + 80f + 20f
        }

        private fun drawLogo(path: String, cellX: Float, cellTop: Float, cellW: Float, cellH: Float) {
            val file = File(path)
            if (!file.isFile || !file.canRead()) return
            val bmp = decodeLogo(file) ?: return
            try {
                val scale = minOf(110f / bmp.width, 65f / bmp.height)
                val w = bmp.width * scale
                val h = bmp.height * scale
                val l = cellX + (cellW - w) / 2f
                val t = cellTop + (cellH - h) / 2f
                canvas.drawBitmap(bmp, null, RectF(l, t, l + w, t + h), logoPaint)
            } finally {
                bmp.recycle()
            }
        }

        /** Decodifica com `inSampleSize` para nunca passar de ~512 px (proteção contra OOM). */
        private fun decodeLogo(file: File): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) sample *= 2
            return BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
        }

        private fun drawClient() {
            val cl = service.clientSnapshot
            val top = y
            val p = textPaint(9f, true, BLACK)
            val locLayout = layout(cl.location, p, 517)
            val locTop = top + 38f
            val height = maxOf(64f, locTop - top + locLayout.height + 9f)
            ensureSpace(height).let { if (it) return drawClientAt(y, height, locLayout) }
            drawClientAt(top, height, locLayout)
        }

        private fun drawClientAt(top: Float, height: Float, locLayout: StaticLayout) {
            val cl = service.clientSnapshot
            val p = textPaint(9f, true, BLACK)
            box(MARGIN, top, CONTENT_W, height)
            text(ellipsized(cl.name, p, 517f), 39f, top + 18f, p)
            text(ellipsized("CNPJ|CPF: ${cl.taxId}", p, 517f), 39f, top + 31f, p)
            drawLayout(locLayout, 39f, top + 38f)
            y = top + height + 20f
        }

        private fun drawTableHeader() {
            val p = textPaint(9f, true, WHITE)
            var x = MARGIN
            val labels = listOf("QUANTIDADE", "DESCRIÇÃO", "VL. UNIT", "VALOR TOTAL")
            for ((i, w) in COLS.withIndex()) {
                box(x, y, w, 25f, BLUE)
                text(labels[i], x + w / 2f, y + 16f, p, Paint.Align.CENTER)
                x += w
            }
            y += 25f
        }

        private fun drawTable() {
            ensureSpace(25f + 25f + 25f)
            drawTableHeader()
            val p = textPaint(9f, false, BLACK)
            for (item in service.items) {
                val l = layout(item.description, p, (COLS[1] - 10f).toInt())
                val rowH = maxOf(25f, l.height + 10f)
                if (ensureSpace(rowH + 25f)) drawTableHeader()
                var x = MARGIN
                for (w in COLS) { box(x, y, w, rowH, WHITE); x += w }
                val mid = y + rowH / 2f + 3f
                text(item.quantity.toString(), MARGIN + COLS[0] / 2f, mid, p, Paint.Align.CENTER)
                drawLayout(l, MARGIN + COLS[0] + 5f, y + (rowH - l.height) / 2f)
                text(PdfFormatters.formatCents(item.unitPriceCents), MARGIN + COLS[0] + COLS[1] + COLS[2] / 2f, mid, p, Paint.Align.CENTER)
                text(PdfFormatters.formatCents(item.lineTotalCents), MARGIN + COLS[0] + COLS[1] + COLS[2] + COLS[3] / 2f, mid, p, Paint.Align.CENTER)
                y += rowH
            }
            ensureSpace(25f)
            val labelW = COLS[0] + COLS[1] + COLS[2]
            box(MARGIN, y, labelW, 25f, BLUE)
            text("TOTAL", MARGIN + labelW / 2f, y + 17f, textPaint(12f, true, WHITE), Paint.Align.CENTER)
            box(MARGIN + labelW, y, COLS[3], 25f, WHITE)
            text(PdfFormatters.formatCurrency(service.totalAmountCents), MARGIN + labelW + COLS[3] / 2f, y + 16.5f, textPaint(10f, true, BLACK), Paint.Align.CENTER)
            y += 25f
        }

        private fun drawNotes() {
            val notes = service.notes?.trim()
            if (notes.isNullOrEmpty()) return
            val body = layout(notes, textPaint(9f, false, BLACK), 517)
            val height = maxOf(46f, 9f + 12f + 4f + body.height + 9f)
            y += 15f
            ensureSpace(height)
            val top = y
            box(MARGIN, top, CONTENT_W, height, OBS_BG)
            text("Observações:", 39f, top + 19f, textPaint(10f, true, BLUE))
            drawLayout(body, 39f, top + 25f)
            y = top + height
        }

        private fun drawFooter() {
            y += 20f
            ensureSpace(120f)
            val top = y
            canvas.drawBitmap(qr, null, RectF(99f, top, 219f, top + 120f), bitmapPaint)
            vline(308f, top, 120f, DIVIDER_GRAY)
            val c = service.companySnapshot
            text("Dados bancários", 329f, top + 25f, textPaint(12f, true, BLUE))
            val p = textPaint(11f, true, BLACK)
            text(ellipsized("Agência: ${c.agency}", p, 236f), 329f, top + 50f, p)
            text(ellipsized("Conta: ${c.checkingAccount}", p, 236f), 329f, top + 68f, p)
            val bank = StaticLayout.Builder.obtain(c.bankName, 0, c.bankName.length, p, 236)
                .setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build()
            drawLayout(bank, 329f, top + 75f)
            y = top + 120f
        }
    }

    private companion object {
        const val PAGE_W = 595
        const val PAGE_H = 842
        const val MARGIN = 30f
        const val CONTENT_W = 535f
        const val BOTTOM = 812f
        val COLS = floatArrayOf(80f, 267f, 94f, 94f)
        val BLUE = Color.rgb(41, 171, 226)
        val BLACK = Color.BLACK
        val DARK_GRAY = Color.rgb(51, 51, 51)
        val OBS_BG = Color.rgb(249, 249, 249)
        val DIVIDER_GRAY = Color.rgb(204, 204, 204)
        val WHITE = Color.WHITE
    }
}