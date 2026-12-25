package com.matrix.messenger.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.matrix.messenger.data.repository.SessionStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Runtime part of the localization layer: the selected language, the matching
 * string catalogue and the helpers used by composables and by non-composable
 * code (ViewModels, services, repositories).
 */
object Localization {
    private val _language = MutableStateFlow(AppLanguage.RU)
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    private val _strings = MutableStateFlow<AppStrings>(RuStrings)
    val strings: StateFlow<AppStrings> = _strings.asStateFlow()

    fun stringsFor(language: AppLanguage): AppStrings =
        when (language) {
            AppLanguage.RU -> RuStrings
            AppLanguage.EN -> EnStrings
            AppLanguage.BY -> ByStrings
        }

    suspend fun load() {
        val saved = runCatching { SessionStore.readLanguage() }.getOrNull()
        apply(AppLanguage.fromCode(saved))
    }

    suspend fun setLanguage(language: AppLanguage) {
        SessionStore.saveLanguage(language.code)
        apply(language)
    }

    private fun apply(language: AppLanguage) {
        _language.value = language
        _strings.value = stringsFor(language)
    }

    /** Test hook: switch the language in memory, without touching persistent storage. */
    fun setLanguageForTests(language: AppLanguage) = apply(language)
}

@Composable
fun rememberAppStrings(): AppStrings {
    val language by Localization.language.collectAsState()
    return remember(language) { Localization.stringsFor(language) }
}

/** Current UI strings for non-composable code (ViewModels, services, repositories). */
val currentStrings: AppStrings get() = Localization.strings.value

/** Formats "<prefix>: <detail>", falling back to the localized "unknown error". */
fun AppStrings.withDetail(
    prefix: String,
    detail: String?,
): String = "$prefix: ${detail?.takeIf { it.isNotBlank() } ?: errorUnknown}"
