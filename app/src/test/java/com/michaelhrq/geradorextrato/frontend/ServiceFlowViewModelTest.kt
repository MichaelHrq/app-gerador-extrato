package com.michaelhrq.geradorextrato.frontend

import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.model.ActivityItem
import com.michaelhrq.geradorextrato.domain.model.Client
import com.michaelhrq.geradorextrato.domain.model.CompanyProfile
import com.michaelhrq.geradorextrato.domain.model.DocumentType
import com.michaelhrq.geradorextrato.domain.model.ServiceRecord
import com.michaelhrq.geradorextrato.pdf.ServicePdfGenerator
import com.michaelhrq.geradorextrato.ui.InMemoryActivityRepository
import com.michaelhrq.geradorextrato.ui.InMemoryClientRepository
import com.michaelhrq.geradorextrato.ui.InMemoryCompanyProfileRepository
import com.michaelhrq.geradorextrato.ui.InMemoryServiceRepository
import com.michaelhrq.geradorextrato.ui.screens.dashboard.DashboardViewModel
import com.michaelhrq.geradorextrato.ui.screens.service.PdfProvider
import com.michaelhrq.geradorextrato.ui.screens.service.ServiceFlowViewModel
import com.michaelhrq.geradorextrato.ui.screens.service.SubmitState
import com.michaelhrq.geradorextrato.ui.components.LoadState
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class ServiceFlowViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val fixedToday = LocalDate.of(2026, 12, 21)

    private fun sampleProfile() = CompanyProfile(
        companyName = "Silvestre Climatização",
        cnpj = "68.989.057/0001-07",
        address = "Av. Djalma Batista, 100",
        city = "Manaus",
        cep = "69050-010",
        agency = "0001",
        checkingAccount = "12345-6",
        bankName = "Banco do Brasil",
        pixKey = "68989057000107",
        phone = "(92) 99160-2490"
    )

    private class FakePdfGenerator(var failNext: Boolean = false) : ServicePdfGenerator {
        var calls = 0
        override suspend fun generatePdf(service: ServiceRecord, outputDirectory: File): File {
            calls++
            if (failNext) {
                failNext = false
                throw DomainException.PdfGenerationException("Falha simulada ao gerar PDF")
            }
            outputDirectory.mkdirs()
            val file = File(outputDirectory, "${service.documentType.filePrefix}_${service.id}.pdf")
            file.writeText("%PDF-1.4 fake")
            return file
        }
    }

    @Test
    fun quantityStartsAtOne_neverDropsBelowOne_andUpdatesTotalInRealTime() = runTest {
        val profileRepo = InMemoryCompanyProfileRepository(sampleProfile())
        val clientRepo = InMemoryClientRepository()
        val activityRepo = InMemoryActivityRepository()
        val serviceRepo = InMemoryServiceRepository(profileRepo, clientRepo, clientRepo)
        val pdfGen = FakePdfGenerator()

        val client = clientRepo.upsertClient(Client(name = "João", taxId = "123.456.789-01", phone = "92999990000", location = "Centro"))
        val act1 = activityRepo.upsertActivity(ActivityItem(description = "Limpeza", unitPriceCents = 15000L))
        val act2 = activityRepo.upsertActivity(ActivityItem(description = "Recarga de gás", unitPriceCents = 20000L))

        val vm = ServiceFlowViewModel(clientRepo, activityRepo, profileRepo, serviceRepo, pdfGen, tempFolder.root) { fixedToday }
        advanceUntilIdle()

        assertEquals(fixedToday, vm.form.value.serviceDate)
        assertEquals(DocumentType.ORCAMENTO, vm.form.value.documentType)

        // Sem cliente nem atividade -> falha validação
        assertFalse(vm.validateForReview())
        assertNotNull(vm.form.value.clientError)
        assertNotNull(vm.form.value.itemsError)

        vm.selectClient(client.id)
        vm.toggleActivity(act1)
        assertEquals(1, vm.form.value.selected.first().quantity)
        assertEquals(15000L, vm.form.value.totalCents)

        // Decrementar em 1 mantém mínimo 1
        vm.decrement(act1.id)
        assertEquals(1, vm.form.value.selected.first().quantity)

        // Incrementar aumenta quantidade e subtotal
        vm.increment(act1.id)
        vm.increment(act1.id)
        assertEquals(3, vm.form.value.selected.first().quantity)
        assertEquals(45000L, vm.form.value.totalCents)

        // Adicionar segunda atividade soma no total
        vm.toggleActivity(act2)
        assertEquals(65000L, vm.form.value.totalCents)

        // Trocar tipo no Radio para Recibo e alterar data
        vm.setDocumentType(DocumentType.RECIBO)
        assertEquals(DocumentType.RECIBO, vm.form.value.documentType)
        val customDate = LocalDate.of(2026, 12, 20)
        vm.setDate(customDate)
        assertEquals(customDate, vm.form.value.serviceDate)

        assertTrue(vm.validateForReview())
        assertNull(vm.form.value.clientError)
        assertNull(vm.form.value.itemsError)
    }

    @Test
    fun confirm_persistsOnlyAfterConfirmation_andRetriesPdfWithoutDuplicatingRecord() = runTest {
        val profileRepo = InMemoryCompanyProfileRepository(sampleProfile())
        val clientRepo = InMemoryClientRepository()
        val activityRepo = InMemoryActivityRepository()
        val serviceRepo = InMemoryServiceRepository(profileRepo, clientRepo, clientRepo)
        val pdfGen = FakePdfGenerator(failNext = true)

        val client = clientRepo.upsertClient(Client(name = "Maria", taxId = "123.456.789-01", phone = "92999990000", location = "Adrianópolis"))
        val act = activityRepo.upsertActivity(ActivityItem(description = "Instalação", unitPriceCents = 30000L))

        val vm = ServiceFlowViewModel(clientRepo, activityRepo, profileRepo, serviceRepo, pdfGen, tempFolder.root) { fixedToday }
        advanceUntilIdle()

        vm.selectClient(client.id)
        vm.toggleActivity(act)
        vm.setDocumentType(DocumentType.RECIBO)
        vm.setNotes("Garantia de 90 dias")
        assertTrue(vm.validateForReview())

        // Antes de confirmar, nada foi persistido nem PDF gerado
        assertTrue(serviceRepo.observeServiceHistory().first().isEmpty())
        assertEquals(0, pdfGen.calls)

        // 1a confirmação: serviço salva, mas PDF falha
        vm.confirm()
        advanceUntilIdle()
        val err = vm.submit.value as SubmitState.Error
        assertTrue(err.recordSaved)
        assertNotNull(err.savedRecordId)
        assertEquals(1, serviceRepo.observeServiceHistory().first().size)

        // dismissError não limpa o estado quando o registro já foi salvo
        vm.dismissError()
        assertTrue((vm.submit.value as SubmitState.Error).recordSaved)

        // 2a tentativa: reutiliza o registro salvo (não duplica) e gera o PDF
        vm.confirm()
        advanceUntilIdle()
        val ok = vm.submit.value as SubmitState.Success
        assertEquals(1, serviceRepo.observeServiceHistory().first().size)
        assertEquals(2, pdfGen.calls)
        assertTrue(ok.pdfFile.exists())
        assertEquals(ok.pdfFile.absolutePath, serviceRepo.getServiceById(ok.record.id)?.pdfFilePath)
    }

    @Test
    fun confirm_neverReusesSavedRecordWhenDraftChanges() = runTest {
        val profileRepo = InMemoryCompanyProfileRepository(sampleProfile())
        val clientRepo = InMemoryClientRepository()
        val activityRepo = InMemoryActivityRepository()
        val serviceRepo = InMemoryServiceRepository(profileRepo, clientRepo, clientRepo)
        val pdfGen = FakePdfGenerator(failNext = true)

        val client = clientRepo.upsertClient(Client(name = "Ana", taxId = "123.456.789-01", phone = "92999990000", location = "Centro"))
        val act = activityRepo.upsertActivity(ActivityItem(description = "Visita", unitPriceCents = 10000L))

        val vm = ServiceFlowViewModel(clientRepo, activityRepo, profileRepo, serviceRepo, pdfGen, tempFolder.root) { fixedToday }
        advanceUntilIdle()

        vm.selectClient(client.id)
        vm.toggleActivity(act)
        vm.confirm()
        advanceUntilIdle()
        assertTrue((vm.submit.value as SubmitState.Error).recordSaved)

        // Se o rascunho for alterado, não reutiliza o registro anterior
        vm.increment(act.id)
        vm.confirm()
        advanceUntilIdle()
        val ok = vm.submit.value as SubmitState.Success
        assertEquals(2, serviceRepo.observeServiceHistory().first().size)
        assertEquals(20000L, ok.record.totalAmountCents)
    }

    @Test
    fun dashboard_refreshesTotalsWhenDateChanges() = runTest {
        val profileRepo = InMemoryCompanyProfileRepository(sampleProfile())
        val clientRepo = InMemoryClientRepository()
        val activityRepo = InMemoryActivityRepository()
        val serviceRepo = InMemoryServiceRepository(profileRepo, clientRepo, clientRepo)
        val pdfGen = FakePdfGenerator()

        val client = clientRepo.upsertClient(Client(name = "Pedro", taxId = "123.456.789-01", phone = "92999990000", location = "Centro"))
        val act = activityRepo.upsertActivity(ActivityItem(description = "Revisão", unitPriceCents = 12000L))

        var currentDate = fixedToday
        val flowVm = ServiceFlowViewModel(clientRepo, activityRepo, profileRepo, serviceRepo, pdfGen, tempFolder.root) { currentDate }
        advanceUntilIdle()
        flowVm.selectClient(client.id)
        flowVm.toggleActivity(act)
        flowVm.setDocumentType(DocumentType.RECIBO)
        flowVm.confirm()
        advanceUntilIdle()

        val dashVm = DashboardViewModel(serviceRepo, profileRepo, PdfProvider(serviceRepo, pdfGen, tempFolder.root)) { currentDate }
        advanceUntilIdle()
        assertEquals(12000L, (dashVm.state.value as LoadState.Content).data.summary.todayReceiptsTotalCents)

        // Virada do dia: hoje passa a ter 0, mas o mês continua somando 12000
        currentDate = fixedToday.plusDays(1)
        dashVm.refreshIfDateChanged()
        advanceUntilIdle()
        val updated = (dashVm.state.value as LoadState.Content).data.summary
        assertEquals(0L, updated.todayReceiptsTotalCents)
        assertEquals(12000L, updated.monthReceiptsTotalCents)
    }

    @Test
    fun dashboard_sumsOnlyRecibosAndExcludesOrcamentos() = runTest {
        val profileRepo = InMemoryCompanyProfileRepository(sampleProfile())
        val clientRepo = InMemoryClientRepository()
        val activityRepo = InMemoryActivityRepository()
        val serviceRepo = InMemoryServiceRepository(profileRepo, clientRepo, clientRepo)
        val pdfGen = FakePdfGenerator()

        val client = clientRepo.upsertClient(Client(name = "Carlos", taxId = "123.456.789-01", phone = "92999990000", location = "Aleixo"))
        val act = activityRepo.upsertActivity(ActivityItem(description = "Manutenção", unitPriceCents = 10000L))

        val flowVm = ServiceFlowViewModel(clientRepo, activityRepo, profileRepo, serviceRepo, pdfGen, tempFolder.root) { fixedToday }
        advanceUntilIdle()

        // Emite 1 Orçamento de R$ 100,00 hoje (NÃO conta nas vendas)
        flowVm.selectClient(client.id)
        flowVm.toggleActivity(act)
        flowVm.setDocumentType(DocumentType.ORCAMENTO)
        flowVm.confirm()
        advanceUntilIdle()

        // Emite 1 Recibo de R$ 200,00 hoje (CONTA nas vendas do dia e do mês)
        flowVm.reset()
        flowVm.selectClient(client.id)
        flowVm.toggleActivity(act)
        flowVm.increment(act.id)
        flowVm.setDocumentType(DocumentType.RECIBO)
        flowVm.confirm()
        advanceUntilIdle()

        val dashVm = DashboardViewModel(serviceRepo, profileRepo, PdfProvider(serviceRepo, pdfGen, tempFolder.root)) { fixedToday }
        advanceUntilIdle()

        val content = dashVm.state.value as LoadState.Content
        assertTrue(content.data.profileConfigured)
        assertEquals(20000L, content.data.summary.todayReceiptsTotalCents)
        assertEquals(20000L, content.data.summary.monthReceiptsTotalCents)
        assertEquals(1, content.data.summary.todayReceiptsCount)
        assertEquals(2, content.data.history.size)
    }
}
