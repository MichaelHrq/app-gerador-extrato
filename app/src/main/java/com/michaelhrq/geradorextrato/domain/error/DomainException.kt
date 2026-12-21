package com.michaelhrq.geradorextrato.domain.error

/**
 * Hierarquia de exceções de domínio para contratos entre camadas (Data, PIX, PDF, Share e UI).
 */
sealed class DomainException(
    override val message: String,
    override val cause: Throwable? = null
) : Exception(message, cause) {

    /**
     * Falha de validação de entrada.
     * [fieldErrors] mapeia o nome técnico do campo (ex.: "companyName", "city", "pixKey", "items")
     * para a mensagem amigável em português que a UI pode exibir diretamente no formulário.
     */
    class ValidationException(
        val fieldErrors: Map<String, String>,
        message: String = "Existem campos inválidos ou obrigatórios não preenchidos."
    ) : DomainException(message)

    /**
     * Lançada ao tentar registrar um serviço ou gerar PDF/PIX antes do cadastro do Perfil da Empresa.
     */
    class CompanyProfileNotConfiguredException(
        message: String = "Cadastre o perfil da empresa antes de registrar serviços ou gerar documentos."
    ) : DomainException(message)

    /**
     * Registro solicitado não existe no banco local.
     */
    class EntityNotFoundException(
        val entityName: String,
        val entityId: Long
    ) : DomainException("$entityName (id=$entityId) não encontrado.")

    /**
     * Exclusão bloqueada por vínculo de integridade referencial.
     */
    class EntityInUseException(
        val entityName: String,
        val entityId: Long,
        message: String = "$entityName está vinculado a serviços registrados e não pode ser removido."
    ) : DomainException(message)

    /**
     * Falha na montagem do payload PIX BR Code (EMV) ou imagem do QR Code.
     */
    class PixGenerationException(
        reason: String,
        cause: Throwable? = null
    ) : DomainException(reason, cause)

    /**
     * Falha na renderização ou gravação em disco do PDF A4.
     */
    class PdfGenerationException(
        reason: String,
        cause: Throwable? = null
    ) : DomainException(reason, cause)

    /**
     * Falha ao montar URI via FileProvider ou disparar Intent de compartilhamento.
     */
    class PdfShareException(
        reason: String,
        cause: Throwable? = null
    ) : DomainException(reason, cause)
}
