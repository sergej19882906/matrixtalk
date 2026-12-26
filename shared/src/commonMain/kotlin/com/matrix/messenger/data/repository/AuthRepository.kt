package com.matrix.messenger.data.repository

import io.ktor.http.Url
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A UIA stage the homeserver asks for (registration, password reset). */
sealed interface UiaStage {
    data object Dummy : UiaStage
    data object Password : UiaStage
    data object Terms : UiaStage
    data object Recaptcha : UiaStage
    data object RegistrationToken : UiaStage
    data object EmailIdentity : UiaStage
    data object Msisdn : UiaStage
    data object Sso : UiaStage
    data class Unknown(val name: String) : UiaStage

    /** The wire name, e.g. for the fallback URL. */
    val wireName: String
        get() = when (this) {
            Dummy -> "m.login.dummy"
            Password -> "m.login.password"
            Terms -> "m.login.terms"
            Recaptcha -> "m.login.recaptcha"
            RegistrationToken -> "m.login.registration_token"
            EmailIdentity -> "m.login.email.identity"
            Msisdn -> "m.login.msisdn"
            Sso -> "m.login.sso"
            is Unknown -> name
        }

    companion object {
        fun fromName(name: String): UiaStage = when (name) {
            "m.login.dummy" -> Dummy
            "m.login.password" -> Password
            "m.login.terms" -> Terms
            "m.login.recaptcha" -> Recaptcha
            "m.login.registration_token" -> RegistrationToken
            "m.login.email.identity" -> EmailIdentity
            "m.login.msisdn" -> Msisdn
            "m.login.sso" -> Sso
            else -> Unknown(name)
        }
    }
}

/** One policy a server wants accepted before registration (m.login.terms). */
data class TermsPolicy(val id: String, val name: String, val url: String, val version: String?)

/**
 * One round-trip of a UIA session: what the server still wants, what it already
 * accepted and the flows it offers.
 */
data class UiaChallenge(
    val session: String,
    val flows: List<List<String>>,
    val completed: List<String>,
    /** Raw `params` of the challenge, keyed by stage name. */
    val params: Map<String, JsonObject> = emptyMap(),
) {
    /** The flow to walk: the offered one with the fewest stages left. */
    val chosenFlow: List<String>
        get() = flows.minByOrNull { flow -> flow.count { it !in completed } } ?: emptyList()

    val pendingStages: List<String>
        get() = chosenFlow.filter { it !in completed }

    val nextStage: UiaStage?
        get() = pendingStages.firstOrNull()?.let(UiaStage::fromName)

    /** The terms policies of the m.login.terms stage, in the requested language. */
    fun termsPolicies(languageCode: String): List<TermsPolicy> {
        val policies = params["m.login.terms"]?.get("policies")?.jsonObject ?: return emptyList()
        return policies.mapNotNull { (id, element) ->
            val definition = element as? JsonObject ?: return@mapNotNull null
            val version = definition["version"]?.jsonPrimitive?.contentOrNull
            val translation = (definition[languageCode] ?: definition["en"])
                ?.jsonObject ?: definition.entries.firstOrNull { it.value is JsonObject }?.value?.jsonObject
                ?: return@mapNotNull null
            val name = translation["name"]?.jsonPrimitive?.contentOrNull ?: id
            val url = translation["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            TermsPolicy(id = id, name = name, url = url, version = version)
        }
    }
}

/** The user's answer to one UIA stage. */
sealed interface UiaAuth {
    data object Dummy : UiaAuth
    data object Terms : UiaAuth
    data class RegistrationToken(val token: String) : UiaAuth
    data class Password(val user: String, val password: String) : UiaAuth
    data class Recaptcha(val response: String) : UiaAuth
    data class EmailIdentity(
        val sid: String,
        val clientSecret: String,
        val idServer: String?,
        val idAccessToken: String?,
    ) : UiaAuth

    data class MsisdnIdentity(
        val sid: String,
        val clientSecret: String,
        val idServer: String?,
        val idAccessToken: String?,
    ) : UiaAuth

    /** Re-sends the request with just the session to learn the completed stages. */
    data object Poll : UiaAuth
}

/** Outcome of one UIA request. */
sealed interface AuthFlowResult {
    data class Success(
        val userId: String,
        val deviceId: String? = null,
        val accessToken: String? = null,
    ) : AuthFlowResult

    data class Step(val challenge: UiaChallenge) : AuthFlowResult
    data class Failure(val message: String) : AuthFlowResult
}

/** What the server offers for signing in / registering. */
data class AuthDiscovery(
    val homeserver: String,
    val identityServer: String? = null,
    val passwordLogin: Boolean = false,
    val ssoProviders: List<SsoProvider> = emptyList(),
    val registrationEnabled: Boolean = false,
) {
    val ssoAvailable: Boolean get() = ssoProviders.isNotEmpty()
}

/** One SSO provider advertised by the homeserver (m.login.sso identity_providers). */
data class SsoProvider(val id: String?, val name: String, val icon: String? = null)

/** `sid` and `client_secret` of a sent validation email; the user must click the link. */
data class EmailToken(val sid: String, val clientSecret: String, val submitUrl: String?)

/** Query parameters the SSO provider returns in the redirect. */
data class SsoCallbackData(val homeserver: String?, val loginToken: String?, val error: String?)

/**
 * Account flows that work without a running Matrix client: server discovery,
 * registration and password reset (UIA), and SSO.
 */
interface AuthRepository {
    /** Resolves the homeserver and reads its login flows / SSO providers. */
    suspend fun discover(homeServer: String): Result<AuthDiscovery>

    suspend fun isUsernameAvailable(homeServer: String, username: String): Result<Boolean>

    /** Sends the validation email for registration or password reset. */
    suspend fun requestEmailToken(homeServer: String, email: String, forRegistration: Boolean): Result<EmailToken>

    suspend fun startRegistration(homeServer: String, username: String, password: String): AuthFlowResult

    suspend fun continueRegistration(
        homeServer: String,
        username: String,
        password: String,
        challenge: UiaChallenge,
        auth: UiaAuth?,
    ): AuthFlowResult

    suspend fun startPasswordReset(homeServer: String, newPassword: String): AuthFlowResult

    suspend fun continuePasswordReset(
        homeServer: String,
        newPassword: String,
        challenge: UiaChallenge,
        auth: UiaAuth?,
    ): AuthFlowResult

    /** Deep link the SSO provider redirects to (carries the homeserver). */
    fun ssoRedirectUrl(homeServer: String): String

    /** The homeserver URL that starts the SSO redirect for [idpId] (or the default provider). */
    fun ssoUrl(homeServer: String, redirectUrl: String, idpId: String?): String

    /** The URL of the fallback web page for a stage that cannot be rendered natively. */
    fun fallbackUrl(homeServer: String, challenge: UiaChallenge, stage: UiaStage): String

    /** Parses the SSO redirect; null when [uri] is not an SSO callback. */
    fun parseSsoCallback(uri: String): SsoCallbackData?

    /**
     * Signs in as an application service (a bot).
     *
     * The homeserver knows the application service by its token, which travels in
     * the `Authorization` header, so this call cannot use the login API of the
     * SDK. [userId] is the local part of the bot or its full Matrix ID.
     */
    suspend fun loginAsApplicationService(
        homeServer: String,
        userId: String,
        token: String,
    ): Result<BotLogin>
}

/** The credentials of a bot after the application service login. */
data class BotLogin(
    val userId: String,
    val deviceId: String?,
    val accessToken: String,
)

/**
 * The SSO redirect arrives as a deep link while the login screen waits for it.
 * Activities / the desktop entry point offer the raw URI; the login screen consumes it.
 */
object SsoCallbackBus {
    const val SCHEME = "matrixtalk"
    const val HOST = "sso"

    private val _pending = MutableStateFlow<String?>(null)
    val pending: StateFlow<String?> = _pending.asStateFlow()

    fun offer(uri: String) {
        if (uri.startsWith("$SCHEME://$HOST")) _pending.value = uri
    }

    fun consume() {
        _pending.value = null
    }
}

internal fun ssoRedirectUri(homeServer: String): String =
    "${SsoCallbackBus.SCHEME}://${SsoCallbackBus.HOST}/callback?hs=${homeServer.trimEnd('/').encodeURLParameter()}"

internal fun parseSsoCallbackUri(uri: String): SsoCallbackData? {
    if (!uri.startsWith("${SsoCallbackBus.SCHEME}://${SsoCallbackBus.HOST}")) return null
    val parameters = runCatching { Url(uri).parameters }.getOrNull() ?: return null
    return SsoCallbackData(
        homeserver = parameters["hs"]?.takeIf { it.isNotBlank() },
        loginToken = parameters["loginToken"]?.takeIf { it.isNotBlank() },
        error = parameters["error"] ?: parameters["error_description"],
    )
}

/** A JSON primitive as nullable string, for the raw responses. */
internal fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull
