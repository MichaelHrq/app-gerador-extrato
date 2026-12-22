package com.michaelhrq.geradorextrato.backup.impl

import com.michaelhrq.geradorextrato.backup.BackupSnapshotInfo
import com.michaelhrq.geradorextrato.backup.DriveBackupContract
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.error.DomainException.BackupErrorKind
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.util.UUID
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

internal data class GoogleUserInfo(
    val sub: String,
    val email: String,
    val displayName: String? = null
)

/** Sinal interno indicando resposta HTTP 401 para renovação silenciosa do token OAuth. */
internal class UnauthorizedTokenException(message: String) : Exception(message)

internal interface DriveRemoteClient {
    suspend fun fetchUserInfo(accessToken: String): GoogleUserInfo
    suspend fun listBackups(accessToken: String): List<BackupSnapshotInfo>
    suspend fun uploadBackup(accessToken: String, encryptedBytes: ByteArray): BackupSnapshotInfo
    suspend fun downloadBackup(accessToken: String, fileId: String): ByteArray
    suspend fun deleteFile(accessToken: String, fileId: String)
}

/**
 * Cliente leve da Google Drive REST API v3 (`appDataFolder`) e OIDC `userinfo`
 * usando exclusivamente `HttpsURLConnection` e `org.json` nativos do Android.
 */
internal class HttpDriveRemoteClient(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : DriveRemoteClient {

    override suspend fun fetchUserInfo(accessToken: String): GoogleUserInfo =
        withContext(ioDispatcher) {
            val conn = openConnection(USERINFO_URL, "GET", accessToken)
            try {
                val body = readResponseString(conn)
                parseUserInfoJson(body)
            } catch (e: UnauthorizedTokenException) {
                throw e
            } catch (e: DomainException.BackupException) {
                throw e
            } catch (e: IOException) {
                throw networkError("Não foi possível consultar os dados da conta Google.", e)
            } finally {
                conn.disconnect()
            }
        }

    override suspend fun listBackups(accessToken: String): List<BackupSnapshotInfo> =
        withContext(ioDispatcher) {
            val conn = openConnection(LIST_BACKUPS_URL, "GET", accessToken)
            try {
                val body = readResponseString(conn)
                parseFilesListJson(body)
            } catch (e: UnauthorizedTokenException) {
                throw e
            } catch (e: DomainException.BackupException) {
                throw e
            } catch (e: IOException) {
                throw networkError("Não foi possível listar backups no Google Drive.", e)
            } finally {
                conn.disconnect()
            }
        }

    override suspend fun uploadBackup(
        accessToken: String,
        encryptedBytes: ByteArray
    ): BackupSnapshotInfo = withContext(ioDispatcher) {
        val boundary = "gebk_${UUID.randomUUID().toString().replace("-", "")}"
        val metadataJson = JSONObject()
            .put("name", DriveBackupContract.BACKUP_FILE_NAME)
            .put("parents", org.json.JSONArray().put(DriveBackupContract.DRIVE_APPDATA_SPACE))
            .put("mimeType", DriveBackupContract.BACKUP_MIME_TYPE)
            .toString()

        val payload = buildMultipartRelatedBody(boundary, metadataJson, encryptedBytes)
        val conn = openConnection(UPLOAD_BACKUP_URL, "POST", accessToken)
        try {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            conn.setFixedLengthStreamingMode(payload.size)
            conn.outputStream.use { out ->
                out.write(payload)
                out.flush()
            }
            val body = readResponseString(conn)
            parseFileMetadataJson(JSONObject(body), fallbackSizeBytes = encryptedBytes.size.toLong())
        } catch (e: UnauthorizedTokenException) {
            throw e
        } catch (e: DomainException.BackupException) {
            throw e
        } catch (e: IOException) {
            throw networkError("Falha ao enviar backup criptografado para o Google Drive.", e)
        } catch (e: JSONException) {
            throw networkError("Resposta inesperada do Google Drive após envio do backup.", e)
        } finally {
            conn.disconnect()
        }
    }

    override suspend fun downloadBackup(accessToken: String, fileId: String): ByteArray =
        withContext(ioDispatcher) {
            val encodedId = URLEncoder.encode(fileId, Charsets.UTF_8.name())
            val url = "$DRIVE_FILES_BASE_URL/$encodedId?alt=media"
            val conn = openConnection(url, "GET", accessToken)
            try {
                readResponseBytes(conn)
            } catch (e: UnauthorizedTokenException) {
                throw e
            } catch (e: DomainException.BackupException) {
                throw e
            } catch (e: IOException) {
                throw networkError("Falha ao baixar backup do Google Drive.", e)
            } finally {
                conn.disconnect()
            }
        }

    override suspend fun deleteFile(accessToken: String, fileId: String) =
        withContext(ioDispatcher) {
            val encodedId = URLEncoder.encode(fileId, Charsets.UTF_8.name())
            val url = "$DRIVE_FILES_BASE_URL/$encodedId"
            val conn = openConnection(url, "DELETE", accessToken)
            try {
                val code = conn.responseCode
                when {
                    code in 200..299 || code == HttpURLConnection.HTTP_NOT_FOUND -> Unit
                    code == HttpURLConnection.HTTP_UNAUTHORIZED ->
                        throw UnauthorizedTokenException("Token Google expirado (HTTP 401).")
                    else -> throw networkError("Falha ao remover backup antigo (HTTP $code).", null)
                }
            } catch (e: UnauthorizedTokenException) {
                throw e
            } catch (e: DomainException.BackupException) {
                throw e
            } catch (e: IOException) {
                throw networkError("Falha de rede ao remover backup antigo.", e)
            } finally {
                conn.disconnect()
            }
        }

    private fun openConnection(url: String, method: String, accessToken: String): HttpsURLConnection {
        val connection = URL(url).openConnection() as? HttpsURLConnection
            ?: throw networkError("Conexão HTTPS obrigatória para o Google Drive.", null)
        connection.requestMethod = method
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.useCaches = false
        connection.setRequestProperty("Authorization", "Bearer $accessToken")
        connection.setRequestProperty("Accept", "application/json")
        return connection
    }

    private fun readResponseString(conn: HttpsURLConnection): String =
        readResponseBytes(conn).toString(Charsets.UTF_8)

    private fun readResponseBytes(conn: HttpsURLConnection): ByteArray {
        val code = conn.responseCode
        if (code == HttpURLConnection.HTTP_UNAUTHORIZED) {
            throw UnauthorizedTokenException("Token Google expirado ou inválido (HTTP 401).")
        }
        if (code !in 200..299) {
            val errorBody = runCatching {
                conn.errorStream?.use { it.readBytes().toString(Charsets.UTF_8) }
            }.getOrNull()?.take(200)
            throw networkError(
                "Erro na comunicação com o Google Drive (HTTP $code)" +
                    if (!errorBody.isNullOrBlank()) ": $errorBody" else ".",
                null
            )
        }
        return conn.inputStream.use { it.readBytes() }
    }

    private fun networkError(message: String, cause: Throwable?): DomainException.BackupException =
        DomainException.BackupException(BackupErrorKind.NETWORK_ERROR, message, cause)

    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000

        private const val USERINFO_URL = "https://www.googleapis.com/oauth2/v3/userinfo"
        private const val DRIVE_FILES_BASE_URL = "https://www.googleapis.com/drive/v3/files"
        private const val LIST_BACKUPS_URL =
            "https://www.googleapis.com/drive/v3/files" +
                "?spaces=appDataFolder" +
                "&q=name%3D%27${DriveBackupContract.BACKUP_FILE_NAME}%27%20and%20trashed%3Dfalse" +
                "&orderBy=modifiedTime%20desc" +
                "&pageSize=10" +
                "&fields=files(id,name,size,modifiedTime)"
        private const val UPLOAD_BACKUP_URL =
            "https://www.googleapis.com/upload/drive/v3/files" +
                "?uploadType=multipart&fields=id,name,size,modifiedTime"

        internal fun buildMultipartRelatedBody(
            boundary: String,
            metadataJson: String,
            binaryBytes: ByteArray
        ): ByteArray {
            val out = ByteArrayOutputStream(metadataJson.length + binaryBytes.size + 256)
            val part1 = buildString {
                append("--").append(boundary).append("\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(metadataJson).append("\r\n")
                append("--").append(boundary).append("\r\n")
                append("Content-Type: ").append(DriveBackupContract.BACKUP_MIME_TYPE).append("\r\n\r\n")
            }
            out.write(part1.toByteArray(Charsets.UTF_8))
            out.write(binaryBytes)
            out.write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
            return out.toByteArray()
        }

        internal fun parseUserInfoJson(jsonText: String): GoogleUserInfo {
            try {
                val obj = JSONObject(jsonText)
                val sub = obj.optString("sub", "").trim()
                val email = obj.optString("email", "").trim()
                val name = obj.optString("name", "").trim().takeIf { it.isNotEmpty() }
                if (sub.isEmpty() || email.isEmpty()) {
                    throw DomainException.BackupException(
                        kind = BackupErrorKind.AUTH_REQUIRED,
                        reason = "Não foi possível identificar a conta Google conectada."
                    )
                }
                return GoogleUserInfo(sub = sub, email = email, displayName = name)
            } catch (e: JSONException) {
                throw DomainException.BackupException(
                    kind = BackupErrorKind.NETWORK_ERROR,
                    reason = "Resposta inválida ao consultar a conta Google.",
                    cause = e
                )
            }
        }

        internal fun parseFilesListJson(jsonText: String): List<BackupSnapshotInfo> {
            try {
                val root = JSONObject(jsonText)
                val files = root.optJSONArray("files") ?: return emptyList()
                val result = ArrayList<BackupSnapshotInfo>(files.length())
                for (i in 0 until files.length()) {
                    val item = files.optJSONObject(i) ?: continue
                    val id = item.optString("id", "").trim()
                    if (id.isEmpty()) continue
                    result.add(parseFileMetadataJson(item))
                }
                return result
            } catch (e: JSONException) {
                throw DomainException.BackupException(
                    kind = BackupErrorKind.NETWORK_ERROR,
                    reason = "Resposta inválida ao listar backups do Google Drive.",
                    cause = e
                )
            }
        }

        internal fun parseFileMetadataJson(
            obj: JSONObject,
            fallbackSizeBytes: Long = 0L
        ): BackupSnapshotInfo {
            val id = obj.optString("id", "").trim()
            if (id.isEmpty()) {
                throw DomainException.BackupException(
                    kind = BackupErrorKind.NETWORK_ERROR,
                    reason = "Metadados do backup no Google Drive sem identificador."
                )
            }
            val size = obj.optString("size", "").toLongOrNull() ?: fallbackSizeBytes
            val modifiedIso = obj.optString("modifiedTime", "").trim()
            val modifiedMillis = runCatching {
                if (modifiedIso.isNotEmpty()) Instant.parse(modifiedIso).toEpochMilli() else 0L
            }.getOrDefault(0L)
            return BackupSnapshotInfo(
                remoteFileId = id,
                modifiedAtEpochMillis = modifiedMillis,
                sizeBytes = size
            )
        }
    }
}
