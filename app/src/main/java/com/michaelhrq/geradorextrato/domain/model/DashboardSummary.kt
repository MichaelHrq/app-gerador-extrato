package com.michaelhrq.geradorextrato.domain.model

import java.time.LocalDate

/**
 * Resumo financeiro exibido nos cards superiores do Dashboard.
 *
 * REGRA CRÍTICA:
 * [todayReceiptsTotalCents] e [monthReceiptsTotalCents] somam EXCLUSIVAMENTE
 * serviços com [DocumentType.RECIBO]. Serviços do tipo [DocumentType.ORCAMENTO]
 * jamais entram nestas somas.
 *
 * @property referenceDate Data local de referência usada para filtrar dia (`== referenceDate`)
 *                         e mês (`YearMonth.from(referenceDate)`).
 * @property todayReceiptsTotalCents Total em centavos dos Recibos na [referenceDate].
 * @property monthReceiptsTotalCents Total em centavos dos Recibos no mês da [referenceDate].
 * @property todayReceiptsCount Quantidade de Recibos emitidos na [referenceDate].
 * @property monthReceiptsCount Quantidade de Recibos emitidos no mês da [referenceDate].
 */
data class DashboardSummary(
    val referenceDate: LocalDate,
    val todayReceiptsTotalCents: Long,
    val monthReceiptsTotalCents: Long,
    val todayReceiptsCount: Int,
    val monthReceiptsCount: Int
)
