package com.michaelhrq.geradorextrato.backend

import com.michaelhrq.geradorextrato.data.local.dao.ServiceQueries
import java.sql.Connection
import java.sql.DriverManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * Executa o SQL real de produção ([ServiceQueries]) em SQLite em memória (sqlite-jdbc),
 * com o mesmo esquema de colunas relevantes da tabela `services`.
 */
class ServiceQueriesSqlTest {
    private lateinit var db: Connection

    @Before fun setUp() {
        db = DriverManager.getConnection("jdbc:sqlite::memory:")
        db.createStatement().use {
            it.execute(
                "CREATE TABLE services (id INTEGER PRIMARY KEY AUTOINCREMENT, document_type TEXT NOT NULL, " +
                    "service_date TEXT NOT NULL, total_amount_cents INTEGER NOT NULL, created_at_epoch_millis INTEGER NOT NULL)"
            )
        }
    }

    @After fun tearDown() = db.close()

    private fun insert(type: String, date: String, cents: Long, created: Long) {
        db.prepareStatement("INSERT INTO services (document_type, service_date, total_amount_cents, created_at_epoch_millis) VALUES (?,?,?,?)").use {
            it.setString(1, type); it.setString(2, date); it.setLong(3, cents); it.setLong(4, created); it.executeUpdate()
        }
    }

    private fun scalar(room: String, vararg args: String): Long {
        // Converte parâmetros nomeados do Room (:nome) em `?` mantendo a ordem de aparição.
        val sql = room.replace(Regex(":[A-Za-z]+"), "?")
        return db.prepareStatement(sql).use { st ->
            args.forEachIndexed { i, a -> st.setString(i + 1, a) }
            st.executeQuery().use { it.next(); it.getLong(1) }
        }
    }

    private fun seed() {
        insert("RECIBO", "2026-12-21", 15000, 1)
        insert("RECIBO", "2026-12-21", 5000, 2)
        insert("ORCAMENTO", "2026-12-21", 99900, 3)   // não conta
        insert("RECIBO", "2026-12-01", 1000, 4)
        insert("RECIBO", "2026-12-31", 2000, 5)
        insert("RECIBO", "2026-11-30", 7000, 6)       // fora do mês
        insert("RECIBO", "2027-01-01", 8000, 7)       // fora do mês
        insert("ORCAMENTO", "2026-12-15", 50000, 8)   // não conta
    }

    @Test fun dailyTotal_sumsOnlyReceipts() {
        seed()
        assertEquals(20000L, scalar(ServiceQueries.SUM_RECEIPTS_BY_DATE, "2026-12-21"))
        assertEquals(2L, scalar(ServiceQueries.COUNT_RECEIPTS_BY_DATE, "2026-12-21"))
    }

    @Test fun monthlyTotal_sumsOnlyReceiptsInsideMonthInclusive() {
        seed()
        assertEquals(15000L + 5000L + 1000L + 2000L, scalar(ServiceQueries.SUM_RECEIPTS_BY_RANGE, "2026-12-01", "2026-12-31"))
        assertEquals(4L, scalar(ServiceQueries.COUNT_RECEIPTS_BY_RANGE, "2026-12-01", "2026-12-31"))
    }

    @Test fun emptyTable_returnsZero() {
        assertEquals(0L, scalar(ServiceQueries.SUM_RECEIPTS_BY_DATE, "2026-12-21"))
        assertEquals(0L, scalar(ServiceQueries.SUM_RECEIPTS_BY_RANGE, "2026-12-01", "2026-12-31"))
    }

    @Test fun onlyQuotes_totalIsZero() {
        insert("ORCAMENTO", "2026-12-21", 12345, 1)
        assertEquals(0L, scalar(ServiceQueries.SUM_RECEIPTS_BY_DATE, "2026-12-21"))
    }

    @Test fun history_mostRecentFirst() {
        insert("RECIBO", "2026-12-20", 1, 100)   // id 1
        insert("ORCAMENTO", "2026-12-21", 1, 50) // id 2
        insert("RECIBO", "2026-12-21", 1, 200)   // id 3 (mais recente do dia)
        insert("RECIBO", "2026-12-21", 1, 200)   // id 4 (desempate por id desc)
        val ids = db.createStatement().use { st ->
            st.executeQuery(ServiceQueries.HISTORY).use { rs ->
                buildList { while (rs.next()) add(rs.getLong("id")) }
            }
        }
        assertEquals(listOf(4L, 3L, 2L, 1L), ids)
    }
}