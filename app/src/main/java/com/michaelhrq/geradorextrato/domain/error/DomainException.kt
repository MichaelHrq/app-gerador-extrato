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

    /**
     * Categorias padronizadas de falha no fluxo de autenticação Google e backup/restauração no Google Drive (`appDataFolder`).
     */
    enum class BackupErrorKind {
        /** Conta Google não conectada ou token revogado/expirado exigindo novo consentimento na UI. */
        AUTH_REQUIRED,

        /** Fluxo de autorização Google cancelado pelo usuário. */
        CANCELLED,

        /** OAuth Client ID Android (packageName + SHA-1) ou Google Drive API ainda não configurados no Google Cloud Console. */
        OAUTH_NOT_CONFIGURED,

        /** Sem conexão com a internet, timeout ou erro temporário da API do Google Drive. */
        NETWORK_ERROR,

        /** Nenhum arquivo de backup criptografado encontrado na `appDataFolder` da conta conectada. */
        NO_BACKUP_FOUND,

        /** Falha de autenticação criptográfica AES-256-GCM (tag inválida, cabeçalho corrompido ou conta divergente) ou `PRAGMA integrity_check`. */
        CORRUPTED_OR_INVALID_KEY,

        /** Falha de leitura/escrita em disco ou transação SQLite local durante snapshot/restauração. */
        STORAGE_OR_DB_ERROR,

        /** Gerenciador de backup não disponível no contêiner atual (fallback em memória sem implementação real). */
        UNAVAILABLE
    }

    /**
     * Falha tipada nas operações de backup criptografado ou restauração via Google Drive.
     */
    class BackupException(
        val kind: BackupErrorKind,
        reason: String,
        cause: Throwable? = null
    ) : DomainException(reason, cause)
}
