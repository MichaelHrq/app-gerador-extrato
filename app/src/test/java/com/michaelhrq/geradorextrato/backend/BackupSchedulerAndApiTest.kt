package com.michaelhrq.geradorextrato.backend

import com.michaelhrq.geradorextrato.backup.impl.HttpDriveRemoteClient
import com.michaelhrq.geradorextrato.backup.impl.computeInitialDelayUntilNextMidnight
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.error.DomainException.BackupErrorKind
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupSchedulerAndApiTest {

    private val manausZone = ZoneId.of("America/Manaus")

    @Test
    fun computeInitialDelayUntilNextMidnight_standardAfternoon() {
        val now = ZonedDateTime.of(2026, 12, 22, 14, 30, 0, 0, manausZone)
        val delay = computeInitialDelayUntilNextMidnight(now)
        assertEquals(Duration.ofHours(9).plusMinutes(30), delay)
    }

    @Test
    fun computeInitialDelayUntilNextMidnight_exactlyAtMidnightSchedules24Hours() {
        val now = ZonedDateTime.of(2026, 12, 22, 0, 0, 0, 0, manausZone)
        val delay = computeInitialDelayUntilNextMidnight(now)
        assertEquals(Duration.ofHours(24), delay)
    }

    @Test
    fun computeInitialDelayUntilNextMidnight_secondsBeforeMidnightClampsToOneMinute() {
        val now = ZonedDateTime.of(2026, 12, 22, 23, 59, 30, 0, manausZone)
        val delay = computeInitialDelayUntilNextMidnight(now)
        assertEquals(Duration.ofMinutes(1), delay)
    }

    @Test
    fun parseUserInfoJson_extractsSubEmailAndDisplayName() {
        val info = HttpDriveRemoteClient.parseUserInfoJson(
            """{"sub":"1122334455","email":"michael@example.com","name":"Michael Henrique"}"""
        )
        assertEquals("1122334455", info.sub)
        assertEquals("michael@example.com", info.email)
        assertEquals("Michael Henrique", info.displayName)
    }

    @Test
    fun parseUserInfoJson_missingSubThrowsAuthRequired() {
        try {
            HttpDriveRemoteClient.parseUserInfoJson("""{"email":"michael@example.com"}""")
            fail("Esperava BackupException(AUTH_REQUIRED)")
        } catch (e: DomainException.BackupException) {
            assertEquals(BackupErrorKind.AUTH_REQUIRED, e.kind)
        }
    }

    @Test
    fun parseFilesListJson_parsesSnapshotsOrderedByDrive() {
        val json = """
            {
              "files": [
                {
                  "id": "file-newest",
                  "name": "gerador_extrato_backup.db.enc",
                  "size": "4096",
                  "modifiedTime": "2026-12-22T04:00:00.000Z"
                },
                {
                  "id": "file-older",
                  "name": "gerador_extrato_backup.db.enc",
                  "size": "2048",
                  "modifiedTime": "2026-12-21T04:00:00.000Z"
                }
              ]
            }
        """.trimIndent()

        val list = HttpDriveRemoteClient.parseFilesListJson(json)
        assertEquals(2, list.size)
        assertEquals("file-newest", list[0].remoteFileId)
        assertEquals(4096L, list[0].sizeBytes)
        assertEquals(Instant.parse("2026-12-22T04:00:00.000Z").toEpochMilli(), list[0].modifiedAtEpochMillis)
        assertEquals("file-older", list[1].remoteFileId)
    }

    @Test
    fun buildMultipartRelatedBody_containsMetadataAndBinaryPayload() {
        val boundary = "test_boundary"
        val meta = """{"name":"gerador_extrato_backup.db.enc","parents":["appDataFolder"]}"""
        val payload = byteArrayOf(0x47, 0x45, 0x42, 0x4B, 0x01)

        val body = HttpDriveRemoteClient.buildMultipartRelatedBody(boundary, meta, payload)
        val asText = body.toString(Charsets.UTF_8)

        assertTrue(asText.startsWith("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n"))
        assertTrue(asText.contains(meta))
        assertTrue(asText.contains("Content-Type: application/octet-stream\r\n\r\nGEBK"))
        assertTrue(asText.endsWith("\r\n--$boundary--\r\n"))
    }
}
