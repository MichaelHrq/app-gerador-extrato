package com.michaelhrq.geradorextrato.data.local.dao

/**
 * SQL das consultas críticas (Dashboard e histórico), em constantes para que os testes
 * unitários executem exatamente o mesmo SQL de produção em um SQLite em memória.
 */
object ServiceQueries {
    const val HISTORY =
        "SELECT * FROM services ORDER BY service_date DESC, created_at_epoch_millis DESC, id DESC"

    const val SUM_RECEIPTS_BY_DATE =
        "SELECT COALESCE(SUM(total_amount_cents), 0) FROM services " +
            "WHERE document_type = 'RECIBO' AND service_date = :referenceDateIso"

    const val COUNT_RECEIPTS_BY_DATE =
        "SELECT COUNT(*) FROM services " +
            "WHERE document_type = 'RECIBO' AND service_date = :referenceDateIso"

    const val SUM_RECEIPTS_BY_RANGE =
        "SELECT COALESCE(SUM(total_amount_cents), 0) FROM services " +
            "WHERE document_type = 'RECIBO' AND service_date BETWEEN :monthStartIso AND :monthEndIso"

    const val COUNT_RECEIPTS_BY_RANGE =
        "SELECT COUNT(*) FROM services " +
            "WHERE document_type = 'RECIBO' AND service_date BETWEEN :monthStartIso AND :monthEndIso"
}