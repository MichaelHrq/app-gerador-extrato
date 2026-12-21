package com.michaelhrq.geradorextrato.domain.repository

import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.model.CompanyProfile
import kotlinx.coroutines.flow.Flow

/**
 * Contrato de persistência do registro único de Perfil da Empresa (`id = 1`).
 */
interface CompanyProfileRepository {

    /**
     * Observa reativamente o perfil salvo (`null` enquanto ainda não configurado).
     */
    fun observeProfile(): Flow<CompanyProfile?>

    /**
     * Obtém a leitura pontual do perfil salvo (`null` enquanto ainda não configurado).
     */
    suspend fun getProfile(): CompanyProfile?

    /**
     * Valida todos os campos obrigatórios (incluindo `city` para o PIX BR Code)
     * e cria ou atualiza o perfil único da empresa.
     *
     * @throws DomainException.ValidationException se qualquer campo obrigatório estiver vazio/inválido.
     */
    suspend fun upsertProfile(profile: CompanyProfile): CompanyProfile
}
