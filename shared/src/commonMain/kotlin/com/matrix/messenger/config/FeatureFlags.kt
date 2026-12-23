package com.matrix.messenger.config

import com.matrix.messenger.data.repository.SessionStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Risky or experimental capabilities that can be switched off without a new build.
 * Defaults are chosen conservatively: features already shipped stay on. SSO is on
 * since its callback flow (deep link) is implemented; servers without SSO simply
 * do not show the button.
 */
enum class FeatureFlag(val storageKey: String, val defaultEnabled: Boolean) {
    E2EE_CALLS("e2ee_calls", true),
    WIDGETS("widgets", true),
    SSO("sso", true);

    companion object {
        fun fromKey(key: String): FeatureFlag? = entries.firstOrNull { it.storageKey == key }
    }
}

/** Persisted feature-flag snapshot shared by Android and Desktop. */
object FeatureFlags {
    private val defaults: Map<FeatureFlag, Boolean> =
        FeatureFlag.entries.associateWith { it.defaultEnabled }

    private val _flags = MutableStateFlow(defaults)
    val flags: StateFlow<Map<FeatureFlag, Boolean>> = _flags.asStateFlow()

    fun isEnabled(flag: FeatureFlag): Boolean = _flags.value[flag] ?: flag.defaultEnabled

    suspend fun load() {
        val stored = runCatching { SessionStore.readFeatureFlags() }.getOrDefault(emptyMap())
        _flags.value = FeatureFlag.entries.associateWith { flag ->
            stored[flag.storageKey] ?: flag.defaultEnabled
        }
    }

    suspend fun set(flag: FeatureFlag, enabled: Boolean) {
        SessionStore.saveFeatureFlag(flag.storageKey, enabled)
        _flags.value = _flags.value + (flag to enabled)
    }
}
