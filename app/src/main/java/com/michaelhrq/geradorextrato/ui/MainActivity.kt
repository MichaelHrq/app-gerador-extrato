package com.michaelhrq.geradorextrato.ui

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.michaelhrq.geradorextrato.di.AppContainer
import com.michaelhrq.geradorextrato.di.AppContainerFactory
import com.michaelhrq.geradorextrato.share.WhatsAppPdfSharer
import com.michaelhrq.geradorextrato.share.impl.AndroidPdfViewer
import com.michaelhrq.geradorextrato.share.impl.AndroidWhatsAppPdfSharer
import com.michaelhrq.geradorextrato.ui.components.toUserMessage
import com.michaelhrq.geradorextrato.ui.screens.profile.AndroidLogoStore
import com.michaelhrq.geradorextrato.ui.theme.GeradorExtratoTheme
import java.io.File
import java.util.ServiceLoader

/**
 * Activity única do app em Jetpack Compose.
 * Resolve [AppContainer] via [ServiceLoader] (conforme `docs/ARCHITECTURE.md` seção 2), usando
 * [InMemoryAppContainer] como fallback apenas quando a branch #3 roda isolada sem a implementação da Issue #2.
 */
class MainActivity : ComponentActivity() {

    private val appContainer: AppContainer by lazy {
        ServiceLoader.load(AppContainerFactory::class.java)
            .firstOrNull()
            ?.create(applicationContext)
            ?: InMemoryAppContainer()
    }

    private val sharer: WhatsAppPdfSharer by lazy { AndroidWhatsAppPdfSharer(this) }
    private val pdfViewer: AndroidPdfViewer by lazy { AndroidPdfViewer(this) }
    private val logoStore by lazy { AndroidLogoStore(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val pdfDir = File(filesDir, "pdfs")
        setContent {
            GeradorExtratoTheme {
                AppNavHost(
                    container = appContainer,
                    logoStore = logoStore,
                    pdfOutputDirectory = pdfDir,
                    onOpenPdf = { file ->
                        try {
                            pdfViewer.open(file)
                        } catch (e: Exception) {
                            Toast.makeText(this, e.toUserMessage(), Toast.LENGTH_LONG).show()
                        }
                    },
                    onSharePdf = { file, service ->
                        try {
                            sharer.sharePdf(file, service)
                        } catch (e: Exception) {
                            Toast.makeText(this, e.toUserMessage(), Toast.LENGTH_LONG).show()
                        }
                    }
                )
            }
        }
    }
}
