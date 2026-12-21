package com.michaelhrq.geradorextrato.domain.model

/**
 * Tipo do documento gerado para um serviço.
 *
 * Regra de negócio do Dashboard:
 * Apenas [RECIBO] contabiliza no total de vendas do dia e do mês ([countsAsRevenue] == true).
 * [ORCAMENTO] aparece normalmente no histórico, mas NÃO soma no faturamento.
 */
enum class DocumentType(
    val pdfTitle: String,
    val displayLabel: String,
    val filePrefix: String,
    val countsAsRevenue: Boolean
) {
    ORCAMENTO(
        pdfTitle = "ORÇAMENTO",
        displayLabel = "Orçamento",
        filePrefix = "orcamento",
        countsAsRevenue = false
    ),
    RECIBO(
        pdfTitle = "RECIBO",
        displayLabel = "Recibo",
        filePrefix = "recibo",
        countsAsRevenue = true
    )
}
