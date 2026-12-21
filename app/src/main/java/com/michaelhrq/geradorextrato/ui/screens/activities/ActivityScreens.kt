package com.michaelhrq.geradorextrato.ui.screens.activities

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.michaelhrq.geradorextrato.domain.model.ActivityItem
import com.michaelhrq.geradorextrato.ui.components.AppScaffold
import com.michaelhrq.geradorextrato.ui.components.EmptyView
import com.michaelhrq.geradorextrato.ui.components.ErrorView
import com.michaelhrq.geradorextrato.ui.components.FormTextField
import com.michaelhrq.geradorextrato.ui.components.Formatters
import com.michaelhrq.geradorextrato.ui.components.LoadStateContent
import com.michaelhrq.geradorextrato.ui.components.LoadingView
import com.michaelhrq.geradorextrato.ui.components.SnackbarMessageEffect

@Composable
fun ActivityListScreen(
    viewModel: ActivityListViewModel,
    onBack: () -> Unit,
    onNewActivity: () -> Unit,
    onEditActivity: (Long) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var pendingDelete by remember { mutableStateOf<ActivityItem?>(null) }

    SnackbarMessageEffect(message, snackbar, viewModel::consumeMessage)

    AppScaffold(
        title = "Atividades",
        onBack = onBack,
        snackbarHostState = snackbar,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewActivity,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Nova atividade") }
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding)) {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::onQueryChange,
                label = { Text("Buscar atividade") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            )
            LoadStateContent(state, viewModel::retry) { items ->
                if (items.isEmpty()) {
                    if (query.isBlank()) {
                        EmptyView(
                            "Nenhuma atividade cadastrada",
                            "Cadastre os serviços que você presta, com o preço de cada um.",
                            actionLabel = "Cadastrar atividade",
                            onAction = onNewActivity
                        )
                    } else {
                        EmptyView("Nada encontrado", "Nenhuma atividade corresponde a \"${query.trim()}\".")
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(items, key = { it.id }, contentType = { "activity" }) { item ->
                            val onEdit = remember(item.id) { { onEditActivity(item.id) } }
                            val onDelete = remember(item.id) { { pendingDelete = item } }
                            ActivityCard(item = item, onEdit = onEdit, onDelete = onDelete)
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Excluir atividade?") },
            text = { Text("\"${item.description}\" será removida do catálogo. Documentos já emitidos não mudam.") },
            confirmButton = { TextButton(onClick = { viewModel.delete(item); pendingDelete = null }) { Text("Excluir") } },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
fun ActivityFormScreen(viewModel: ActivityFormViewModel, isEdit: Boolean, onBack: () -> Unit, onSaved: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.saved) { if (state.saved) onSaved() }
    LaunchedEffect(state.saveError) { state.saveError?.let { snackbar.showSnackbar(it) } }

    AppScaffold(title = if (isEdit) "Editar atividade" else "Nova atividade", onBack = onBack, snackbarHostState = snackbar) { padding ->
        when {
            state.loading -> LoadingView(Modifier.padding(padding))
            state.loadError != null -> ErrorView(state.loadError!!, if (isEdit) viewModel::load else null, Modifier.padding(padding))
            else -> Column(
                Modifier.padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FormTextField(
                    "Descrição", state.description, viewModel::onDescriptionChange,
                    errorText = state.errors["description"]
                )
                FormTextField(
                    "Preço unitário (R$)", state.priceText, viewModel::onPriceChange,
                    errorText = state.errors["unitPriceCents"],
                    helperText = "Exemplo: 150,00",
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done
                )
                val preview = remember(state.priceText) { Formatters.parseCurrencyToCents(state.priceText) }
                if (preview != null) {
                    val formattedPreview = remember(preview) { Formatters.formatCurrency(preview) }
                    Text("Será exibido como $formattedPreview", style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = viewModel::save,
                    enabled = !state.saving,
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 48.dp)
                ) {
                    if (state.saving) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    }
                    Text(if (state.saving) "Salvando…" else "Salvar atividade", Modifier.padding(start = if (state.saving) 8.dp else 0.dp))
                }
            }
        }
    }
}

@Composable
private fun ActivityCard(item: ActivityItem, onEdit: () -> Unit, onDelete: () -> Unit) {
    val formattedPrice = remember(item.unitPriceCents) { Formatters.formatCurrency(item.unitPriceCents) }
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(item.description, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(formattedPrice, style = MaterialTheme.typography.bodyMedium)
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "Editar atividade ${item.description}")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Excluir atividade ${item.description}")
            }
        }
    }
}
