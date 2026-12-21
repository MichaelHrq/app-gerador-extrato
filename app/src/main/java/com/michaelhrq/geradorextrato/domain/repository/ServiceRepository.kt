package com.michaelhrq.geradorextrato.domain.repository

import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.model.DashboardSummary
import com.michaelhrq.geradorextrato.domain.model.ServiceDraft
import com.michaelhrq.geradorextrato.domain.model.ServiceRecord
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/**
 * Contrato de persistência e consulta de Serviços (Orçamentos e Recibos) e métricas do Dashboard.
 */
interface ServiceRepository {

    /**
     * Observa o histórico completo de serviços (Orçamentos e Recibos) ordenado sempre
     * dos mais recentes para os mais antigos:
     * `service_date DESC, created_at_epoch_millis DESC, id DESC`.
     */
    fun observeServiceHistory(): Flow<List<ServiceRecord>>

    /**
     * Observa reativamente os totais de vendas do dia e do mês para [referenceDate],
     * somando EXCLUSIVAMENTE registros com `documentType == DocumentType.RECIBO`.
     */
    fun observeDashboardSummary(referenceDate: LocalDate): Flow<DashboardSummary>

    /**
     * Leitura pontual do resumo financeiro do dia e do mês para [referenceDate]
     * (somando apenas `DocumentType.RECIBO`).
     */
    suspend fun getDashboardSummary(referenceDate: LocalDate): DashboardSummary

    /**
     * Obtém um serviço completo com itens e snapshots pelo [id] (`null` se não existir).
     */
    suspend fun getServiceById(id: Long): ServiceRecord?

    /**
     * Valida o [draft], captura o snapshot imutável do `CompanyProfile` atual e do `Client`,
     * calcula subtotais (`quantity * unitPriceCents`) e total geral em transação atômica,
     * e retorna o [ServiceRecord] persistido.
     *
     * @throws DomainException.CompanyProfileNotConfiguredException se o perfil da empresa não existir.
     * @throws DomainException.EntityNotFoundException se `draft.clientId` não existir.
     * @throws DomainException.ValidationException se `draft.items` estiver vazio ou contiver quantidade `< 1`.
     */
    suspend fun createService(draft: ServiceDraft): ServiceRecord

    /**
     * Atualiza o caminho local do arquivo PDF A4 gerado para um serviço já persistido.
     */
    suspend fun updateGeneratedPdfPath(serviceId: Long, pdfFilePath: String)

    /**
     * Remove um serviço e seus itens em cascata.
     */
    suspend fun deleteService(id: Long)
}
