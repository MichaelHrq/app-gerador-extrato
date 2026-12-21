package com.michaelhrq.geradorextrato.ui.components

/** Estado de carregamento comum às telas: loading, erro (com retry) e conteúdo. */
sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>
    data class Error(val message: String) : LoadState<Nothing>
    data class Content<T>(val data: T) : LoadState<T>
}
