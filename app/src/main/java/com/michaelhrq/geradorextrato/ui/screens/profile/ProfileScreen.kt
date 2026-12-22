package com.michaelhrq.geradorextrato.ui.screens.profile

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.michaelhrq.geradorextrato.ui.components.AppScaffold
import com.michaelhrq.geradorextrato.ui.components.ErrorView
import com.michaelhrq.geradorextrato.ui.components.FormTextField
import com.michaelhrq.geradorextrato.ui.components.LoadingView
import com.michaelhrq.geradorextrato.ui.components.SectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ProfileScreen(viewModel: ProfileViewModel, onBack: () -> Unit, onSaved: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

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

    val pickLogo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { viewModel.onLogoPicked(it.toString()) }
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
                    "Estes dados aparecem nos documentos e no QR Code PIX. Todos os campos são obrigatórios, exceto a logo.",
                    style = MaterialTheme.typography.bodyMedium
                )
                SectionTitle("Empresa")
                FormTextField("Nome da empresa", f.companyName, { viewModel.onFieldChange("companyName", it) }, errorText = e["companyName"])
                FormTextField("CNPJ", f.cnpj, { viewModel.onFieldChange("cnpj", it) }, errorText = e["cnpj"], keyboardType = KeyboardType.Number)
                FormTextField("Endereço", f.address, { viewModel.onFieldChange("address", it) }, errorText = e["address"])
                FormTextField("Cidade", f.city, { viewModel.onFieldChange("city", it) }, errorText = e["city"], helperText = "Usada no QR Code PIX.")
                FormTextField("CEP", f.cep, { viewModel.onFieldChange("cep", it) }, errorText = e["cep"], keyboardType = KeyboardType.Number)
                FormTextField("Telefone", f.phone, { viewModel.onFieldChange("phone", it) }, errorText = e["phone"], keyboardType = KeyboardType.Phone)

                SectionTitle("Dados bancários e PIX")
                FormTextField("Nome do banco", f.bankName, { viewModel.onFieldChange("bankName", it) }, errorText = e["bankName"])
                FormTextField("Agência", f.agency, { viewModel.onFieldChange("agency", it) }, errorText = e["agency"])
                FormTextField("Conta corrente", f.checkingAccount, { viewModel.onFieldChange("checkingAccount", it) }, errorText = e["checkingAccount"])
                FormTextField(
                    "Chave PIX", f.pixKey, { viewModel.onFieldChange("pixKey", it) }, errorText = e["pixKey"],
                    imeAction = ImeAction.Done
                )

                SectionTitle("Logo (opcional)")
                LogoPicker(
                    logoPath = f.logoPath,
                    busy = state.logoBusy,
                    error = state.logoError,
                    onPick = { pickLogo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onRemove = viewModel::removeLogo
                )

                Button(
                    onClick = viewModel::save,
                    enabled = !state.saving,
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 48.dp)
                ) {
                    if (state.saving) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Text("Salvando…", Modifier.padding(start = 8.dp))
                    } else {
                        Text("Salvar perfil")
                    }
                }
            }
        }
    }
}

private sealed interface LogoPreviewState {
    data object Empty : LogoPreviewState
    data object Loading : LogoPreviewState
    data class Loaded(val bitmap: ImageBitmap) : LogoPreviewState
    data object Failed : LogoPreviewState
}

@Composable
private fun LogoPicker(logoPath: String?, busy: Boolean, error: String?, onPick: () -> Unit, onRemove: () -> Unit) {
    val preview by produceState<LogoPreviewState>(
        initialValue = if (logoPath == null) LogoPreviewState.Empty else LogoPreviewState.Loading,
        key1 = logoPath
    ) {
        if (logoPath == null) {
            value = LogoPreviewState.Empty
        } else {
            value = LogoPreviewState.Loading
            val decoded = withContext(Dispatchers.IO) { decodeLogoPreview(logoPath) }
            value = if (decoded != null) LogoPreviewState.Loaded(decoded) else LogoPreviewState.Failed
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (val state = preview) {
            is LogoPreviewState.Loaded -> {
                Image(
                    bitmap = state.bitmap,
                    contentDescription = "Pré-visualização da logo da empresa",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(120.dp)
                )
            }
            LogoPreviewState.Loading -> {
                Box(modifier = Modifier.size(120.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                }
            }
            LogoPreviewState.Empty -> {
                Text(
                    "Nenhuma logo selecionada.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            LogoPreviewState.Failed -> {
                Text(
                    "Não foi possível exibir a logo atual.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onPick, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (logoPath == null) "Escolher logo" else "Trocar logo")
            }
            if (logoPath != null) {
                OutlinedButton(onClick = onRemove, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Remover logo")
                }
            }
            if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        }
        if (error != null) {
            Text(
                error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }
}

/** Decodifica o preview fora da main thread aplicando subsampling de segurança para logos antigas grandes. */
private fun decodeLogoPreview(path: String): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val sample = LogoResizeSpec.calculateInSampleSize(
        srcWidth = bounds.outWidth,
        srcHeight = bounds.outHeight,
        reqWidth = LogoResizeSpec.MAX_WIDTH_PX,
        reqHeight = LogoResizeSpec.MAX_HEIGHT_PX
    )
    return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
        ?.asImageBitmap()
}
