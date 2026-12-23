package com.matrix.messenger.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.matrix.messenger.data.model.LoginResult
import com.matrix.messenger.data.model.UiEvent
import com.matrix.messenger.data.repository.AuthFlowResult
import com.matrix.messenger.data.repository.AuthRepository
import com.matrix.messenger.data.repository.EmailToken
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.data.repository.TermsPolicy
import com.matrix.messenger.data.repository.UiaAuth
import com.matrix.messenger.data.repository.UiaChallenge
import com.matrix.messenger.data.repository.UiaStage
import com.matrix.messenger.i18n.Localization
import com.matrix.messenger.platform.openUrl
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

data class RegisterUiState(
    val homeServer: String = "matrix.org",
    val username: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val email: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
    /** UIA session the server opened for this registration. */
    val challenge: UiaChallenge? = null,
    /** Stage the user has to answer next. */
    val stage: UiaStage? = null,
    val termsPolicies: List<TermsPolicy> = emptyList(),
    val termsAccepted: Boolean = false,
    val registrationToken: String = "",
    /** Set once the validation email went out; the identity stage needs it. */
    val emailToken: EmailToken? = null,
    val emailSentTo: String? = null,
) {
    val busy: Boolean get() = isLoading
}

class RegisterViewModel(
    private val authRepository: AuthRepository,
    private val matrixRepository: MatrixRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RegisterUiState())
    val uiState: StateFlow<RegisterUiState> = _uiState.asStateFlow()

    private val _events = Channel<UiEvent>()
    val events = _events.receiveAsFlow()

    private val strings get() = Localization.strings.value

    /** Guards against a server that keeps repeating a stage (e.g. an endless dummy). */
    private var rounds = 0

    fun onHomeServerChange(value: String) {
        _uiState.value = _uiState.value.copy(homeServer = value)
    }

    fun onUsernameChange(value: String) {
        _uiState.value = _uiState.value.copy(username = value, error = null)
    }

    fun onPasswordChange(value: String) {
        _uiState.value = _uiState.value.copy(password = value)
    }

    fun onConfirmPasswordChange(value: String) {
        _uiState.value = _uiState.value.copy(confirmPassword = value)
    }

    fun onEmailChange(value: String) {
        _uiState.value = _uiState.value.copy(email = value)
    }

    fun onTermsAcceptedChange(value: Boolean) {
        _uiState.value = _uiState.value.copy(termsAccepted = value)
    }

    fun onRegistrationTokenChange(value: String) {
        _uiState.value = _uiState.value.copy(registrationToken = value)
    }

    /** The main button: starts the registration or answers the current UIA stage. */
    fun submit() {
        val state = _uiState.value
        if (state.isLoading) return
        if (state.password != state.confirmPassword) {
            _uiState.value = state.copy(error = strings.authPasswordsDoNotMatch)
            return
        }
        if (state.username.isBlank() || state.password.isBlank()) {
            _uiState.value = state.copy(error = strings.loginFieldsRequired)
            return
        }
        val challenge = state.challenge
        if (challenge == null) {
            rounds = 0
            _uiState.value = state.copy(isLoading = true, error = null)
            viewModelScope.launch {
                handle(authRepository.startRegistration(state.homeServer, state.username.trim(), state.password))
            }
        } else {
            answerCurrentStage(challenge)
        }
    }

    private fun answerCurrentStage(challenge: UiaChallenge) {
        val stage = _uiState.value.stage ?: return
        val auth: UiaAuth = when (stage) {
            UiaStage.Terms -> UiaAuth.Terms
            UiaStage.RegistrationToken -> UiaAuth.RegistrationToken(_uiState.value.registrationToken.trim())
            UiaStage.EmailIdentity -> {
                val token = _uiState.value.emailToken
                if (token == null) {
                    _uiState.value = _uiState.value.copy(error = strings.authEmailSentHint)
                    return
                }
                UiaAuth.EmailIdentity(
                    sid = token.sid,
                    clientSecret = token.clientSecret,
                    idServer = null,
                    idAccessToken = null,
                )
            }
            UiaStage.Password -> UiaAuth.Password(_uiState.value.username.trim(), _uiState.value.password)
            else -> return
        }
        if (stage == UiaStage.Terms && !_uiState.value.termsAccepted) {
            _uiState.value = _uiState.value.copy(error = strings.authTermsAccept)
            return
        }
        answer(auth)
    }

    private fun answer(auth: UiaAuth) {
        val state = _uiState.value
        val challenge = state.challenge ?: return
        if (rounds++ > 12) {
            _uiState.value = state.copy(isLoading = false, error = strings.authSsoError)
            return
        }
        _uiState.value = state.copy(isLoading = true, error = null)
        viewModelScope.launch {
            handle(
                authRepository.continueRegistration(
                    homeServer = state.homeServer,
                    username = state.username.trim(),
                    password = state.password,
                    challenge = challenge,
                    auth = auth,
                ),
                previousAuth = auth,
            )
        }
    }

    private suspend fun handle(result: AuthFlowResult, previousAuth: UiaAuth? = null) {
        when (result) {
            is AuthFlowResult.Success -> {
                val token = result.accessToken
                if (token == null) {
                    _uiState.value = _uiState.value.copy(isLoading = false, error = strings.authSsoError)
                    return
                }
                when (val login = matrixRepository.loginWithToken(_uiState.value.homeServer, result.userId, token)) {
                    is LoginResult.Success -> _events.send(UiEvent.NavigateToHome)
                    is LoginResult.Error -> _uiState.value = _uiState.value.copy(isLoading = false, error = login.message)
                }
            }
            is AuthFlowResult.Step -> showChallenge(result.challenge, previousAuth = previousAuth)
            is AuthFlowResult.Failure -> _uiState.value = _uiState.value.copy(isLoading = false, error = result.message)
        }
    }

    private fun showChallenge(challenge: UiaChallenge, previousAuth: UiaAuth?) {
        val stage = challenge.nextStage
        val state = _uiState.value
        val emailNotVerified = previousAuth is UiaAuth.EmailIdentity && stage == UiaStage.EmailIdentity
        _uiState.value = state.copy(
            isLoading = false,
            challenge = challenge,
            stage = stage,
            termsPolicies = if (stage == UiaStage.Terms) {
                challenge.termsPolicies(Localization.language.value.code)
            } else {
                emptyList()
            },
            termsAccepted = false,
            error = if (emailNotVerified) strings.authResetEmailNotVerified else null,
        )
        if (stage == UiaStage.Dummy) answer(UiaAuth.Dummy)
    }

    /** Sends the validation email for the email-identity stage. */
    fun requestEmail() {
        val state = _uiState.value
        val email = state.email.trim()
        if (email.isBlank()) {
            _uiState.value = state.copy(error = strings.authEmailLabel)
            return
        }
        _uiState.value = state.copy(isLoading = true, error = null)
        viewModelScope.launch {
            authRepository.requestEmailToken(state.homeServer, email, forRegistration = true)
                .onSuccess { token ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        emailToken = token,
                        emailSentTo = email,
                    )
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(isLoading = false, error = error.message)
                }
        }
    }

    /** Opens the server's web fallback for the current stage (captcha, unknown, ...). */
    fun openFallback() {
        val state = _uiState.value
        val challenge = state.challenge ?: return
        val stage = state.stage ?: return
        openUrl(authRepository.fallbackUrl(state.homeServer, challenge, stage))
    }

    /** After the browser fallback: ask the server which stages it now considers done. */
    fun poll() {
        answer(UiaAuth.Poll)
    }

    /** Leaves native registration for the web one (complex UIA, recaptcha without WebView). */
    fun openExternalRegistration() {
        val server = _uiState.value.homeServer.trim().ifBlank { "matrix.org" }
        val base = if (server.startsWith("http")) server.trimEnd('/') else "https://$server"
        openUrl("$base/#/register?hs_url=$base")
    }
}
