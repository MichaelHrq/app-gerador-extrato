package com.michaelhrq.geradorextrato.ui.screens.service

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.michaelhrq.geradorextrato.domain.model.Client
import com.michaelhrq.geradorextrato.domain.model.DocumentType
import com.michaelhrq.geradorextrato.ui.components.AppScaffold
import com.michaelhrq.geradorextrato.ui.components.EmptyView
import com.michaelhrq.geradorextrato.ui.components.ErrorView
import com.michaelhrq.geradorextrato.ui.components.FormTextField
import com.michaelhrq.geradorextrato.ui.components.Formatters
import com.michaelhrq.geradorextrato.ui.components.LoadingView
import com.michaelhrq.geradorextrato.ui.components.SectionTitle
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServiceCreateScreen(
    viewModel: ServiceFlowViewModel,
    onBack: () -> Unit,
    onGoToProfile: () -> Unit,
    onGoToNewClient: () -> Unit,
    onGoToNewActivity: () -> Unit,
    onReview: () -> Unit
) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    var showDatePicker by remember { mutableStateOf(false) }

    val formattedTotal = remember(form.totalCents) { Formatters.formatCurrency(form.totalCents) }
    val formattedDate = remember(form.serviceDate) { Formatters.formatDate(form.serviceDate) }
    val selectedById = remember(form.selected) { form.selected.associateBy { it.activity.id } }

    AppScaffold(
        title = "Registrar serviço",
        onBack = onBack,
        bottomBar = {
            if (!form.loading && form.loadError == null) {
                Surface(tonalElevation = 4.dp, shadowElevation = 4.dp) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Total", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                formattedTotal,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Button(
                            onClick = { if (viewModel.validateForReview()) onReview() },
                            enabled = !form.profileMissing,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Finalizar serviço")
                        }
                    }
                }
            }
        }
    ) { padding ->
        when {
            form.loading -> LoadingView(Modifier.padding(padding))
            form.loadError != null -> ErrorView(form.loadError!!, viewModel::retryLoad, Modifier.padding(padding))
            else -> LazyColumn(
                modifier = Modifier
                    .padding(padding)
                    .imePadding(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (form.profileMissing) {
                    item(key = "profile_missing", contentType = "banner") {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Perfil da empresa não configurado",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    "Cadastre o perfil da empresa antes de finalizar o serviço.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Button(onClick = onGoToProfile, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text("Configurar perfil")
                                }
                            }
                        }
                    }
                }

                // 1. Tipo de documento (Radio)
                item(key = "doc_type", contentType = "doc_type") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SectionTitle("Tipo de documento")
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .selectableGroup(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            DocumentType.entries.forEach { type ->
                                Row(
                                    Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .selectable(
                                            selected = form.documentType == type,
                                            onClick = { viewModel.setDocumentType(type) },
                                            role = Role.RadioButton
                                        )
                                        .padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(selected = form.documentType == type, onClick = null)
                                    Text(
                                        type.displayLabel,
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.padding(start = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Data do serviço (padrão hoje)
                item(key = "service_date", contentType = "date") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SectionTitle("Data do serviço")
                        OutlinedButton(
                            onClick = { showDatePicker = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.CalendarToday, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                            Text(formattedDate)
                        }
                    }
                }

                // 3. Cliente (obrigatório)
                item(key = "client_selector", contentType = "client") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("Cliente")
                        if (form.clients.isEmpty()) {
                            EmptyView(
                                title = "Nenhum cliente cadastrado",
                                message = "Cadastre um cliente para selecioná-lo aqui.",
                                actionLabel = "Cadastrar cliente",
                                onAction = onGoToNewClient
                            )
                        } else {
                            ClientDropdown(
                                clients = form.clients,
                                selected = form.selectedClient,
                                errorText = form.clientError,
                                onSelect = viewModel::selectClient
                            )
                        }
                    }
                }

                // 4. Atividades (1 ou mais, com quantidade >= 1 e subtotal)
                item(key = "activities_header", contentType = "header") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SectionTitle("Atividades")
                        if (form.itemsError != null) {
                            Text(
                                form.itemsError!!,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                            )
                        }
                    }
                }

                if (form.activities.isEmpty()) {
                    item(key = "empty_activities", contentType = "empty") {
                        EmptyView(
                            title = "Nenhuma atividade cadastrada",
                            message = "Cadastre atividades no catálogo para incluir no serviço.",
                            actionLabel = "Cadastrar atividade",
                            onAction = onGoToNewActivity
                        )
                    }
                } else {
                    items(
                        items = form.activities,
                        key = { it.id },
                        contentType = { "activity_selector" }
                    ) { activity ->
                        val selectedItem = selectedById[activity.id]
                        val onToggle = remember(activity.id) { { viewModel.toggleActivity(activity) } }
                        val onDecrement = remember(activity.id) { { viewModel.decrement(activity.id) } }
                        val onIncrement = remember(activity.id) { { viewModel.increment(activity.id) } }
                        ActivitySelectorCard(
                            description = activity.description,
                            unitPriceCents = activity.unitPriceCents,
                            selected = selectedItem != null,
                            quantity = selectedItem?.quantity ?: 1,
                            subtotalCents = selectedItem?.subtotalCents ?: activity.unitPriceCents,
                            onToggle = onToggle,
                            onDecrement = onDecrement,
                            onIncrement = onIncrement
                        )
                    }
                }

                // 5. Observações (opcional)
                item(key = "notes", contentType = "notes") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SectionTitle("Observações (opcional)")
                        FormTextField(
                            label = "Descrição ou observações do serviço",
                            value = form.notes,
                            onValueChange = viewModel::setNotes,
                            singleLine = false,
                            minLines = 3,
                            imeAction = ImeAction.Done
                        )
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = form.serviceDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            viewModel.setDate(picked)
                        }
                        showDatePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClientDropdown(
    clients: List<Client>,
    selected: Client?,
    errorText: String?,
    onSelect: (Long) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
        OutlinedTextField(
            value = selected?.let { "${it.name} (${it.taxId})" } ?: "",
            onValueChange = {},
            readOnly = true,
            label = { Text("Selecione o cliente") },
            isError = errorText != null,
            supportingText = errorText?.let { { Text(it) } },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            clients.forEach { client ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(client.name, fontWeight = FontWeight.Medium)
                            Text(client.taxId, style = MaterialTheme.typography.bodySmall)
                        }
                    },
                    onClick = {
                        onSelect(client.id)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun ActivitySelectorCard(
    description: String,
    unitPriceCents: Long,
    selected: Boolean,
    quantity: Int,
    subtotalCents: Long,
    onToggle: () -> Unit,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    val formattedUnit = remember(unitPriceCents) { Formatters.formatCurrency(unitPriceCents) }
    val formattedSubtotal = remember(subtotalCents) { Formatters.formatCurrency(subtotalCents) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Checkbox(checked = selected, onCheckedChange = { onToggle() })
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text(description, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Unitário: $formattedUnit",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (selected) {
                HorizontalDivider()
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDecrement, enabled = quantity > 1) {
                            Icon(Icons.Filled.Remove, contentDescription = "Diminuir quantidade de $description")
                        }
                        Text(
                            quantity.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        IconButton(onClick = onIncrement) {
                            Icon(Icons.Filled.Add, contentDescription = "Aumentar quantidade de $description")
                        }
                    }
                    Text(
                        "Subtotal: $formattedSubtotal",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
