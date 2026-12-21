package com.michaelhrq.geradorextrato.navigation

/**
 * Contrato declarativo de rotas do `Navigation Compose` para manter navegação consistente
 * entre telas, testes de UI e documentação.
 */
object AppDestination {
    const val ARG_CLIENT_ID = "clientId"
    const val ARG_ACTIVITY_ID = "activityId"
    const val ARG_SERVICE_ID = "serviceId"

    /** Tela inicial: cards de vendas do dia/mês (apenas Recibos) + histórico recente + atalhos. */
    const val DASHBOARD = "dashboard"

    /** Cadastro/edição do perfil único da empresa (campos obrigatórios + logo opcional). */
    const val COMPANY_PROFILE = "company_profile"

    /** Listagem e busca de clientes. */
    const val CLIENTS = "clients"

    /** Formulário de criação/edição de cliente (`clientId = -1L` para novo). */
    const val CLIENT_FORM_PATTERN = "clients/form?$ARG_CLIENT_ID={$ARG_CLIENT_ID}"

    /** Listagem e busca do catálogo de atividades. */
    const val ACTIVITIES = "activities"

    /** Formulário de criação/edição de atividade (`activityId = -1L` para nova). */
    const val ACTIVITY_FORM_PATTERN = "activities/form?$ARG_ACTIVITY_ID={$ARG_ACTIVITY_ID}"

    /** Formulário de registro de novo serviço (cliente, >=1 atividade com qtd >=1, radio Orçamento/Recibo, data, observações). */
    const val SERVICE_CREATE = "services/new"

    /** Tela/etapa de confirmação completa dos dados antes de persistir e gerar o PDF A4. */
    const val SERVICE_CONFIRMATION = "services/confirm"

    /** Visualização de serviço emitido, status do PDF A4 e ação de envio/reenvio para WhatsApp. */
    const val SERVICE_DETAIL_PATTERN = "services/{$ARG_SERVICE_ID}"
}
