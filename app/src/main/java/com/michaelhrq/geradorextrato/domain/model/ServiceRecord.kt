package com.michaelhrq.geradorextrato.domain.model

import java.time.LocalDate

/**
 * Fotografia imutável dos dados da empresa no momento da emissão do serviço.
 * Garante que documentos antigos preservem os dados originais mesmo após edições no perfil.
 * Na v1.2 a logo foi removida do escopo: [logoPath] é sempre gravado como `null` e ignorado na geração do PDF.
 */
data class CompanySnapshot(
    val companyName: String,
    val cnpj: String,
    val address: String,
    val city: String,
    val cep: String,
    val agency: String,
    val checkingAccount: String,
    val bankName: String,
    val pixKey: String,
    val phone: String,
    val logoPath: String? = null
)

/**
 * Fotografia imutável dos dados do cliente no momento da emissão do serviço.
 */
data class ClientSnapshot(
    val clientId: Long?,
    val name: String,
    val taxId: String,
    val phone: String,
    val location: String
)

/**
 * Rascunho de item selecionado na tela de registro/confirmação de serviço antes de persistir.
 *
 * @property activityId ID opcional da atividade de origem no catálogo (`null` se item avulso/removido).
 * @property description Descrição da atividade (obrigatório).
 * @property unitPriceCents Valor unitário em centavos (`>= 0L`).
 * @property quantity Quantidade iniciando em `1` (`>= 1` obrigatório).
 */
data class ServiceItemDraft(
    val activityId: Long?,
    val description: String,
    val unitPriceCents: Long,
    val quantity: Int = 1
)

/**
 * Payload de entrada enviado após a tela de Confirmação para persistir o serviço.
 *
 * Regras obrigatórias validadas pelo Back-end:
 * - Perfil da empresa deve estar cadastrado.
 * - [clientId] deve referenciar um cliente existente.
 * - [items] deve conter ao menos 1 atividade, todas com `quantity >= 1` e `unitPriceCents >= 0`.
 * - [notes] é opcional; quando `null` ou em branco, o bloco `Observações:` é omitido do PDF A4.
 */
data class ServiceDraft(
    val clientId: Long,
    val items: List<ServiceItemDraft>,
    val documentType: DocumentType,
    val serviceDate: LocalDate,
    val notes: String? = null
)

/**
 * Item de atividade persistido e vinculado a um [ServiceRecord].
 *
 * @property lineTotalCents Subtotal exato em centavos (`quantity * unitPriceCents`).
 */
data class ServiceItem(
    val id: Long = 0L,
    val serviceId: Long,
    val activityId: Long?,
    val position: Int,
    val description: String,
    val quantity: Int,
    val unitPriceCents: Long,
    val lineTotalCents: Long
)

/**
 * Serviço completo persistido (Orçamento ou Recibo), pronto para exibição no histórico e geração de PDF A4.
 *
 * @property totalAmountCents Soma exata de [ServiceItem.lineTotalCents] em centavos.
 * @property pdfFilePath Caminho absoluto no armazenamento interno do último PDF A4 gerado (opcional).
 */
data class ServiceRecord(
    val id: Long,
    val documentType: DocumentType,
    val serviceDate: LocalDate,
    val notes: String?,
    val companySnapshot: CompanySnapshot,
    val clientSnapshot: ClientSnapshot,
    val items: List<ServiceItem>,
    val totalAmountCents: Long,
    val pdfFilePath: String? = null,
    val createdAtEpochMillis: Long
)
