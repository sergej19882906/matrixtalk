package com.matrix.messenger.ui.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.matrix.messenger.data.model.UiEvent
import com.matrix.messenger.data.repository.UiaStage
import com.matrix.messenger.i18n.AppStrings
import com.matrix.messenger.i18n.rememberAppStrings
import com.matrix.messenger.platform.openUrl
import org.koin.compose.viewmodel.koinViewModel

/**
 * Native registration. Simple UIA stages (dummy, terms, email identity,
 * registration token) are rendered here; captcha and unknown stages fall back
 * to the server's web page, with the web registration one tap away.
 */
@Composable
fun RegisterScreen(
    onNavigateBack: () -> Unit,
    onRegistered: () -> Unit,
    viewModel: RegisterViewModel = koinViewModel(),
) {
    val strings = rememberAppStrings()
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.NavigateToHome -> onRegistered()
                else -> {}
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top
        ) {
            TextButton(onClick = onNavigateBack, modifier = Modifier.align(Alignment.Start)) {
                Text("‹ ${strings.back}")
            }
            Text(
                text = strings.authRegisterTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(24.dp))

            if (state.challenge == null) {
                OutlinedTextField(
                    value = state.homeServer,
                    onValueChange = viewModel::onHomeServerChange,
                    label = { Text(strings.serverLabel) },
                    placeholder = { Text(strings.serverPlaceholder) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next)
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = state.username,
                    onValueChange = viewModel::onUsernameChange,
                    label = { Text(strings.usernameLabel) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = state.password,
                    onValueChange = viewModel::onPasswordChange,
                    label = { Text(strings.passwordLabel) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next)
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = state.confirmPassword,
                    onValueChange = viewModel::onConfirmPasswordChange,
                    label = { Text(strings.authConfirmPasswordLabel) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done)
                )
            } else {
                UiaSection(state = state, strings = strings, viewModel = viewModel)
            }

            state.error?.let { error ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            val showMainButton = when (state.stage) {
                null, UiaStage.Terms, UiaStage.RegistrationToken, UiaStage.Password -> true
                UiaStage.EmailIdentity -> state.emailToken != null
                else -> false
            }
            if (showMainButton) {
                Button(
                    onClick = viewModel::submit,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    enabled = !state.isLoading && when (state.stage) {
                        null -> state.username.isNotBlank() && state.password.isNotBlank()
                        UiaStage.Terms -> state.termsAccepted
                        UiaStage.RegistrationToken -> state.registrationToken.isNotBlank()
                        UiaStage.EmailIdentity -> state.emailToken != null
                        else -> true
                    }
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text(
                            when (state.stage) {
                                null -> strings.authRegisterSubmit
                                UiaStage.Terms -> strings.authTermsContinue
                                UiaStage.RegistrationToken -> strings.authRegistrationTokenSubmit
                                UiaStage.EmailIdentity -> strings.authEmailConfirmDone
                                else -> strings.authRegisterSubmit
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            TextButton(onClick = viewModel::openExternalRegistration) {
                Text(strings.authRegisterExternal)
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun UiaSection(
    state: RegisterUiState,
    strings: AppStrings,
    viewModel: RegisterViewModel,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(strings.authUiaTitle, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            when (val stage = state.stage) {
                UiaStage.Dummy -> Text(strings.authStepDummyHint)
                UiaStage.Terms -> {
                    state.termsPolicies.forEach { policy ->
                        TextButton(onClick = { openUrl(policy.url) }, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = policy.name + (policy.version?.let { " ($it)" } ?: ""),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = state.termsAccepted,
                            onCheckedChange = viewModel::onTermsAcceptedChange
                        )
                        Text(strings.authTermsAccept)
                    }
                }
                UiaStage.RegistrationToken -> OutlinedTextField(
                    value = state.registrationToken,
                    onValueChange = viewModel::onRegistrationTokenChange,
                    label = { Text(strings.authRegistrationTokenLabel) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                UiaStage.EmailIdentity -> {
                    if (state.emailToken == null) {
                        OutlinedTextField(
                            value = state.email,
                            onValueChange = viewModel::onEmailChange,
                            label = { Text(strings.authEmailLabel) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                        )
                        TextButton(onClick = viewModel::requestEmail) {
                            Text(strings.authSendResetEmail)
                        }
                    } else {
                        Text(strings.authEmailSentHint)
                        Text(
                            text = state.emailSentTo.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = viewModel::requestEmail) {
                            Text(strings.authEmailResend)
                        }
                    }
                }
                UiaStage.Password -> Text(strings.passwordLabel)
                UiaStage.Recaptcha, UiaStage.Sso, UiaStage.Msisdn, is UiaStage.Unknown -> {
                    Text(strings.authFallbackHint)
                    if (stage is UiaStage.Unknown) {
                        Text(
                            text = strings.authUnknownStage(stage.name),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = viewModel::openFallback) {
                        Text(strings.authOpenInBrowser)
                    }
                    TextButton(onClick = viewModel::poll) {
                        Text(strings.authCheckAgain)
                    }
                }
                null -> {}
            }
        }
    }
}
