package com.michaelhrq.geradorextrato.integration

import com.google.zxing.BarcodeFormat
import com.google.zxing.Binarizer
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.common.BitArray
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.michaelhrq.geradorextrato.pix.PixPayloadRequest
import com.michaelhrq.geradorextrato.pix.impl.EmvPixPayloadGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Testes de integração QA (#4) validando o round-trip completo EMV PIX -> matriz QR Code ZXing -> decodificação QR,
 * verificando todas as tags TLV exigidas pelo padrão BR Code do Banco Central e o CRC16-CCITT.
 */
class PixQrCodeEndToEndIntegrationTest {

    private val pixGenerator = EmvPixPayloadGenerator()

    @Test
    fun pixPayload_encodesAndDecodesViaZxingQrCode_withValidTlvAndCrc16() {
        val request = PixPayloadRequest(
            pixKey = "68.989.057/0001-07",
            merchantName = "Silvestre Climatização",
            merchantCity = "Manaus-AM",
            amountCents = 47550L
        )

        val payload = pixGenerator.generatePayload(request)
        val decoded = encodeAndDecodeQr(payload)

        assertEquals("QR Code decodificado deve ser idêntico ao payload EMV gerado", payload, decoded)

        val tags = parseTopLevelTlv(decoded)
        assertEquals("01", tags["00"])
        assertEquals("0000", tags["52"])
        assertEquals("986", tags["53"])
        assertEquals("475.50", tags["54"])
        assertEquals("BR", tags["58"])
        assertEquals("SILVESTRE CLIMATIZACAO", tags["59"])
        assertEquals("MANAUS", tags["60"])

        val merchantAccount = parseTopLevelTlv(tags["26"]!!)
        assertEquals("br.gov.bcb.pix", merchantAccount["00"])
        assertEquals("68989057000107", merchantAccount["01"])

        val additionalData = parseTopLevelTlv(tags["62"]!!)
        assertEquals("***", additionalData["05"])

        val bodyWithoutCrc = decoded.dropLast(4)
        assertTrue(bodyWithoutCrc.endsWith("6304"))
        assertEquals(pixGenerator.computeCrc16(bodyWithoutCrc), tags["63"])
    }

    @Test
    fun pixPayload_zeroAmount_roundTripsWithoutTag54() {
        val payload = pixGenerator.generatePayload(
            PixPayloadRequest(
                pixKey = "+55 (92) 99160-2490",
                merchantName = "Silvestre Climatização Ltda ME",
                merchantCity = "São Luís / MA",
                amountCents = 0L
            )
        )
        val decoded = encodeAndDecodeQr(payload)
        assertEquals(payload, decoded)

        val tags = parseTopLevelTlv(decoded)
        assertNull("Tag 54 deve ser omitida quando valor for 0,00", tags["54"])
        assertEquals("SILVESTRE CLIMATIZACAO LT", tags["59"])
        assertEquals("SAO LUIS", tags["60"])

        val merchantAccount = parseTopLevelTlv(tags["26"]!!)
        assertEquals("+5592991602490", merchantAccount["01"])
        assertEquals(pixGenerator.computeCrc16(decoded.dropLast(4)), tags["63"])
    }

    @Test
    fun pixPayload_emailAndEvpKeys_roundTripProperly() {
        val emailPayload = pixGenerator.generatePayload(
            PixPayloadRequest("Contato@Silvestre.COM.br", "Silvestre", "Manaus", 1000L)
        )
        assertEquals(emailPayload, encodeAndDecodeQr(emailPayload))
        assertEquals("contato@silvestre.com.br", parseTopLevelTlv(parseTopLevelTlv(emailPayload)["26"]!!)["01"])

        val evpPayload = pixGenerator.generatePayload(
            PixPayloadRequest("123E4567-E89B-12D3-A456-426614174000", "Silvestre", "Manaus", 9900L)
        )
        assertEquals(evpPayload, encodeAndDecodeQr(evpPayload))
        assertEquals("123e4567-e89b-12d3-a456-426614174000", parseTopLevelTlv(parseTopLevelTlv(evpPayload)["26"]!!)["01"])
    }

    private fun encodeAndDecodeQr(content: String): String {
        val size = 512
        val hints = mapOf(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
        // Decodifica diretamente a BitMatrix gerada (com detector de padrões e correção Reed-Solomon reais do ZXing)
        val bitmap = BinaryBitmap(DirectMatrixBinarizer(matrix))
        val decodeHints = mapOf(
            DecodeHintType.PURE_BARCODE to true,
            DecodeHintType.CHARACTER_SET to "UTF-8"
        )
        return QRCodeReader().decode(bitmap, decodeHints).text
    }

    private class DirectMatrixBinarizer(private val matrix: BitMatrix) :
        Binarizer(object : LuminanceSource(matrix.width, matrix.height) {
            override fun getRow(y: Int, row: ByteArray?): ByteArray = ByteArray(width)
            override fun getMatrix(): ByteArray = ByteArray(width * height)
        }) {
        override fun getBlackRow(y: Int, row: BitArray?): BitArray = matrix.getRow(y, row)
        override fun getBlackMatrix(): BitMatrix = matrix
        override fun createBinarizer(source: LuminanceSource): Binarizer = this
    }

    private fun parseTopLevelTlv(payload: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        var i = 0
        while (i < payload.length) {
            assertTrue("TLV truncado na posição $i", i + 4 <= payload.length)
            val id = payload.substring(i, i + 2)
            val len = payload.substring(i + 2, i + 4).toInt()
            val start = i + 4
            val end = start + len
            assertTrue("Valor TLV excede tamanho do payload na tag $id", end <= payload.length)
            assertFalse("Tag duplicada: $id", id in result)
            result[id] = payload.substring(start, end)
            i = end
        }
        return result
    }
}
