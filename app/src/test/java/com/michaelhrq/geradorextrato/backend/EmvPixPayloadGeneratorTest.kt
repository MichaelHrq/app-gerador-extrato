package com.michaelhrq.geradorextrato.backend

import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.pix.PixPayloadRequest
import com.michaelhrq.geradorextrato.pix.impl.EmvPixPayloadGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class EmvPixPayloadGeneratorTest {
    private val gen = EmvPixPayloadGenerator()

    private fun request(amount: Long, key: String = "68.989.057/0001-07", city: String = "Manaus-AM") =
        PixPayloadRequest(key, "Silvestre Climatização", city, amount)

    @Test
    fun crc16_isoVector() {
        assertEquals("29B1", gen.computeCrc16("123456789"))
    }

    @Test
    fun payload_withAmount_matchesOfficialVector() {
        assertEquals(
            "00020126360014br.gov.bcb.pix0114689890570001075204000053039865406150.005802BR" +
                "5922SILVESTRE CLIMATIZACAO6006MANAUS62070503***6304E14F",
            gen.generatePayload(request(15000L))
        )
    }

    @Test
    fun payload_zeroAmount_omitsTag54_matchesOfficialVector() {
        val p = gen.generatePayload(request(0L))
        assertEquals(
            "00020126360014br.gov.bcb.pix0114689890570001075204000053039865802BR" +
                "5922SILVESTRE CLIMATIZACAO6006MANAUS62070503***63040B95",
            p
        )
        assertFalse(p.contains("5404"))
    }

    @Test
    fun payload_crcIsConsistent() {
        val p = gen.generatePayload(request(123456L))
        val body = p.dropLast(4)
        assertTrue(body.endsWith("6304"))
        assertEquals(gen.computeCrc16(body), p.takeLast(4))
        assertTrue(p.contains("54071234.56"))
    }

    @Test
    fun amount_formatsTwoDecimalsWithDot() {
        assertTrue(gen.generatePayload(request(5L)).contains("54040.05"))
        assertTrue(gen.generatePayload(request(100L)).contains("54041.00"))
    }

    @Test
    fun pixKey_sanitization() {
        assertEquals("a@b.com", gen.sanitizePixKey(" A@B.com "))
        assertEquals("123e4567-e89b-12d3-a456-426614174000", gen.sanitizePixKey("123E4567-E89B-12D3-A456-426614174000"))
        assertEquals("+5592991602490", gen.sanitizePixKey("+55 (92) 99160-2490"))
        assertEquals("68989057000107", gen.sanitizePixKey("68.989.057/0001-07"))
        assertEquals("52998224725", gen.sanitizePixKey("529.982.247-25"))
        assertEquals("92991602490", gen.sanitizePixKey("92991602490"))
    }

    @Test
    fun cityAndName_normalization() {
        assertEquals("MANAUS", gen.normalizeText(gen.stripStateSuffix("Manaus - AM"), 15))
        assertEquals("MANAUS", gen.normalizeText(gen.stripStateSuffix("Manaus/AM"), 15))
        assertEquals("SAO PAULO", gen.normalizeText("São Paulo", 15))
        assertEquals("ABCDEFGHIJKLMNOPQRSTUVWXY", gen.normalizeText("ABCDEFGHIJKLMNOPQRSTUVWXYZ", 25))
        assertEquals("A B", gen.normalizeText("a---b", 25))
    }

    @Test
    fun invalidInputs_throwPixGenerationException() {
        listOf(
            request(-1L),
            request(100L, key = ""),
            request(100L, key = "x".repeat(78)),
            request(100L, key = "minha chave"),
            request(100L, key = "joão@email.com"),
            request(100L, key = "+"),
            request(100L, key = "+123"),
            request(100L, key = "+55 92 abc"),
            request(100L, city = "---"),
            request(100L, city = "-AM")
        ).forEach {
            try {
                gen.generatePayload(it)
                fail("esperava PixGenerationException para $it")
            } catch (_: DomainException.PixGenerationException) {
            }
        }
    }
}