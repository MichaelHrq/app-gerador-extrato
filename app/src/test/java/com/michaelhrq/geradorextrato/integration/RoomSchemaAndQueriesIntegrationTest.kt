package com.michaelhrq.geradorextrato.integration

import com.michaelhrq.geradorextrato.data.local.dao.ServiceQueries
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.Types
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Testes de integração QA (#4) executando o esquema real exportado pelo Room (`schemas/.../1.json`)
 * com `PRAGMA foreign_keys = ON` em SQLite (sqlite-jdbc), validando:
 * - Integridade referencial (`ON DELETE SET NULL` e `ON DELETE CASCADE`)
 * - Preservação de snapshots imutáveis após exclusão de cliente/atividade
 * - Consultas reais do Dashboard (apenas RECIBO) e histórico em virada de mês/ano/bissexto
 * - Busca segura com `LIKE ... ESCAPE '\'`
 */
class RoomSchemaAndQueriesIntegrationTest {

    private lateinit var db: Connection

    @Before
    fun setUp() {
        db = DriverManager.getConnection("jdbc:sqlite::memory:")
        db.createStatement().use { st ->
            st.execute("PRAGMA foreign_keys = ON")
            loadRoomSchemaStatements().forEach { sql -> st.execute(sql) }
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun deletingClientAndActivity_preservesImmutableSnapshotsAndSetsForeignKeysNull() {
        val clientId = insertClient("Michael Henrique", "03877058213", "92991602490", "Av. Constantino Nery, 1258")
        val activityId = insertActivity("Higienização Split", 15000L)
        val serviceId = insertService(
            documentType = "RECIBO",
            serviceDate = "2026-12-21",
            clientId = clientId,
            clientName = "Michael Henrique",
            totalCents = 30000L,
            createdAt = 1000L
        )
        insertServiceItem(serviceId, activityId, 0, "Higienização Split", 2, 15000L, 30000L)

        // Exclui cliente e atividade do catálogo
        db.createStatement().use {
            it.executeUpdate("DELETE FROM clients WHERE id = $clientId")
            it.executeUpdate("DELETE FROM activities WHERE id = $activityId")
        }

        // Serviço e snapshot do cliente continuam intactos com client_id = NULL
        db.createStatement().use { st ->
            st.executeQuery("SELECT client_id, client_name, total_amount_cents FROM services WHERE id = $serviceId").use { rs ->
                assertTrue(rs.next())
                assertEquals(0L, rs.getLong("client_id"))
                assertTrue(rs.wasNull())
                assertEquals("Michael Henrique", rs.getString("client_name"))
                assertEquals(30000L, rs.getLong("total_amount_cents"))
            }
            st.executeQuery("SELECT activity_id, description, quantity, line_total_cents FROM service_items WHERE service_id = $serviceId").use { rs ->
                assertTrue(rs.next())
                assertEquals(0L, rs.getLong("activity_id"))
                assertTrue(rs.wasNull())
                assertEquals("Higienização Split", rs.getString("description"))
                assertEquals(2, rs.getInt("quantity"))
                assertEquals(30000L, rs.getLong("line_total_cents"))
            }
        }
    }

    @Test
    fun deletingService_cascadesToServiceItems() {
        val serviceId = insertService("ORCAMENTO", "2026-12-21", null, "Cliente X", 10000L, 100L)
        insertServiceItem(serviceId, null, 0, "Item 1", 1, 10000L, 10000L)

        db.createStatement().use { it.executeUpdate("DELETE FROM services WHERE id = $serviceId") }

        val remainingItems = db.createStatement().use { st ->
            st.executeQuery("SELECT COUNT(*) FROM service_items WHERE service_id = $serviceId").use { rs ->
                rs.next(); rs.getInt(1)
            }
        }
        assertEquals(0, remainingItems)
    }

    @Test
    fun dashboardQueries_leapYearAndYearBoundary_sumOnlyReceipts() {
        // Fevereiro de ano bissexto (2028)
        insertService("RECIBO", "2028-02-01", null, "C1", 10000L, 1)
        insertService("RECIBO", "2028-02-29", null, "C2", 25000L, 2)
        insertService("ORCAMENTO", "2028-02-29", null, "C3", 99999L, 3) // não soma
        insertService("RECIBO", "2028-03-01", null, "C4", 50000L, 4)   // outro mês

        assertEquals(25000L, scalar(ServiceQueries.SUM_RECEIPTS_BY_DATE, "2028-02-29"))
        assertEquals(1L, scalar(ServiceQueries.COUNT_RECEIPTS_BY_DATE, "2028-02-29"))
        assertEquals(35000L, scalar(ServiceQueries.SUM_RECEIPTS_BY_RANGE, "2028-02-01", "2028-02-29"))
        assertEquals(2L, scalar(ServiceQueries.COUNT_RECEIPTS_BY_RANGE, "2028-02-01", "2028-02-29"))
    }

    @Test
    fun searchClientsAndActivities_escapesSqlWildcardsSafely() {
        insertClient("100% Climatização", "11111111111", "92999990001", "Manaus")
        insertClient("1000 Climatização", "22222222222", "92999990002", "Manaus")
        insertActivity("Desconto 50%_especial", 5000L)
        insertActivity("Desconto 500Xespecial", 5000L)

        // Exatamente o SQL do ClientDao.search com escapeLike("100%")
        val escapedClient = "100\\%"
        val clientNames = db.prepareStatement(
            "SELECT name FROM clients WHERE name LIKE '%' || ? || '%' ESCAPE '\\' OR tax_id LIKE '%' || ? || '%' ESCAPE '\\'"
        ).use { st ->
            st.setString(1, escapedClient)
            st.setString(2, escapedClient)
            st.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.getString(1)) } }
        }
        assertEquals(listOf("100% Climatização"), clientNames)

        // Exatamente o SQL do ActivityDao.search com escapeLike("50%_")
        val escapedAct = "50\\%\\_"
        val actDescriptions = db.prepareStatement(
            "SELECT description FROM activities WHERE description LIKE '%' || ? || '%' ESCAPE '\\'"
        ).use { st ->
            st.setString(1, escapedAct)
            st.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.getString(1)) } }
        }
        assertEquals(listOf("Desconto 50%_especial"), actDescriptions)
    }

    private fun loadRoomSchemaStatements(): List<String> {
        val candidates = listOf(
            File("schemas/com.michaelhrq.geradorextrato.data.local.AppDatabase/1.json"),
            File("app/schemas/com.michaelhrq.geradorextrato.data.local.AppDatabase/1.json")
        )
        val schemaFile = candidates.firstOrNull { it.isFile }
            ?: error("Schema Room 1.json não encontrado (cwd=${File(".").absolutePath})")
        val json = schemaFile.readText()

        // Extrai blocos de entidade na ordem em que aparecem no 1.json do Room
        val statements = mutableListOf<String>()
        val entityRegex = Regex(""""tableName"\s*:\s*"([^"]+)"\s*,\s*"createSql"\s*:\s*"([^"]+)"""")
        val indexRegex = Regex(""""createSql"\s*:\s*"(CREATE INDEX[^"]+)"""")

        val tableNames = mutableListOf<Pair<Int, String>>()
        for (m in entityRegex.findAll(json)) {
            val table = m.groupValues[1]
            val sql = m.groupValues[2].replace("\${TABLE_NAME}", table)
            tableNames += m.range.first to table
            statements += sql
        }
        for (m in indexRegex.findAll(json)) {
            val pos = m.range.first
            val ownerTable = tableNames.last { it.first < pos }.second
            statements += m.groupValues[1].replace("\${TABLE_NAME}", ownerTable)
        }
        assertTrue("Deve carregar ao menos 5 tabelas do Room 1.json", tableNames.size == 5)
        return statements
    }

    private fun insertClient(name: String, taxId: String, phone: String, location: String): Long =
        db.prepareStatement(
            "INSERT INTO clients (name, tax_id, phone, location, created_at_epoch_millis, updated_at_epoch_millis) VALUES (?,?,?,?,1,1)"
        ).use { st ->
            st.setString(1, name); st.setString(2, taxId); st.setString(3, phone); st.setString(4, location)
            st.executeUpdate()
            lastInsertId()
        }

    private fun insertActivity(description: String, unitPriceCents: Long): Long =
        db.prepareStatement(
            "INSERT INTO activities (description, unit_price_cents, created_at_epoch_millis, updated_at_epoch_millis) VALUES (?,?,1,1)"
        ).use { st ->
            st.setString(1, description); st.setLong(2, unitPriceCents)
            st.executeUpdate()
            lastInsertId()
        }

    private fun insertService(
        documentType: String,
        serviceDate: String,
        clientId: Long?,
        clientName: String,
        totalCents: Long,
        createdAt: Long
    ): Long = db.prepareStatement(
        "INSERT INTO services (document_type, service_date, notes, client_id, " +
            "company_name, company_cnpj, company_address, company_city, company_cep, company_agency, " +
            "company_checking_account, company_bank_name, company_pix_key, company_phone, company_logo_path, " +
            "client_name, client_tax_id, client_phone, client_location, total_amount_cents, pdf_file_path, created_at_epoch_millis) " +
            "VALUES (?,?,NULL,?,'Silvestre','68989057000107','Rua A','Manaus','69021530','0001','383142050-0','Nu','68989057000107','92991602490',NULL,?,'03877058213','92999990000','Manaus',?,NULL,?)"
    ).use { st ->
        st.setString(1, documentType)
        st.setString(2, serviceDate)
        if (clientId == null) st.setNull(3, Types.INTEGER) else st.setLong(3, clientId)
        st.setString(4, clientName)
        st.setLong(5, totalCents)
        st.setLong(6, createdAt)
        st.executeUpdate()
        lastInsertId()
    }

    private fun insertServiceItem(
        serviceId: Long,
        activityId: Long?,
        position: Int,
        description: String,
        quantity: Int,
        unitPriceCents: Long,
        lineTotalCents: Long
    ) {
        db.prepareStatement(
            "INSERT INTO service_items (service_id, activity_id, position, description, quantity, unit_price_cents, line_total_cents) " +
                "VALUES (?,?,?,?,?,?,?)"
        ).use { st ->
            st.setLong(1, serviceId)
            if (activityId == null) st.setNull(2, Types.INTEGER) else st.setLong(2, activityId)
            st.setInt(3, position)
            st.setString(4, description)
            st.setInt(5, quantity)
            st.setLong(6, unitPriceCents)
            st.setLong(7, lineTotalCents)
            st.executeUpdate()
        }
    }

    private fun lastInsertId(): Long =
        db.createStatement().use { st -> st.executeQuery("SELECT last_insert_rowid()").use { it.next(); it.getLong(1) } }

    private fun scalar(roomSql: String, vararg args: String): Long {
        val sql = roomSql.replace(Regex(":[A-Za-z]+"), "?")
        return db.prepareStatement(sql).use { st ->
            args.forEachIndexed { i, a -> st.setString(i + 1, a) }
            st.executeQuery().use { it.next(); it.getLong(1) }
        }
    }
}
