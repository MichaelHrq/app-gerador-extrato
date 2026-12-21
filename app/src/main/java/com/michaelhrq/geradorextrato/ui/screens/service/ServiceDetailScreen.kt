package com.michaelhrq.geradorextrato.ui.screens.service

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
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.michaelhrq.geradorextrato.domain.model.ServiceRecord
import com.michaelhrq.geradorextrato.ui.components.AppScaffold
import com.michaelhrq.geradorextrato.ui.components.Formatters
import com.michaelhrq.geradorextrato.ui.components.LabeledValue
import com.michaelhrq.geradorextrato.ui.components.LoadStateContent
import com.michaelhrq.geradorextrato.ui.components.SectionTitle
import com.michaelhrq.geradorextrato.ui.components.SnackbarMessageEffect
import java.io.File

@Composable
fun ServiceDetailScreen(
    viewModel: ServiceDetailViewModel,
    onBack: () -> Unit,
    onOpenPdf: (File) -> Unit,
    onSharePdf: (File, ServiceRecord) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pdfBusy by viewModel.pdfBusy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    SnackbarMessageEffect(message, snackbar, viewModel::consumeMessage)

    AppScaffold(title = "Detalhes do serviço", onBack = onBack, snackbarHostState = snackbar) { padding ->
        LoadStateContent(state, viewModel::load) { record ->
            Column(
                Modifier
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionTitle("Documento")
                        LabeledValue("Tipo", record.documentType.displayLabel)
                        LabeledValue("Data", Formatters.formatDate(record.serviceDate))
                    }
                }

                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionTitle("Empresa")
                        LabeledValue("Nome", record.companySnapshot.companyName)
                        LabeledValue("CNPJ", record.companySnapshot.cnpj)
                        LabeledValue("Cidade", record.companySnapshot.city)
                        LabeledValue("Chave PIX", record.companySnapshot.pixKey)
                    }
                }

                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionTitle("Cliente")
                        LabeledValue("Nome", record.clientSnapshot.name)
                        LabeledValue("CPF/CNPJ", record.clientSnapshot.taxId)
                        LabeledValue("Telefone", record.clientSnapshot.phone)
                        LabeledValue("Localização", record.clientSnapshot.location)
                    }
                }

                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("Itens")
                        record.items.forEach { item ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.description, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${item.quantity}x ${Formatters.formatCurrency(item.unitPriceCents)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(Formatters.formatCurrency(item.lineTotalCents), fontWeight = FontWeight.SemiBold)
                            }
                        }
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                Formatters.formatCurrency(record.totalAmountCents),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (!record.notes.isNullOrBlank()) {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SectionTitle("Observações")
                            Text(record.notes, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                Button(
                    onClick = { viewModel.withPdf { file, rec -> onSharePdf(file, rec) } },
                    enabled = !pdfBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    if (pdfBusy) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Text("Preparando PDF…", Modifier.padding(start = 8.dp))
                    } else {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                        Text("Enviar por WhatsApp")
                    }
                }

                OutlinedButton(
                    onClick = { viewModel.withPdf { file, _ -> onOpenPdf(file) } },
                    enabled = !pdfBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text("Abrir PDF")
                }
            }
        }
    }
}
