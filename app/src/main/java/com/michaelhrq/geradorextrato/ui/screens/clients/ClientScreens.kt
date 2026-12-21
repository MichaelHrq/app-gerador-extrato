package com.michaelhrq.geradorextrato.ui.screens.clients

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.michaelhrq.geradorextrato.domain.model.Client
import com.michaelhrq.geradorextrato.ui.components.AppScaffold
import com.michaelhrq.geradorextrato.ui.components.EmptyView
import com.michaelhrq.geradorextrato.ui.components.ErrorView
import com.michaelhrq.geradorextrato.ui.components.FormTextField
import com.michaelhrq.geradorextrato.ui.components.LoadStateContent
import com.michaelhrq.geradorextrato.ui.components.LoadingView
import com.michaelhrq.geradorextrato.ui.components.SnackbarMessageEffect

@Composable
fun ClientListScreen(
    viewModel: ClientListViewModel,
    onBack: () -> Unit,
    onNewClient: () -> Unit,
    onEditClient: (Long) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var pendingDelete by remember { mutableStateOf<Client?>(null) }

    SnackbarMessageEffect(message, snackbar, viewModel::consumeMessage)

    AppScaffold(
        title = "Clientes",
        onBack = onBack,
        snackbarHostState = snackbar,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewClient,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Novo cliente") }
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding)) {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::onQueryChange,
                label = { Text("Buscar por nome ou CPF/CNPJ") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            )
            LoadStateContent(state, viewModel::retry) { clients ->
                if (clients.isEmpty()) {
                    if (query.isBlank()) {
                        EmptyView(
                            "Nenhum cliente cadastrado",
                            "Cadastre o primeiro cliente para registrar serviços.",
                            actionLabel = "Cadastrar cliente",
                            onAction = onNewClient
                        )
                    } else {
                        EmptyView("Nada encontrado", "Nenhum cliente corresponde a \"${query.trim()}\".")
                    }
                } else {
                    LazyColumn(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(clients, key = { it.id }, contentType = { "client" }) { client ->
                            val onEdit = remember(client.id) { { onEditClient(client.id) } }
                            val onDelete = remember(client.id) { { pendingDelete = client } }
                            ClientCard(client, onEdit = onEdit, onDelete = onDelete)
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { client ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Excluir cliente?") },
            text = { Text("\"${client.name}\" será removido. Documentos já emitidos continuam com os dados originais.") },
            confirmButton = {
                TextButton(onClick = { viewModel.delete(client); pendingDelete = null }) { Text("Excluir") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun ClientCard(client: Client, onEdit: () -> Unit, onDelete: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(client.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("CPF/CNPJ: ${client.taxId}", style = MaterialTheme.typography.bodyMedium)
                Text("Telefone: ${client.phone}", style = MaterialTheme.typography.bodyMedium)
                Text(client.location, style = MaterialTheme.typography.bodyMedium)
            }
            IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Editar cliente ${client.name}") }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Excluir cliente ${client.name}") }
        }
    }
}

@Composable
fun ClientFormScreen(viewModel: ClientFormViewModel, isEdit: Boolean, onBack: () -> Unit, onSaved: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.saved) { if (state.saved) onSaved() }
    LaunchedEffect(state.saveError) { state.saveError?.let { snackbar.showSnackbar(it) } }

    AppScaffold(title = if (isEdit) "Editar cliente" else "Novo cliente", onBack = onBack, snackbarHostState = snackbar) { padding ->
        when {
            state.loading -> LoadingView(Modifier.padding(padding))
            state.loadError != null -> ErrorView(state.loadError!!, if (isEdit) viewModel::load else null, Modifier.padding(padding))
            else -> Column(
                Modifier.padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val e = state.errors
                FormTextField("Nome", state.name, { viewModel.onFieldChange("name", it) }, errorText = e["name"])
                FormTextField("CPF ou CNPJ", state.taxId, { viewModel.onFieldChange("taxId", it) }, errorText = e["taxId"], keyboardType = KeyboardType.Number)
                FormTextField("Telefone", state.phone, { viewModel.onFieldChange("phone", it) }, errorText = e["phone"], keyboardType = KeyboardType.Phone)
                FormTextField("Localização", state.location, { viewModel.onFieldChange("location", it) }, errorText = e["location"], imeAction = ImeAction.Done)
                Button(
                    onClick = viewModel::save,
                    enabled = !state.saving,
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 48.dp)
                ) {
                    if (state.saving) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    }
                    Text(if (state.saving) "Salvando…" else "Salvar cliente", Modifier.padding(start = if (state.saving) 8.dp else 0.dp))
                }
            }
        }
    }
}
