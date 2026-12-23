package com.matrix.messenger.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.matrix.messenger.data.repository.AuthFlowResult
import com.matrix.messenger.data.repository.AuthRepository
import com.matrix.messenger.data.repository.EmailToken
import com.matrix.messenger.data.repository.UiaAuth
import com.matrix.messenger.data.repository.UiaChallenge
import com.matrix.messenger.data.repository.UiaStage
import com.matrix.messenger.i18n.Localization
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ForgotPasswordUiState(
    val homeServer: String = "matrix.org",
    val email: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
    /** The validation email went out; the user has to click its link. */
    val emailToken: EmailToken? = null,
    val emailSentTo: String? = null,
    val challenge: UiaChallenge? = null,
    val stage: UiaStage? = null,
    val success: Boolean = false,
)

/**
 * Password reset over the homeserver API: request a validation email, then
 * POST /account/password with the email identity as UIA authentication.
 */
class ForgotPasswordViewModel(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ForgotPasswordUiState())
    val uiState: StateFlow<ForgotPasswordUiState> = _uiState.asStateFlow()

    private val strings get() = Localization.strings.value

    fun onHomeServerChange(value: String) {
        _uiState.value = _uiState.value.copy(homeServer = value)
    }

    fun onEmailChange(value: String) {
        _uiState.value = _uiState.value.copy(email = value, error = null)
    }

    fun onNewPasswordChange(value: String) {
        _uiState.value = _uiState.value.copy(newPassword = value)
    }

    fun onConfirmPasswordChange(value: String) {
        _uiState.value = _uiState.value.copy(confirmPassword = value)
    }

    /** Step 1: ask the homeserver to send the validation email. */
    fun sendEmail() {
        val state = _uiState.value
        if (state.isLoading) return
        val email = state.email.trim()
        if (email.isBlank()) {
            _uiState.value = state.copy(error = strings.authEmailRequired)
            return
        }
        _uiState.value = state.copy(isLoading = true, error = null)
        viewModelScope.launch {
            authRepository.requestEmailToken(state.homeServer, email, forRegistration = false)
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

    /** Step 2: set the new password, authenticated by the validated email. */
    fun resetPassword() {
        val state = _uiState.value
        if (state.isLoading || state.success) return
        if (state.newPassword != state.confirmPassword) {
            _uiState.value = state.copy(error = strings.authPasswordsDoNotMatch)
            return
        }
        if (state.newPassword.isBlank()) {
            _uiState.value = state.copy(error = strings.loginFieldsRequired)
            return
        }
        _uiState.value = state.copy(isLoading = true, error = null)
        viewModelScope.launch {
            val challenge = state.challenge
            if (challenge == null) {
                when (val result = authRepository.startPasswordReset(state.homeServer, state.newPassword)) {
                    is AuthFlowResult.Success -> _uiState.value = _uiState.value.copy(isLoading = false, success = true)
                    is AuthFlowResult.Step -> {
                        _uiState.value = _uiState.value.copy(challenge = result.challenge, stage = result.challenge.nextStage)
                        answerEmail(result.challenge)
                    }
                    is AuthFlowResult.Failure -> _uiState.value = _uiState.value.copy(isLoading = false, error = result.message)
                }
            } else {
                answerEmail(challenge)
            }
        }
    }

    private fun answerEmail(challenge: UiaChallenge) {
        val state = _uiState.value
        if (challenge.nextStage != UiaStage.EmailIdentity) {
            _uiState.value = state.copy(
                isLoading = false,
                challenge = challenge,
                stage = challenge.nextStage,
                error = strings.authUnknownStage(challenge.nextStage?.wireName.orEmpty()),
            )
            return
        }
        val token = state.emailToken
        if (token == null) {
            _uiState.value = state.copy(isLoading = false, error = strings.authResetEmailHint)
            return
        }
        _uiState.value = state.copy(isLoading = true, challenge = challenge, stage = challenge.nextStage)
        viewModelScope.launch {
            when (
                val result = authRepository.continuePasswordReset(
                    homeServer = state.homeServer,
                    newPassword = state.newPassword,
                    challenge = challenge,
                    auth = UiaAuth.EmailIdentity(
                        sid = token.sid,
                        clientSecret = token.clientSecret,
                        idServer = null,
                        idAccessToken = null,
                    ),
                )
            ) {
                is AuthFlowResult.Success -> _uiState.value = _uiState.value.copy(isLoading = false, success = true)
                is AuthFlowResult.Step -> _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    challenge = result.challenge,
                    stage = result.challenge.nextStage,
                    // The server only validates the address after the link was clicked.
                    error = if (result.challenge.nextStage == UiaStage.EmailIdentity) {
                        strings.authResetEmailNotVerified
                    } else {
                        null
                    },
                )
                is AuthFlowResult.Failure -> _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = result.message,
                )
            }
        }
    }
}
