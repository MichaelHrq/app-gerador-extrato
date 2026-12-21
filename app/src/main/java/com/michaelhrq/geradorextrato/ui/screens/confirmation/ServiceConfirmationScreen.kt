package com.michaelhrq.geradorextrato.ui.screens.confirmation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.michaelhrq.geradorextrato.domain.model.ServiceRecord
import com.michaelhrq.geradorextrato.ui.components.AppScaffold
import com.michaelhrq.geradorextrato.ui.components.Formatters
import com.michaelhrq.geradorextrato.ui.components.LabeledValue
import com.michaelhrq.geradorextrato.ui.components.SectionTitle
import com.michaelhrq.geradorextrato.ui.screens.service.ServiceFlowViewModel
import com.michaelhrq.geradorextrato.ui.screens.service.SubmitState
import java.io.File

@Composable
fun ServiceConfirmationScreen(
    viewModel: ServiceFlowViewModel,
    onBack: () -> Unit,
    onDone: () -> Unit,
    onOpenServiceDetail: (Long) -> Unit,
    onOpenPdf: (File) -> Unit,
    onSharePdf: (File, ServiceRecord) -> Unit
) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val submit by viewModel.submit.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    val isDone = submit is SubmitState.Success
    val recordAlreadySaved = (submit as? SubmitState.Error)?.recordSaved == true
    val lockEdit = isDone || recordAlreadySaved

    BackHandler(enabled = lockEdit) {
        onDone()
    }

    AppScaffold(
        title = if (isDone) "Documento gerado" else "Confirmar dados",
        onBack = if (lockEdit) onDone else onBack,
        snackbarHostState = snackbar
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (val current = submit) {
                is SubmitState.Success -> {
                    SuccessCard(
                        record = current.record,
                        pdfFile = current.pdfFile,
                        onOpenPdf = onOpenPdf,
                        onSharePdf = onSharePdf,
                        onDone = onDone
                    )
                }

                else -> {
                    if (current is SubmitState.Error) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    if (current.recordSaved) "Serviço salvo, mas falhou ao gerar o PDF" else "Não foi possível finalizar",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(current.message, color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    }

                    Text(
                        "Revise todas as informações antes de confirmar. O PDF A4 (sem data de vencimento) será gerado somente após a sua confirmação.",
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SectionTitle("Documento")
                            LabeledValue("Tipo", form.documentType.displayLabel)
                            LabeledValue("Data", Formatters.formatDate(form.serviceDate))
                        }
                    }

                    form.companyProfile?.let { company ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                SectionTitle("Empresa")
                                LabeledValue("Nome", company.companyName)
                                LabeledValue("CNPJ", company.cnpj)
                                LabeledValue("Cidade", company.city)
                                LabeledValue("Telefone", company.phone)
                                LabeledValue("Banco", company.bankName)
                                LabeledValue("Agência", company.agency)
                                LabeledValue("Conta corrente", company.checkingAccount)
                                LabeledValue("Chave PIX", company.pixKey)
                            }
                        }
                    }

                    form.selectedClient?.let { client ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                SectionTitle("Cliente")
                                LabeledValue("Nome", client.name)
                                LabeledValue("CPF/CNPJ", client.taxId)
                                LabeledValue("Telefone", client.phone)
                                LabeledValue("Localização", client.location)
                            }
                        }
                    }

                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionTitle("Itens do serviço")
                            form.selected.forEach { item ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text(item.activity.description, fontWeight = FontWeight.Medium)
                                        Text(
                                            "${item.quantity}x ${Formatters.formatCurrency(item.activity.unitPriceCents)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        Formatters.formatCurrency(item.subtotalCents),
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(start = 12.dp)
                                    )
                                }
                            }
                            HorizontalDivider()
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Total", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    Formatters.formatCurrency(form.totalCents),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    if (form.notes.isNotBlank()) {
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                SectionTitle("Observações")
                                Text(form.notes.trim(), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }

                    val submitting = current is SubmitState.Submitting
                    val savedError = (current as? SubmitState.Error)?.takeIf { it.recordSaved }
                    if (savedError != null) {
                        Button(
                            onClick = viewModel::confirm,
                            enabled = !submitting,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text("Gerar PDF novamente")
                        }
                        savedError.savedRecordId?.let { savedId ->
                            OutlinedButton(
                                onClick = { onOpenServiceDetail(savedId) },
                                enabled = !submitting,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Abrir detalhes do serviço")
                            }
                        }
                        OutlinedButton(
                            onClick = onDone,
                            enabled = !submitting,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text("Ir para o início")
                        }
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(
                                onClick = onBack,
                                enabled = !submitting,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text("Voltar e editar")
                            }
                            Button(
                                onClick = viewModel::confirm,
                                enabled = !submitting,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                if (submitting) {
                                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                    Text("Gerando…", Modifier.padding(start = 8.dp))
                                } else {
                                    Text("Confirmar e gerar PDF")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuccessCard(
    record: ServiceRecord,
    pdfFile: File,
    onOpenPdf: (File) -> Unit,
    onSharePdf: (File, ServiceRecord) -> Unit,
    onDone: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp)
            )
            Text(
                "${record.documentType.displayLabel} salvo e PDF gerado!",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                "${record.clientSnapshot.name} • ${Formatters.formatCurrency(record.totalAmountCents)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }

    Button(
        onClick = { onSharePdf(pdfFile, record) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
        Text("Enviar por WhatsApp")
    }

    OutlinedButton(
        onClick = { onOpenPdf(pdfFile) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
        Text("Abrir PDF")
    }

    OutlinedButton(
        onClick = onDone,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Text("Voltar para o início")
    }
}
