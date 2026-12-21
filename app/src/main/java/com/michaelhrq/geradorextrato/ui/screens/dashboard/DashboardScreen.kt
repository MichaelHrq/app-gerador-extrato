package com.michaelhrq.geradorextrato.ui.screens.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.michaelhrq.geradorextrato.domain.model.DashboardSummary
import com.michaelhrq.geradorextrato.domain.model.DocumentType
import com.michaelhrq.geradorextrato.domain.model.ServiceRecord
import com.michaelhrq.geradorextrato.ui.components.AppScaffold
import com.michaelhrq.geradorextrato.ui.components.EmptyView
import com.michaelhrq.geradorextrato.ui.components.Formatters
import com.michaelhrq.geradorextrato.ui.components.LoadStateContent
import com.michaelhrq.geradorextrato.ui.components.SectionTitle
import com.michaelhrq.geradorextrato.ui.components.SnackbarMessageEffect
import java.io.File

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onNewService: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenClients: () -> Unit,
    onOpenActivities: () -> Unit,
    onOpenServiceDetail: (Long) -> Unit,
    onOpenPdf: (File) -> Unit,
    onSharePdf: (File, ServiceRecord) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val busyServiceId by viewModel.busyServiceId.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LifecycleResumeEffect(Unit) {
        viewModel.refreshIfDateChanged()
        onPauseOrDispose {}
    }

    SnackbarMessageEffect(message, snackbar, viewModel::consumeMessage)

    AppScaffold(
        title = "Gerador de Extrato",
        snackbarHostState = snackbar,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewService,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Novo serviço") }
            )
        }
    ) { padding ->
        LoadStateContent(state, viewModel::retry) { data ->
            LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!data.profileConfigured) {
                    item(key = "profile_banner", contentType = "banner") {
                        ProfileSetupBanner(onOpenProfile = onOpenProfile)
                    }
                }

                item(key = "sales_summary", contentType = "summary") {
                    SalesSummarySection(summary = data.summary)
                }

                item(key = "shortcuts", contentType = "shortcuts") {
                    QuickShortcutsRow(
                        onOpenClients = onOpenClients,
                        onOpenActivities = onOpenActivities,
                        onOpenProfile = onOpenProfile
                    )
                }

                item(key = "history_header", contentType = "header") {
                    SectionTitle("Histórico de serviços")
                }

                if (data.history.isEmpty()) {
                    item(key = "empty_history", contentType = "empty") {
                        EmptyView(
                            title = "Nenhum serviço registrado",
                            message = "Emita seu primeiro orçamento ou recibo para vê-lo aqui.",
                            actionLabel = "Registrar serviço",
                            onAction = onNewService
                        )
                    }
                } else {
                    items(
                        items = data.history,
                        key = { it.id },
                        contentType = { "history_item" }
                    ) { record ->
                        val onCardClick = remember(record.id) { { onOpenServiceDetail(record.id) } }
                        val onCardOpenPdf = remember(record.id) {
                            { viewModel.withPdf(record) { file, _ -> onOpenPdf(file) } }
                        }
                        val onCardSharePdf = remember(record.id) {
                            { viewModel.withPdf(record) { file, rec -> onSharePdf(file, rec) } }
                        }
                        ServiceHistoryCard(
                            record = record,
                            busy = busyServiceId == record.id,
                            onClick = onCardClick,
                            onOpenPdf = onCardOpenPdf,
                            onSharePdf = onCardSharePdf
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileSetupBanner(onOpenProfile: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Configure o perfil da empresa",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                "Preencha os dados da empresa, cidade e chave PIX antes de gerar orçamentos e recibos.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Button(onClick = onOpenProfile, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Configurar agora")
            }
        }
    }
}

@Composable
private fun SalesSummarySection(summary: DashboardSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Vendas (somente Recibos)")
        Text(
            "Orçamentos ficam no histórico, mas não entram no total de vendas.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SalesMetricCard(
                title = "Hoje",
                amount = Formatters.formatCurrency(summary.todayReceiptsTotalCents),
                subtitle = receiptCountLabel(summary.todayReceiptsCount),
                modifier = Modifier.weight(1f)
            )
            SalesMetricCard(
                title = "Neste mês",
                amount = Formatters.formatCurrency(summary.monthReceiptsTotalCents),
                subtitle = receiptCountLabel(summary.monthReceiptsCount),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

private fun receiptCountLabel(count: Int): String = when (count) {
    0 -> "Nenhum recibo"
    1 -> "1 recibo"
    else -> "$count recibos"
}

@Composable
private fun SalesMetricCard(title: String, amount: String, subtitle: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "$title: $amount, $subtitle"
        },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
            Text(
                amount,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

@Composable
private fun QuickShortcutsRow(
    onOpenClients: () -> Unit,
    onOpenActivities: () -> Unit,
    onOpenProfile: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ShortcutButton("Clientes", Icons.Filled.People, onOpenClients, Modifier.weight(1f))
        ShortcutButton("Atividades", Icons.Filled.Build, onOpenActivities, Modifier.weight(1f))
        ShortcutButton("Empresa", Icons.Filled.Business, onOpenProfile, Modifier.weight(1f))
    }
}

@Composable
private fun ShortcutButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
private fun ServiceHistoryCard(
    record: ServiceRecord,
    busy: Boolean,
    onClick: () -> Unit,
    onOpenPdf: () -> Unit,
    onSharePdf: () -> Unit
) {
    val isReceipt = record.documentType == DocumentType.RECIBO
    val formattedDate = remember(record.serviceDate) { Formatters.formatDate(record.serviceDate) }
    val formattedTotal = remember(record.totalAmountCents) { Formatters.formatCurrency(record.totalAmountCents) }
    val itemsCountLabel = remember(record.items.size) {
        "${record.items.size} ${if (record.items.size == 1) "item" else "itens"}"
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (isReceipt) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        record.documentType.displayLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isReceipt) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    formattedDate,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        record.clientSnapshot.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        itemsCountLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    formattedTotal,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(8.dp))
                } else {
                    AssistChip(
                        onClick = onOpenPdf,
                        label = { Text("Abrir PDF") },
                        leadingIcon = { Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        colors = AssistChipDefaults.assistChipColors()
                    )
                    Spacer(Modifier.size(8.dp))
                    AssistChip(
                        onClick = onSharePdf,
                        label = { Text("WhatsApp") },
                        leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        colors = AssistChipDefaults.assistChipColors()
                    )
                }
            }
        }
    }
}
