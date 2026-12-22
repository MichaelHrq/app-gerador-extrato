package com.michaelhrq.geradorextrato.backup.impl

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.michaelhrq.geradorextrato.backup.DriveBackupContract
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.error.DomainException.BackupErrorKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

internal sealed interface AuthGrant {
    data class Token(val accessToken: String) : AuthGrant
    data class NeedsConsent(val intentSender: IntentSender) : AuthGrant
}

internal interface GoogleAuthProvider {
    suspend fun authorize(): AuthGrant
    suspend fun parseConsentResult(resultCode: Int, data: Intent?): String
    suspend fun clearToken(token: String)
}

/**
 * Integração com Google Identity Services (`AuthorizationClient`) solicitando apenas
 * `drive.appdata`, `openid` e `email`, com tradução clara de `OAUTH_NOT_CONFIGURED` sem crash.
 */
internal class PlayServicesGoogleAuthProvider(
    private val context: Context
) : GoogleAuthProvider {

    private val authClient by lazy { Identity.getAuthorizationClient(context.applicationContext) }

    private fun buildRequest(): AuthorizationRequest =
        AuthorizationRequest.builder()
            .setRequestedScopes(
                listOf(
                    Scope(DriveBackupContract.DRIVE_APPDATA_SCOPE),
                    Scope(DriveBackupContract.OPENID_SCOPE),
                    Scope(DriveBackupContract.EMAIL_SCOPE)
                )
            )
            .build()

    override suspend fun authorize(): AuthGrant {
        val result = try {
            authClient.authorize(buildRequest()).await()
        } catch (e: ApiException) {
            throw mapApiException(e)
        } catch (e: Exception) {
            throw DomainException.BackupException(
                kind = BackupErrorKind.NETWORK_ERROR,
                reason = "Não foi possível iniciar a autorização com o Google.",
                cause = e
            )
        }

        if (result.hasResolution()) {
            val sender = result.pendingIntent?.intentSender
                ?: throw DomainException.BackupException(
                    kind = BackupErrorKind.AUTH_REQUIRED,
                    reason = "Não foi possível abrir a tela de permissão do Google."
                )
            return AuthGrant.NeedsConsent(sender)
        }

        val token = result.accessToken?.takeIf { it.isNotBlank() }
            ?: throw DomainException.BackupException(
                kind = BackupErrorKind.AUTH_REQUIRED,
                reason = "Token de acesso do Google não retornado. Tente conectar novamente."
            )
        return AuthGrant.Token(token)
    }

    override suspend fun parseConsentResult(resultCode: Int, data: Intent?): String {
        if (resultCode != Activity.RESULT_OK || data == null) {
            throw DomainException.BackupException(
                kind = BackupErrorKind.CANCELLED,
                reason = "Conexão com a conta Google cancelada."
            )
        }
        val result = try {
            authClient.getAuthorizationResultFromIntent(data)
        } catch (e: ApiException) {
            throw mapApiException(e)
        } catch (e: Exception) {
            throw DomainException.BackupException(
                kind = BackupErrorKind.AUTH_REQUIRED,
                reason = "Não foi possível concluir a autorização com o Google.",
                cause = e
            )
        }

        return result.accessToken?.takeIf { it.isNotBlank() }
            ?: throw DomainException.BackupException(
                kind = BackupErrorKind.AUTH_REQUIRED,
                reason = "Token de acesso não concedido pelo Google."
            )
    }

    override suspend fun clearToken(token: String) {
        if (token.isBlank()) return
        withContext(Dispatchers.IO) {
            runCatching {
                GoogleAuthUtil.clearToken(context.applicationContext, token)
            }
        }
    }

    private fun mapApiException(e: ApiException): DomainException.BackupException =
        when (e.statusCode) {
            CommonStatusCodes.DEVELOPER_ERROR -> DomainException.BackupException(
                kind = BackupErrorKind.OAUTH_NOT_CONFIGURED,
                reason = "Login Google indisponível para a assinatura atual deste APK " +
                    "(verifique o OAuth Client ID Android no Google Cloud).",
                cause = e
            )
            CommonStatusCodes.CANCELED -> DomainException.BackupException(
                kind = BackupErrorKind.CANCELLED,
                reason = "Conexão com a conta Google cancelada.",
                cause = e
            )
            CommonStatusCodes.NETWORK_ERROR,
            CommonStatusCodes.TIMEOUT -> DomainException.BackupException(
                kind = BackupErrorKind.NETWORK_ERROR,
                reason = "Sem conexão com o Google. Verifique sua internet e tente novamente.",
                cause = e
            )
            CommonStatusCodes.SIGN_IN_REQUIRED,
            CommonStatusCodes.RESOLUTION_REQUIRED -> DomainException.BackupException(
                kind = BackupErrorKind.AUTH_REQUIRED,
                reason = "É necessário reconectar sua conta Google nas configurações de Perfil.",
                cause = e
            )
            else -> DomainException.BackupException(
                kind = BackupErrorKind.NETWORK_ERROR,
                reason = "Falha ao autenticar com o Google (código ${e.statusCode}).",
                cause = e
            )
        }
}
