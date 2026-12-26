package com.matrix.messenger.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.matrix.messenger.data.model.LoginResult
import com.matrix.messenger.data.model.UiEvent
import com.matrix.messenger.data.model.UiState
import com.matrix.messenger.data.repository.AuthRepository
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.data.repository.SsoCallbackBus
import com.matrix.messenger.data.repository.SsoProvider
import com.matrix.messenger.i18n.Localization
import com.matrix.messenger.platform.logError
import com.matrix.messenger.platform.openUrl
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

data class LoginUiState(
    val homeServer: String = "matrix.org",
    val username: String = "",
    val password: String = "",
    val useAccessToken: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null,
    /** SSO providers to choose from (dialog); null when the dialog is closed. */
    val ssoProviders: List<SsoProvider>? = null,
    /** The browser was opened for SSO; the redirect comes back as a deep link. */
    val ssoWaiting: Boolean = false,
    /** The dialog for the application service (bot) login is open. */
    val showBotLogin: Boolean = false,
    /** The local part (or the full Matrix ID) of the bot. */
    val botUserId: String = "",
    /** The token of the application service. */
    val botToken: String = "",
)

class LoginViewModel(
    private val matrixRepository: MatrixRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    private val _uiStateSealed = MutableStateFlow<UiState<String>>(UiState.Loading)
    val uiStateSealed: StateFlow<UiState<String>> = _uiStateSealed.asStateFlow()

    private val _events = Channel<UiEvent>()
    val events = _events.receiveAsFlow()

    private val strings get() = Localization.strings.value

    /** Homeserver the SSO redirect belongs to (the URL also carries it). */
    private var ssoHomeServer: String? = null

    init {
        // The SSO redirect may arrive before this screen exists (cold start from the browser).
        viewModelScope.launch {
            SsoCallbackBus.pending.collect { uri ->
                if (uri != null) {
                    SsoCallbackBus.consume()
                    completeSso(uri)
                }
            }
        }
    }

    fun onHomeServerChange(server: String) {
        _uiState.value = _uiState.value.copy(homeServer = server)
    }

    fun onUsernameChange(username: String) {
        _uiState.value = _uiState.value.copy(username = username)
    }

    fun onPasswordChange(password: String) {
        _uiState.value = _uiState.value.copy(password = password)
    }

    fun onUseAccessTokenChange(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(
            useAccessToken = enabled,
            password = ""
        )
    }

    fun login() {
        viewModelScope.launch {
            val state = _uiState.value
            if (state.isLoading) return@launch

            if (state.username.isBlank() || state.password.isBlank()) {
                _uiState.value = _uiState.value.copy(
                    error = if (state.useAccessToken) {
                        strings.authEnterToken
                    } else {
                        strings.loginFieldsRequired
                    }
                )
                return@launch
            }

            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            _uiStateSealed.value = UiState.Loading

            try {
                val result = withTimeout(LOGIN_TIMEOUT_MS) {
                    if (state.useAccessToken) {
                        matrixRepository.loginWithToken(
                            homeServer = state.homeServer,
                            userId = state.username.trim(),
                            accessToken = state.password
                        )
                    } else {
                        matrixRepository.login(
                            homeServer = state.homeServer,
                            username = state.username.trim(),
                            password = state.password
                        )
                    }
                }

                when (result) {
                    is LoginResult.Success -> {
                        _uiStateSealed.value = UiState.Success(result.userId)
                        _events.send(UiEvent.NavigateToHome)
                    }
                    is LoginResult.Error -> showLoginError(result.message)
                }
            } catch (e: TimeoutCancellationException) {
                showLoginError(strings.authTimeout)
            } catch (e: CancellationException) {
                throw e
            } catch (e: LinkageError) {
                logError("Login", "Matrix client dependency failed to load", e)
                showLoginError(strings.authClientComponentFailed)
            } catch (e: Exception) {
                showLoginError(e.message ?: strings.authLoginFailed)
            } finally {
                _uiState.value = _uiState.value.copy(isLoading = false)
            }
        }
    }

    // --- the bot (application service) login ---

    fun openBotLogin() {
        _uiState.value = _uiState.value.copy(showBotLogin = true, error = null)
    }

    fun dismissBotLogin() {
        _uiState.value = _uiState.value.copy(showBotLogin = false, botUserId = "", botToken = "")
    }

    fun onBotUserIdChange(value: String) {
        _uiState.value = _uiState.value.copy(botUserId = value)
    }

    fun onBotTokenChange(value: String) {
        _uiState.value = _uiState.value.copy(botToken = value)
    }

    /**
     * Signs in as the bot of an application service.
     *
     * The homeserver gives the client the credentials of the bot; they are used
     * like the ones of an ordinary account, so the bot gets its own session.
     */
    fun loginAsBot() {
        viewModelScope.launch {
            val state = _uiState.value
            if (state.isLoading) return@launch
            if (state.botUserId.isBlank() || state.botToken.isBlank()) {
                _uiState.value = state.copy(error = strings.loginFieldsRequired)
                return@launch
            }
            _uiState.value = state.copy(isLoading = true, error = null)
            try {
                val bot = withTimeout(LOGIN_TIMEOUT_MS) {
                    authRepository.loginAsApplicationService(
                        homeServer = state.homeServer,
                        userId = state.botUserId.trim(),
                        token = state.botToken.trim(),
                    )
                }.getOrThrow()
                when (
                    val result = matrixRepository.loginWithToken(
                        homeServer = state.homeServer,
                        userId = bot.userId,
                        accessToken = bot.accessToken,
                    )
                ) {
                    is LoginResult.Success -> {
                        _uiStateSealed.value = UiState.Success(result.userId)
                        _events.send(UiEvent.NavigateToHome)
                    }
                    is LoginResult.Error -> showLoginError(result.message)
                }
            } catch (e: TimeoutCancellationException) {
                showLoginError(strings.authTimeout)
            } catch (e: CancellationException) {
                throw e
            } catch (e: LinkageError) {
                logError("Login", "Matrix client dependency failed to load", e)
                showLoginError(strings.authClientComponentFailed)
            } catch (e: Exception) {
                showLoginError(e.message ?: strings.loginAsBotFailed)
            } finally {
                _uiState.value = _uiState.value.copy(isLoading = false)
            }
        }
    }

    // --- SSO / OIDC ---

    /** Discovery first: SSO is only offered when the homeserver advertises it. */
    fun startSso() {
        val state = _uiState.value
        if (state.isLoading || state.ssoWaiting) return
        _uiState.value = state.copy(isLoading = true, error = null)
        viewModelScope.launch {
            authRepository.discover(state.homeServer)
                .onSuccess { discovery ->
                    ssoHomeServer = discovery.homeserver
                    val providers = discovery.ssoProviders
                    when {
                        providers.isEmpty() -> _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            error = strings.authSsoUnavailable,
                        )
                        providers.size == 1 -> openSso(discovery.homeserver, providers.first())
                        else -> _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            ssoProviders = providers,
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(isLoading = false, error = error.message)
                }
        }
    }

    fun chooseSsoProvider(provider: SsoProvider) {
        val homeServer = ssoHomeServer ?: _uiState.value.homeServer
        _uiState.value = _uiState.value.copy(ssoProviders = null)
        openSso(homeServer, provider)
    }

    fun dismissSsoProviders() {
        _uiState.value = _uiState.value.copy(ssoProviders = null)
    }

    private fun openSso(homeServer: String, provider: SsoProvider) {
        val redirectUrl = authRepository.ssoRedirectUrl(homeServer)
        val url = authRepository.ssoUrl(homeServer, redirectUrl, provider.id)
        _uiState.value = _uiState.value.copy(ssoWaiting = true, error = null)
        openUrl(url)
    }

    private suspend fun completeSso(uri: String) {
        val callback = authRepository.parseSsoCallback(uri) ?: return
        if (callback.error != null) {
            _uiState.value = _uiState.value.copy(ssoWaiting = false, error = callback.error)
            return
        }
        val loginToken = callback.loginToken
        if (loginToken == null) {
            _uiState.value = _uiState.value.copy(ssoWaiting = false, error = strings.authSsoError)
            return
        }
        val homeServer = callback.homeserver ?: ssoHomeServer ?: _uiState.value.homeServer
        _uiState.value = _uiState.value.copy(isLoading = true, ssoWaiting = false, error = null)
        try {
            when (val result = withTimeout(LOGIN_TIMEOUT_MS) { matrixRepository.loginWithSso(homeServer, loginToken) }) {
                is LoginResult.Success -> _events.send(UiEvent.NavigateToHome)
                is LoginResult.Error -> _uiState.value = _uiState.value.copy(error = result.message)
            }
        } catch (e: TimeoutCancellationException) {
            _uiState.value = _uiState.value.copy(error = strings.authSsoError)
        } finally {
            _uiState.value = _uiState.value.copy(isLoading = false)
        }
    }

    private suspend fun showLoginError(message: String) {
        _uiState.value = _uiState.value.copy(error = message)
        _uiStateSealed.value = UiState.Error(message)
        _events.send(UiEvent.ShowSnackbar(message))
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    private companion object {
        const val LOGIN_TIMEOUT_MS = 60_000L
    }
}
