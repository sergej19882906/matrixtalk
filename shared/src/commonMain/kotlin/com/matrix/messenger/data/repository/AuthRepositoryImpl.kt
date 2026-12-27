package com.matrix.messenger.data.repository

import com.matrix.messenger.i18n.currentStrings
import com.matrix.messenger.platform.platformLabel
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import de.connect2x.trixnity.client.serverDiscovery
import de.connect2x.trixnity.clientserverapi.client.MatrixClientServerApiClientImpl
import de.connect2x.trixnity.clientserverapi.model.authentication.LoginType
import kotlin.random.Random

/**
 * Talks to the homeserver over plain client-server API calls: these flows must work
 * while nobody is signed in (registration, forgot password, SSO), so no MatrixClient
 * exists yet. Proxy settings apply as in the rest of the app.
 */
class AuthRepositoryImpl : AuthRepository {

    private val json = Json { ignoreUnknownKeys = true }

    // One client for all unauthenticated calls; proxy changes apply after a restart,
    // like the rest of the session settings.
    private var cachedHttp: HttpClient? = null

    private suspend fun proxySettings() =
        runCatching { SessionStore.readProxySettings() }.getOrNull()

    private suspend fun httpClientFactory() =
        createProxyHttpClientFactory(proxySettings(), onTokenInvalidated = {})

    private suspend fun httpClientEngine() = createProxyHttpClientEngine(proxySettings())

    private suspend fun <T> withHttpEngine(block: suspend (HttpClientEngine) -> T): T {
        val engine = httpClientEngine()
        return try {
            block(engine)
        } finally {
            engine.close()
        }
    }

    private suspend fun http(): HttpClient =
        cachedHttp ?: httpClientFactory().invoke { }.also { cachedHttp = it }

    /** Resolves a typed server (bare domain, user id or URL) to a homeserver base URL. */
    private suspend fun baseUrl(homeServer: String): String {
        val input = homeServer.trim().trimEnd('/')
        if (input.startsWith("http://") || input.startsWith("https://")) return input
        val domain = input.removePrefix("@").substringBefore(":")
        val discovered = runCatching {
            withHttpEngine { engine ->
                domain.serverDiscovery(
                    httpClientEngine = engine,
                    httpClientConfig = createProxyHttpClientConfig {},
                ).getOrNull()
            }
        }.getOrNull()
        return discovered?.toString()?.trimEnd('/') ?: "https://$input"
    }

    override suspend fun loginAsApplicationService(
        homeServer: String,
        userId: String,
        token: String,
    ): Result<BotLogin> = runCatching {
        val base = baseUrl(homeServer)
        val response = http().post("$base/_matrix/client/v3/login") {
            // The homeserver authenticates the application service by its token.
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(
                json.encodeToString(
                    JsonObject.serializer(),
                    buildJsonObject {
                        put("type", "m.login.application_service")
                        put(
                            "identifier",
                            buildJsonObject {
                                put("type", "m.id.user")
                                put("user", userId)
                            },
                        )
                    },
                ),
            )
        }
        val body = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw IllegalStateException(errorMessage(body))
        }
        val parsed = json.parseToJsonElement(body).jsonObject
        val uid = parsed["user_id"]?.jsonPrimitive?.contentOrNull
            ?: throw IllegalStateException(currentStrings.loginAsBotFailed)
        val accessToken = parsed["access_token"]?.jsonPrimitive?.contentOrNull
            ?: throw IllegalStateException(currentStrings.loginAsBotFailed)
        BotLogin(
            userId = uid,
            deviceId = parsed["device_id"]?.jsonPrimitive?.contentOrNull,
            accessToken = accessToken,
        )
    }

    override suspend fun discover(homeServer: String): Result<AuthDiscovery> = runCatching {
        val base = baseUrl(homeServer)
        withHttpEngine { engine ->
            val api = MatrixClientServerApiClientImpl(
                Url(base),
                httpClientEngine = engine,
                httpClientConfig = createProxyHttpClientConfig {},
            )
            try {
                val flows = api.authentication.getLoginTypes().getOrThrow()
                val identityServer = runCatching {
                    api.discovery.getClient().getOrNull()?.identityServer?.baseUrl
                }.getOrNull()
                val providers = flows.filterIsInstance<LoginType.SSO>()
                    .flatMap { it.identityProviders }
                    .map { SsoProvider(id = it.id, name = it.name, icon = it.icon) }
                val hasSsoFlow = flows.any { it is LoginType.SSO }
                val ssoProviders = when {
                    providers.isNotEmpty() -> providers
                    hasSsoFlow -> listOf(SsoProvider(id = null, name = "SSO"))
                    else -> emptyList()
                }
                // GET /register: 401 with UIA flows = registration open, 403 = disabled.
                val registerProbe = runCatching {
                    http().get("$base/_matrix/client/v3/register").status
                }.getOrNull()
                AuthDiscovery(
                    homeserver = base,
                    identityServer = identityServer,
                    passwordLogin = flows.any { it is LoginType.Password },
                    ssoProviders = ssoProviders,
                    registrationEnabled = registerProbe == HttpStatusCode.Unauthorized ||
                        registerProbe?.isSuccess() == true,
                )
            } finally {
                api.close()
            }
        }
    }

    override suspend fun isUsernameAvailable(homeServer: String, username: String): Result<Boolean> = runCatching {
        val base = baseUrl(homeServer)
        val response = http().get("$base/_matrix/client/v3/register/available") {
            url {
                parameters.append("username", username)
            }
        }
        if (!response.status.isSuccess()) {
            // M_USER_IN_USE / M_EXCLUSIVE / M_INVALID_USERNAME come back as a plain error.
            if (response.status == HttpStatusCode.BadRequest) return@runCatching false
            throw IllegalStateException(errorMessage(response.bodyAsText()))
        }
        json.parseToJsonElement(response.bodyAsText()).jsonObject["available"]?.jsonPrimitive?.contentOrNull?.toBoolean() == true
    }

    override suspend fun requestEmailToken(
        homeServer: String,
        email: String,
        forRegistration: Boolean,
    ): Result<EmailToken> = runCatching {
        val base = baseUrl(homeServer)
        val clientSecret = randomClientSecret()
        val path = if (forRegistration) {
            "/_matrix/client/v3/register/email/requestToken"
        } else {
            "/_matrix/client/v3/account/password/email/requestToken"
        }
        val response = http().post("$base$path") {
            contentType(ContentType.Application.Json)
            setBody(
                buildJsonObject {
                    put("client_secret", clientSecret)
                    put("email", email)
                    put("send_attempt", 1)
                }.toString()
            )
        }
        val text = response.bodyAsText()
        if (!response.status.isSuccess()) throw IllegalStateException(errorMessage(text))
        val body = json.parseToJsonElement(text).jsonObject
        EmailToken(
            sid = body.string("sid") ?: throw IllegalStateException("The server returned no sid"),
            clientSecret = clientSecret,
            submitUrl = body.string("submit_url"),
        )
    }

    override suspend fun startRegistration(
        homeServer: String,
        username: String,
        password: String,
    ): AuthFlowResult = register(homeServer, username, password, challenge = null, auth = null)

    override suspend fun continueRegistration(
        homeServer: String,
        username: String,
        password: String,
        challenge: UiaChallenge,
        auth: UiaAuth?,
    ): AuthFlowResult = register(homeServer, username, password, challenge, auth)

    private suspend fun register(
        homeServer: String,
        username: String,
        password: String,
        challenge: UiaChallenge?,
        auth: UiaAuth?,
    ): AuthFlowResult = runCatching {
        val base = baseUrl(homeServer)
        val body = buildJsonObject {
            put("username", username)
            put("password", password)
            put("initial_device_display_name", "MatrixTalk · ${platformLabel()}")
            put("inhibit_login", false)
            if (challenge != null && auth != null) put("auth", uiaAuthJson(auth, challenge.session))
        }
        val response = http().post("$base/_matrix/client/v3/register") {
            contentType(ContentType.Application.Json)
            setBody(body.toString())
        }
        val text = response.bodyAsText()
        if (response.status.isSuccess()) {
            val responseBody = json.parseToJsonElement(text).jsonObject
            return@runCatching AuthFlowResult.Success(
                userId = responseBody.string("user_id").orEmpty(),
                deviceId = responseBody.string("device_id"),
                accessToken = responseBody.string("access_token"),
            )
        }
        if (response.status == HttpStatusCode.Unauthorized) {
            parseUiaChallenge(text)?.let { return@runCatching AuthFlowResult.Step(it) }
        }
        AuthFlowResult.Failure(errorMessage(text))
    }.getOrElse { AuthFlowResult.Failure(it.message ?: "Registration failed") }

    override suspend fun startPasswordReset(
        homeServer: String,
        newPassword: String,
    ): AuthFlowResult = changePassword(homeServer, newPassword, challenge = null, auth = null)

    override suspend fun continuePasswordReset(
        homeServer: String,
        newPassword: String,
        challenge: UiaChallenge,
        auth: UiaAuth?,
    ): AuthFlowResult = changePassword(homeServer, newPassword, challenge, auth)

    private suspend fun changePassword(
        homeServer: String,
        newPassword: String,
        challenge: UiaChallenge?,
        auth: UiaAuth?,
    ): AuthFlowResult = runCatching {
        val base = baseUrl(homeServer)
        val body = buildJsonObject {
            put("new_password", newPassword)
            put("logout_devices", false)
            if (challenge != null && auth != null) put("auth", uiaAuthJson(auth, challenge.session))
        }
        val response = http().post("$base/_matrix/client/v3/account/password") {
            contentType(ContentType.Application.Json)
            setBody(body.toString())
        }
        val text = response.bodyAsText()
        if (response.status.isSuccess()) return@runCatching AuthFlowResult.Success(userId = "")
        if (response.status == HttpStatusCode.Unauthorized) {
            parseUiaChallenge(text)?.let { return@runCatching AuthFlowResult.Step(it) }
        }
        AuthFlowResult.Failure(errorMessage(text))
    }.getOrElse { AuthFlowResult.Failure(it.message ?: "Password change failed") }

    override fun ssoRedirectUrl(homeServer: String): String = ssoRedirectUri(homeServer)

    override fun ssoUrl(homeServer: String, redirectUrl: String, idpId: String?): String {
        val base = homeServer.trim().trimEnd('/').let {
            if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it"
        }
        val path = if (idpId.isNullOrBlank()) {
            "/_matrix/client/v3/login/sso/redirect"
        } else {
            "/_matrix/client/v3/login/sso/redirect/${idpId.encodeUrlPart()}"
        }
        return "$base$path?redirectUrl=${redirectUrl.encodeUrlPart()}"
    }

    override fun fallbackUrl(homeServer: String, challenge: UiaChallenge, stage: UiaStage): String {
        val base = homeServer.trim().trimEnd('/').let {
            if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it"
        }
        return "$base/_matrix/client/v3/auth/${stage.wireName}/fallback/web?session=${challenge.session.encodeUrlPart()}"
    }

    override fun parseSsoCallback(uri: String): SsoCallbackData? = parseSsoCallbackUri(uri)

    private fun randomClientSecret(): String {
        val hex = "0123456789abcdef"
        return buildString { repeat(32) { append(hex[Random.nextInt(hex.length)]) } }
    }

    private fun String.encodeUrlPart(): String = this.encodeURLParameter()

    /** `error` of a Matrix error response, falling back to its `errcode` or the raw text. */
    private fun errorMessage(body: String): String {
        val objectBody = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
        return objectBody?.string("error") ?: objectBody?.string("errcode") ?: body.take(300)
    }
}

/** The UIA state of a 401 response, null when the body is not a UIA challenge. */
internal fun parseUiaChallenge(body: String): UiaChallenge? {
    val json = Json { ignoreUnknownKeys = true }
    val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
    val session = root.string("session") ?: return null
    val flows = (root["flows"] as? JsonArray)
        ?.mapNotNull { element ->
            ((element as? JsonObject)?.get("stages") as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                ?.takeIf { it.isNotEmpty() }
        }
        .orEmpty()
    val completed = (root["completed"] as? JsonArray)
        ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        .orEmpty()
    val params = (root["params"] as? JsonObject)
        ?.mapNotNull { (key, value) -> (value as? JsonObject)?.let { key to it } }
        ?.toMap()
        .orEmpty()
    return UiaChallenge(session = session, flows = flows, completed = completed, params = params)
}

/** The `auth` object of a UIA retry: the session plus the answer to the current stage. */
internal fun uiaAuthJson(auth: UiaAuth, session: String): JsonObject = buildJsonObject {
    put("session", session)
    when (auth) {
        UiaAuth.Dummy -> put("type", "m.login.dummy")
        UiaAuth.Terms -> put("type", "m.login.terms")
        UiaAuth.Poll -> Unit
        is UiaAuth.RegistrationToken -> {
            put("type", "m.login.registration_token")
            put("token", auth.token)
        }
        is UiaAuth.Password -> {
            put("type", "m.login.password")
            put(
                "identifier",
                buildJsonObject {
                    put("type", "m.id.user")
                    put("user", auth.user)
                },
            )
            put("password", auth.password)
        }
        is UiaAuth.Recaptcha -> {
            put("type", "m.login.recaptcha")
            put("response", auth.response)
        }
        is UiaAuth.EmailIdentity -> {
            put("type", "m.login.email.identity")
            put("threepid_creds", thirdPartyCredentials(auth.sid, auth.clientSecret, auth.idServer, auth.idAccessToken))
        }
        is UiaAuth.MsisdnIdentity -> {
            put("type", "m.login.msisdn")
            put("threepid_creds", thirdPartyCredentials(auth.sid, auth.clientSecret, auth.idServer, auth.idAccessToken))
        }
    }
}

private fun thirdPartyCredentials(
    sid: String,
    clientSecret: String,
    idServer: String?,
    idAccessToken: String?,
): JsonObject = buildJsonObject {
    put("sid", sid)
    put("client_secret", clientSecret)
    if (!idServer.isNullOrBlank()) put("id_server", idServer)
    if (!idAccessToken.isNullOrBlank()) put("id_access_token", idAccessToken)
}
