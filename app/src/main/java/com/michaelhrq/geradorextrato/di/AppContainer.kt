package com.michaelhrq.geradorextrato.di

import android.content.Context
import com.michaelhrq.geradorextrato.backup.DriveBackupManager
import com.michaelhrq.geradorextrato.domain.repository.ActivityRepository
import com.michaelhrq.geradorextrato.domain.repository.ClientRepository
import com.michaelhrq.geradorextrato.domain.repository.CompanyProfileRepository
import com.michaelhrq.geradorextrato.domain.repository.ServiceRepository
import com.michaelhrq.geradorextrato.pdf.ServicePdfGenerator
import com.michaelhrq.geradorextrato.pix.PixPayloadGenerator
import com.michaelhrq.geradorextrato.pix.QrCodeBitmapGenerator

/**
 * Contêiner leve de dependências de domínio/dados/motores (sem overhead de Hilt/Dagger).
 *
 * Permite que Back-end (Issue #2) e Front-end (Issue #3) trabalhem em branches paralelas
 * sem tocar nos mesmos arquivos.
 */
interface AppContainer {
    val companyProfileRepository: CompanyProfileRepository
    val clientRepository: ClientRepository
    val activityRepository: ActivityRepository
    val serviceRepository: ServiceRepository
    val pixPayloadGenerator: PixPayloadGenerator
    val qrCodeBitmapGenerator: QrCodeBitmapGenerator
    val servicePdfGenerator: ServicePdfGenerator

    /**
     * Gerenciador de backup criptografado no Google Drive (`appDataFolder`) — v1.2.
     * Sobrescrito por `RoomAppContainer` (Issue #15) e `InMemoryAppContainer` (Issue #16).
     */
    val driveBackupManager: DriveBackupManager
        get() = DriveBackupManager.Disabled
}

/**
 * Fábrica descoberta via `java.util.ServiceLoader` (`META-INF/services/com.michaelhrq.geradorextrato.di.AppContainerFactory`).
 *
 * - Back-end (Issue #2) registra sua implementação Room/ZXing/PdfDocument em `di/impl/RoomAppContainerFactory.kt`
 *   e no arquivo `app/src/main/resources/META-INF/services/com.michaelhrq.geradorextrato.di.AppContainerFactory`.
 * - Front-end (Issue #3) carrega via `ServiceLoader.load(AppContainerFactory::class.java)` na `ui/MainActivity.kt`
 *   (com fallback em memória apenas para preview/execução isolada da branch de UI antes do merge).
 */
interface AppContainerFactory {
    fun create(applicationContext: Context): AppContainer
}
