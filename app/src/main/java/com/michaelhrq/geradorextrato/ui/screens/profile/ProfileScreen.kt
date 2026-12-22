package com.michaelhrq.geradorextrato.ui.screens.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.michaelhrq.geradorextrato.backup.BackupOperation
import com.michaelhrq.geradorextrato.backup.BackupState
import com.michaelhrq.geradorextrato.ui.components.AppScaffold
import com.michaelhrq.geradorextrato.ui.components.ErrorView
import com.michaelhrq.geradorextrato.ui.components.FormTextField
import com.michaelhrq.geradorextrato.ui.components.Formatters
import com.michaelhrq.geradorextrato.ui.components.LoadingView
import com.michaelhrq.geradorextrato.ui.components.SectionTitle
import com.michaelhrq.geradorextrato.ui.components.SnackbarMessageEffect

@Composable
fun ProfileScreen(viewModel: ProfileViewModel, onBack: () -> Unit, onSaved: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val backupState by viewModel.backupState.collectAsStateWithLifecycle()
    val backupMessage by viewModel.backupMessage.collectAsStateWithLifecycle()
    val pendingConsent by viewModel.pendingConsentIntentSender.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showRestoreConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(state.saved) {
        if (state.saved) {
            snackbar.showSnackbar("Perfil da empresa salvo.")
            viewModel.consumeSaved()
            onSaved()
        }
    }
    LaunchedEffect(state.saveError) {
        state.saveError?.let { snackbar.showSnackbar(it) }
    }
    SnackbarMessageEffect(backupMessage, snackbar, viewModel::consumeBackupMessage)

    val authLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onAuthorizationResult(result.resultCode, result.data)
    }

    LaunchedEffect(pendingConsent) {
        pendingConsent?.let { intentSender ->
            viewModel.consumePendingConsent()
            try {
                authLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
            } catch (e: Exception) {
                viewModel.onAuthorizationLaunchFailed(e)
            }
        }
    }

    AppScaffold(title = "Perfil da empresa", onBack = onBack, snackbarHostState = snackbar) { padding ->
        when {
            state.loading -> LoadingView(Modifier.padding(padding))
            state.loadError != null -> ErrorView(state.loadError!!, viewModel::load, Modifier.padding(padding))
            else -> Column(
                Modifier
                    .padding(padding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val f = state.form
                val e = state.errors
                Text(
                    "Estes dados aparecem nos documentos e no QR Code PIX. Todos os campos são obrigatórios.",
                    style = MaterialTheme.typography.bodyMedium
                )
                SectionTitle("Empresa")
                FormTextField("Nome da empresa", f.companyName, { viewModel.onFieldChange("companyName", it) }, errorText = e["companyName"])
                FormTextField(
                    "CNPJ",
                    f.cnpj,
                    { viewModel.onFieldChange("cnpj", it) },
                    errorText = e["cnpj"],
                    helperText = "Somente números (11 ou 14 dígitos).",
                    keyboardType = KeyboardType.Number
                )
                FormTextField("Endereço", f.address, { viewModel.onFieldChange("address", it) }, errorText = e["address"])
                FormTextField("Cidade", f.city, { viewModel.onFieldChange("city", it) }, errorText = e["city"], helperText = "Usada no QR Code PIX.")
                FormTextField("CEP", f.cep, { viewModel.onFieldChange("cep", it) }, errorText = e["cep"], keyboardType = KeyboardType.Number)
                FormTextField(
                    "Telefone",
                    f.phone,
                    { viewModel.onFieldChange("phone", it) },
                    errorText = e["phone"],
                    helperText = "Somente números com DDD (10 ou 11 dígitos).",
                    keyboardType = KeyboardType.Number
                )

                SectionTitle("Dados bancários e PIX")
                FormTextField("Nome do banco", f.bankName, { viewModel.onFieldChange("bankName", it) }, errorText = e["bankName"])
                FormTextField("Agência", f.agency, { viewModel.onFieldChange("agency", it) }, errorText = e["agency"])
                FormTextField("Conta corrente", f.checkingAccount, { viewModel.onFieldChange("checkingAccount", it) }, errorText = e["checkingAccount"])
                FormTextField(
                    "Chave PIX", f.pixKey, { viewModel.onFieldChange("pixKey", it) }, errorText = e["pixKey"],
                    imeAction = ImeAction.Done
                )

                Button(
                    onClick = viewModel::save,
                    enabled = !state.saving,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 48.dp)
                ) {
                    if (state.saving) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Text("Salvando…", Modifier.padding(start = 8.dp))
                    } else {
                        Text("Salvar perfil")
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

                SectionTitle("Backup no Google Drive")
                GoogleDriveBackupSection(
                    backupState = backupState,
                    onConnect = viewModel::connectGoogleDrive,
                    onBackupNow = viewModel::backupNow,
                    onRequestRestore = { showRestoreConfirm = true },
                    onDisconnect = viewModel::disconnectGoogleDrive,
                    onDismissError = viewModel::dismissBackupError
                )
            }
        }
    }

    if (showRestoreConfirm) {
        AlertDialog(
            onDismissRequest = { showRestoreConfirm = false },
            title = { Text("Restaurar último backup?") },
            text = {
                Text(
                    "Os dados atuais deste aparelho (perfil da empresa, clientes, atividades e serviços) serão substituídos pelo último backup salvo na sua conta Google. Esta ação não pode ser desfeita."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRestoreConfirm = false
                        viewModel.restoreLatestBackup()
                    }
                ) {
                    Text("Restaurar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreConfirm = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun GoogleDriveBackupSection(
    backupState: BackupState,
    onConnect: () -> Unit,
    onBackupNow: () -> Unit,
    onRequestRestore: () -> Unit,
    onDisconnect: () -> Unit,
    onDismissError: () -> Unit
) {
    val account = backupState.connectedAccount
    val busy = backupState.operationInProgress != null

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (account != null) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                    contentDescription = null,
                    tint = if (account != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (account != null) "Conta conectada" else "Backup desconectado",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (account != null) {
                        Text(
                            text = account.email,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (account == null) {
                Text(
                    text = "Salva automaticamente uma cópia criptografada dos seus clientes, atividades e serviços na pasta privada do Google Drive todos os dias por volta de 00:00.",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                Text(
                    text = if (backupState.isDailyScheduleActive) {
                        "Agendamento diário: ativo (por volta de 00:00, quando houver internet)."
                    } else {
                        "Agendamento diário: inativo."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                val localBackupText = backupState.lastLocalBackupAtEpochMillis?.let {
                    Formatters.formatDateTime(it)
                } ?: "Ainda não realizado neste aparelho"
                Text(
                    text = "Último backup deste aparelho: $localBackupText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val remoteBackupText = backupState.latestRemoteBackup?.let { snapshot ->
                    "${Formatters.formatDateTime(snapshot.modifiedAtEpochMillis)} (${Formatters.formatFileSize(snapshot.sizeBytes)})"
                } ?: "Nenhum backup encontrado na nuvem"
                Text(
                    text = "Último backup na nuvem: $remoteBackupText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            backupState.operationInProgress?.let { op ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                ) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        text = operationLabel(op),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            backupState.lastErrorMessage?.let { errorMsg ->
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                ) {
                    Text(
                        text = errorMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(
                        onClick = onDismissError,
                        enabled = !busy,
                        modifier = Modifier.heightIn(min = 40.dp)
                    ) {
                        Text("Dispensar aviso")
                    }
                }
            }

            if (account == null) {
                Button(
                    onClick = onConnect,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Conectar Google Drive")
                }
            } else {
                Button(
                    onClick = onBackupNow,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Fazer backup agora")
                }
                OutlinedButton(
                    onClick = onRequestRestore,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Restaurar último backup")
                }
                TextButton(
                    onClick = onDisconnect,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Desconectar")
                }
            }
        }
    }
}

private fun operationLabel(operation: BackupOperation): String = when (operation) {
    BackupOperation.CONNECTING -> "Conectando conta Google…"
    BackupOperation.DISCONNECTING -> "Desconectando conta Google…"
    BackupOperation.CHECKING_REMOTE -> "Verificando backups no Google Drive…"
    BackupOperation.BACKING_UP -> "Enviando backup criptografado…"
    BackupOperation.RESTORING -> "Restaurando último backup…"
}
