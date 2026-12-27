package com.matrix.messenger.data.repository

import com.matrix.messenger.data.model.ProxySettings
import com.matrix.messenger.data.model.ProxyType
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpResponseValidator
import io.ktor.client.statement.bodyAsText
import io.ktor.client.engine.okhttp.OkHttpConfig
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import okhttp3.Authenticator
import okhttp3.Credentials
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy

/**
 * A client that cannot reach any network: every request fails before it leaves the device.
 * For clients that only read local data (the account migration), so that no request can ever
 * be sent with a token that was merely read from disk.
 */
fun offlineHttpClientFactory(): (HttpClientConfig<*>.() -> Unit) -> HttpClient = { extraConfig ->
    HttpClient(OkHttp) {
        extraConfig(this)
        engine {
            addInterceptor(Interceptor { throw IOException("This client works offline by design") })
        }
    }
}

/** The proxy the user configured, if it is complete enough to be used. */
private fun usableProxy(proxy: ProxySettings?): ProxySettings? =
    proxy?.takeIf { it.type != ProxyType.NONE && it.host.isNotBlank() && it.port in 1..65535 }

/**
 * Routes the client through the user-configured proxy (HTTP or SOCKS5). Proxy credentials
 * apply to HTTP proxies via OkHttp's proxyAuthenticator.
 */
private fun configureProxy(
    proxy: ProxySettings?,
    setProxy: (Proxy) -> Unit,
    setProxyAuthenticator: (Authenticator) -> Unit,
) {
    val effective = usableProxy(proxy) ?: return
    val address = InetSocketAddress(effective.host, effective.port)
    setProxy(
        Proxy(
            when (effective.type) {
                ProxyType.SOCKS -> Proxy.Type.SOCKS
                else -> Proxy.Type.HTTP
            },
            address,
        ),
    )
    if (!effective.username.isNullOrBlank()) {
        setProxyAuthenticator { _, response ->
            response.request.newBuilder()
                .header("Proxy-Authorization", Credentials.basic(effective.username, effective.password ?: ""))
                .build()
        }
    }
}

/** The same proxy settings for a plain OkHttp builder. */
fun OkHttpClient.Builder.applyProxySettings(proxy: ProxySettings?): OkHttpClient.Builder {
    configureProxy(proxy, { this.proxy(it) }, { this.proxyAuthenticator(it) })
    return this
}

/**
 * A plain OkHttp client with the user's proxy, for requests that are not Matrix
 * client-server calls (the RTC focus) and for WebSockets that carry binary frames.
 */
fun createProxyOkHttpClient(proxy: ProxySettings?): OkHttpClient =
    OkHttpClient.Builder().applyProxySettings(proxy).build()

/** OkHttp engine for Trixnity 5, routed through the user-configured proxy. */
fun createProxyHttpClientEngine(proxy: ProxySettings?): HttpClientEngine =
    OkHttp.create {
        configureProxy(
            proxy,
            { this.proxy = it },
            { authenticator -> config { proxyAuthenticator(authenticator) } },
        )
    }

/** Common Ktor configuration for Trixnity 5 and the app's plain HTTP clients. */
fun createProxyHttpClientConfig(
    onTokenInvalidated: () -> Unit = { TokenInvalidationDetector.trigger() },
): HttpClientConfig<*>.() -> Unit = {
    // Detect server-side token invalidation (M_UNKNOWN_TOKEN). UIA flows
    // also answer 401, so the body must contain the token error to count.
    HttpResponseValidator {
        validateResponse { response ->
            if (response.status.value == 401) {
                val body = runCatching { response.bodyAsText() }.getOrDefault("")
                if (body.contains("M_UNKNOWN_TOKEN") || body.contains("token is not active")) {
                    onTokenInvalidated()
                }
            }
        }
    }
}

/**
 * Builds a plain Ktor client that routes all traffic through the user-configured proxy.
 * Trixnity 5 itself consumes [createProxyHttpClientEngine] and
 * [createProxyHttpClientConfig] separately.
 */
fun createProxyHttpClientFactory(
    proxy: ProxySettings?,
    onTokenInvalidated: () -> Unit = { TokenInvalidationDetector.trigger() },
): (HttpClientConfig<*>.() -> Unit) -> HttpClient = { extraConfig ->
    // The factory form manages the engine lifecycle: closing this HttpClient also closes OkHttp.
    HttpClient(OkHttp) {
        extraConfig(this)
        createProxyHttpClientConfig(onTokenInvalidated).invoke(this)
        engine {
            configureProxy(
                proxy,
                { this.proxy = it },
                { authenticator -> config { proxyAuthenticator(authenticator) } },
            )
        }
    }
}