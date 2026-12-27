package com.matrix.messenger

import com.matrix.messenger.data.repository.AccountRegistry
import com.matrix.messenger.data.repository.AccountRegistryStore
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.data.repository.SessionStore
import com.matrix.messenger.data.repository.StoredAccount
import com.matrix.messenger.di.sharedModule
import kotlinx.coroutines.runBlocking
import org.koin.core.context.startKoin
import org.koin.java.KoinJavaComponent.getKoin

/**
 * Smoke test for the account store, Coil and the login path.
 * The loginSmokeTestNoUnsafe Gradle task runs this main against the actual packaged
 * ProGuard jars and a runtime without jdk.unsupported, reproducing the installer
 * environment where DataStore's sun.misc.Unsafe dependency was missing.
 */
fun main(): Unit = runBlocking {
    // Isolated profile: the test must neither touch nor migrate the real desktop data,
    // and the login attempt below would otherwise sign a staging account into it.
    val sandbox = java.nio.file.Files.createTempDirectory("matrixtalk-smoke").toFile()
    System.setProperty("user.home", sandbox.absolutePath)

    // 1. Account registry and preferences must work (write path) on runtimes WITHOUT sun.misc.Unsafe
    val account = StoredAccount(
        id = AccountRegistryStore.newAccountId(), userId = "@smoke:test", deviceId = "DEV",
        homeServer = "https://smoke.test", accessToken = "TOK",
    )
    AccountRegistry.upsert(account, makeActive = true)
    check(AccountRegistry.read().activeAccount?.accessToken == "TOK") { "AccountRegistry roundtrip failed" }
    SessionStore.saveThemeMode("dark")
    check(SessionStore.readThemeMode() == "dark") { "Theme mode roundtrip failed" }
    AccountRegistry.remove(account.id)
    SessionStore.clear()
    println("STORE: OK (no Unsafe required)")

    // 2. Coil network fetcher must work (avatars/attachments; ServiceLoader
    // registration is easily lost to ProGuard in packaged builds)
    com.matrix.messenger.media.setupImageLoader()
    val ctx = coil3.PlatformContext.INSTANCE
    val loader = coil3.SingletonImageLoader.get(ctx)
    val imageResult = runCatching {
        loader.execute(
            coil3.request.ImageRequest.Builder(ctx)
                .data("https://picsum.photos/64")
                .build()
        )
    }
    val image = imageResult.getOrNull()
    // A failure that comes from the network proves the fetcher was reached. A lost
    // ServiceLoader registration never gets that far: no fetcher is found for the data.
    val imageError = (image as? coil3.request.ErrorResult)?.throwable ?: imageResult.exceptionOrNull()
    when {
        image is coil3.request.SuccessResult -> println("COIL: OK (network image loaded)")
        imageError is java.io.IOException || imageError?.javaClass?.simpleName == "HttpException" ->
            println("COIL: SKIPPED (image host unreachable: $imageError)")
        else -> {
            println("COIL FAIL: ${imageError?.stackTraceToString()}")
            kotlin.system.exitProcess(1)
        }
    }

    startKoin { modules(sharedModule) }
    val repo = getKoin().get<MatrixRepository>()
    println("=== smoke test: login with fake credentials on matrix.org ===")
    val result = repo.login("matrix.org", "matrixtalk_smoke_nonexistent", "fakepassword123")
    println("=== RESULT: $result ===")
    if (result.toString().contains("Main dispatcher", ignoreCase = true)) {
        println("!!! DISPATCHER ERROR STILL PRESENT !!!")
        kotlin.system.exitProcess(1)
    }
    if (result.toString().contains("M_FORBIDDEN") || result.toString().contains("Invalid")
        || result.toString().contains("invalid", ignoreCase = true)
    ) {
        println("OK: reached the server, got auth rejection as expected")
        kotlin.system.exitProcess(0)
    }
    println("UNKNOWN RESULT - inspect output above")
    kotlin.system.exitProcess(2)
}
