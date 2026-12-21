package com.michaelhrq.geradorextrato.integration

import com.michaelhrq.geradorextrato.data.validation.ActivityValidator
import com.michaelhrq.geradorextrato.data.validation.ClientValidator
import com.michaelhrq.geradorextrato.data.validation.CompanyProfileValidator
import com.michaelhrq.geradorextrato.data.validation.ServiceDraftValidator
import com.michaelhrq.geradorextrato.domain.model.DocumentType
import com.michaelhrq.geradorextrato.domain.model.ServiceRecord
import com.michaelhrq.geradorextrato.frontend.MainDispatcherRule
import com.michaelhrq.geradorextrato.pdf.ServicePdfGenerator
import com.michaelhrq.geradorextrato.pdf.impl.PdfFormatters
import com.michaelhrq.geradorextrato.pix.PixPayloadRequest
import com.michaelhrq.geradorextrato.pix.impl.EmvPixPayloadGenerator
import com.michaelhrq.geradorextrato.ui.InMemoryActivityRepository
import com.michaelhrq.geradorextrato.ui.InMemoryClientRepository
import com.michaelhrq.geradorextrato.ui.InMemoryCompanyProfileRepository
import com.michaelhrq.geradorextrato.ui.InMemoryServiceRepository
import com.michaelhrq.geradorextrato.ui.components.LoadState
import com.michaelhrq.geradorextrato.ui.screens.activities.ActivityFormViewModel
import com.michaelhrq.geradorextrato.ui.screens.activities.ActivityListViewModel
import com.michaelhrq.geradorextrato.ui.screens.clients.ClientFormViewModel
import com.michaelhrq.geradorextrato.ui.screens.clients.ClientListViewModel
import com.michaelhrq.geradorextrato.ui.screens.dashboard.DashboardViewModel
import com.michaelhrq.geradorextrato.ui.screens.profile.LogoStore
import com.michaelhrq.geradorextrato.ui.screens.profile.ProfileViewModel
import com.michaelhrq.geradorextrato.ui.screens.service.PdfProvider
import com.michaelhrq.geradorextrato.ui.screens.service.ServiceDetailViewModel
import com.michaelhrq.geradorextrato.ui.screens.service.ServiceFlowViewModel
import com.michaelhrq.geradorextrato.ui.screens.service.SubmitState
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Fluxo ponta a ponta integrando ViewModels (#3), validadores de domínio (#2),
 * formatação/nomenclatura de PDF (#2), gerador PIX EMV (#2) e PdfProvider (#3).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EndToEndFlowIntegrationTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val today = LocalDate.of(2026, 12, 21)
    private val pixGenerator = EmvPixPayloadGenerator()

    private val deterministicPdfGenerator = object : ServicePdfGenerator {
        var generatedCount = 0
        var lastPixPayload: String? = null

        override suspend fun generatePdf(service: ServiceRecord, outputDirectory: File): File {
            generatedCount++
            // Exercita o gerador PIX real do Back-end com os snapshots imutáveis do serviço
            lastPixPayload = pixGenerator.generatePayload(
                PixPayloadRequest(
                    pixKey = service.companySnapshot.pixKey,
                    merchantName = service.companySnapshot.companyName,
                    merchantCity = service.companySnapshot.city,
                    amountCents = service.totalAmountCents
                )
            )
            outputDirectory.mkdirs()
            val file = File(outputDirectory, PdfFormatters.fileName(service))
            file.writeText("%PDF-1.4\n%${service.documentType.pdfTitle}\n%PIX:${lastPixPayload}")
            return file
        }
    }

    @Test
    fun fullUserJourney_profileClientsActivitiesServiceConfirmationPdfDetailAndDashboard() = runTest {
        val profileRepo = InMemoryCompanyProfileRepository()
        val clientRepo = InMemoryClientRepository()
        val activityRepo = InMemoryActivityRepository()
        val serviceRepo = InMemoryServiceRepository(profileRepo, clientRepo, clientRepo)
        val pdfProvider = PdfProvider(serviceRepo, deterministicPdfGenerator, tempFolder.root)

        // 1. Perfil da empresa (sem logo opcional)
        val profileVm = ProfileViewModel(profileRepo, object : LogoStore {
            override suspend fun importLogo(sourceUri: String): String = "/internal/logo.png"
        })
        advanceUntilIdle()
        profileVm.onFieldChange("companyName", "Silvestre Climatização")
        profileVm.onFieldChange("cnpj", "68.989.057/0001-07")
        profileVm.onFieldChange("address", "R. Jacamim, 324 - Tarumã")
        profileVm.onFieldChange("city", "Manaus-AM")
        profileVm.onFieldChange("cep", "69021-530")
        profileVm.onFieldChange("agency", "0001")
        profileVm.onFieldChange("checkingAccount", "383142050-0")
        profileVm.onFieldChange("bankName", "Nu Pagamentos S.A.")
        profileVm.onFieldChange("pixKey", "68.989.057/0001-07")
        profileVm.onFieldChange("phone", "(92) 9160-2490")
        profileVm.save()
        advanceUntilIdle()
        assertTrue(profileVm.state.value.saved)
        val savedProfile = profileRepo.getProfile()!!
        // Validador real do Back-end deve aceitar exatamente o perfil salvo pela UI
        CompanyProfileValidator.validate(savedProfile)

        // 2. CRUD de Cliente (criar, listar, buscar, editar)
        val clientFormVm = ClientFormViewModel(clientRepo, -1L)
        clientFormVm.onFieldChange("name", "Michael Henrique")
        clientFormVm.onFieldChange("taxId", "03877058213")
        clientFormVm.onFieldChange("phone", "92991602490")
        clientFormVm.onFieldChange("location", "Av. Constantino Nery, 1258")
        clientFormVm.save()
        advanceUntilIdle()
        assertTrue(clientFormVm.state.value.saved)

        val clientListVm = ClientListViewModel(clientRepo)
        advanceUntilIdle()
        val clients = (clientListVm.state.value as LoadState.Content).data
        assertEquals(1, clients.size)
        ClientValidator.validate(clients.first())

        clientListVm.onQueryChange("Michael")
        advanceUntilIdle()
        assertEquals(1, (clientListVm.state.value as LoadState.Content).data.size)

        // 3. CRUD de Atividades (criar 2 atividades e validar no Back-end)
        val act1Vm = ActivityFormViewModel(activityRepo, -1L)
        act1Vm.onDescriptionChange("Higienização Split 12000 BTUs")
        act1Vm.onPriceChange("150,00")
        act1Vm.save()
        advanceUntilIdle()
        assertTrue(act1Vm.state.value.saved)

        val act2Vm = ActivityFormViewModel(activityRepo, -1L)
        act2Vm.onDescriptionChange("Carga de gás R410A")
        act2Vm.onPriceChange("120,50")
        act2Vm.save()
        advanceUntilIdle()
        assertTrue(act2Vm.state.value.saved)

        val actListVm = ActivityListViewModel(activityRepo)
        advanceUntilIdle()
        val activities = (actListVm.state.value as LoadState.Content).data
        assertEquals(2, activities.size)
        activities.forEach { ActivityValidator.validate(it) }

        val actHig = activities.first { it.description.startsWith("Higienização") }
        val actGas = activities.first { it.description.startsWith("Carga") }

        // 4. Emitir ORÇAMENTO com observações (2x 150,00 + 1x 120,50 = R$ 420,50)
        val flowVm = ServiceFlowViewModel(
            clientRepo, activityRepo, profileRepo, serviceRepo, deterministicPdfGenerator, tempFolder.root
        ) { today }
        advanceUntilIdle()
        flowVm.selectClient(clients.first().id)
        flowVm.toggleActivity(actHig)
        flowVm.increment(actHig.id) // qtd 2
        flowVm.toggleActivity(actGas) // qtd 1
        flowVm.setDocumentType(DocumentType.ORCAMENTO)
        flowVm.setNotes("Garantia de 90 dias")
        assertTrue(flowVm.validateForReview())
        assertEquals(42050L, flowVm.form.value.totalCents)

        flowVm.confirm()
        advanceUntilIdle()
        val orcamentoSuccess = flowVm.submit.value as SubmitState.Success
        assertEquals("orcamento_${orcamentoSuccess.record.id}_20261221.pdf", orcamentoSuccess.pdfFile.name)
        assertTrue(deterministicPdfGenerator.lastPixPayload!!.contains("5406420.50"))
        assertTrue(deterministicPdfGenerator.lastPixPayload!!.contains("6006MANAUS"))
        assertEquals("Garantia de 90 dias", orcamentoSuccess.record.notes)

        // Valida também rascunho equivalente no ServiceDraftValidator do Back-end
        val validatedDraft = ServiceDraftValidator.validate(
            com.michaelhrq.geradorextrato.domain.model.ServiceDraft(
                clientId = clients.first().id,
                items = listOf(
                    com.michaelhrq.geradorextrato.domain.model.ServiceItemDraft(actHig.id, actHig.description, actHig.unitPriceCents, 2),
                    com.michaelhrq.geradorextrato.domain.model.ServiceItemDraft(actGas.id, actGas.description, actGas.unitPriceCents, 1)
                ),
                documentType = DocumentType.ORCAMENTO,
                serviceDate = today,
                notes = "Garantia de 90 dias"
            )
        )
        assertEquals(42050L, validatedDraft.totalAmountCents)

        // 5. Emitir RECIBO sem observações no dia atual (1x 150,00 = R$ 150,00)
        flowVm.reset()
        flowVm.selectClient(clients.first().id)
        flowVm.toggleActivity(actHig)
        flowVm.setDocumentType(DocumentType.RECIBO)
        flowVm.setNotes("   ")
        assertTrue(flowVm.validateForReview())
        flowVm.confirm()
        advanceUntilIdle()
        val reciboSuccess = flowVm.submit.value as SubmitState.Success
        assertEquals("recibo_${reciboSuccess.record.id}_20261221.pdf", reciboSuccess.pdfFile.name)
        assertNull("Observações em branco devem virar null para omitir caixa no PDF", reciboSuccess.record.notes)
        assertTrue(deterministicPdfGenerator.lastPixPayload!!.contains("5406150.00"))

        // 6. Dashboard: soma APENAS Recibos (R$ 150,00), histórico traz ambos (mais recente primeiro)
        val dashVm = DashboardViewModel(serviceRepo, profileRepo, pdfProvider) { today }
        advanceUntilIdle()
        val dash = (dashVm.state.value as LoadState.Content).data
        assertTrue(dash.profileConfigured)
        assertEquals(15000L, dash.summary.todayReceiptsTotalCents)
        assertEquals(15000L, dash.summary.monthReceiptsTotalCents)
        assertEquals(1, dash.summary.todayReceiptsCount)
        assertEquals(1, dash.summary.monthReceiptsCount)
        assertEquals(2, dash.history.size)
        assertEquals(reciboSuccess.record.id, dash.history.first().id)

        // 7. Detalhe + PdfProvider: reaproveita PDF existente e regenera se apagado
        val detailVm = ServiceDetailViewModel(serviceRepo, pdfProvider, reciboSuccess.record.id)
        advanceUntilIdle()
        assertTrue(detailVm.state.value is LoadState.Content)

        val countBeforeReuse = deterministicPdfGenerator.generatedCount
        var resolvedFile: File? = null
        detailVm.withPdf { file, _ -> resolvedFile = file }
        advanceUntilIdle()
        assertNotNull(resolvedFile)
        assertEquals("Deve reutilizar PDF já existente sem regenerar", countBeforeReuse, deterministicPdfGenerator.generatedCount)

        // Apaga o arquivo em disco e verifica regeneração sob demanda
        assertTrue(resolvedFile!!.delete())
        detailVm.withPdf { file, _ -> resolvedFile = file }
        advanceUntilIdle()
        assertTrue(resolvedFile!!.exists())
        assertEquals(countBeforeReuse + 1, deterministicPdfGenerator.generatedCount)
    }
}
