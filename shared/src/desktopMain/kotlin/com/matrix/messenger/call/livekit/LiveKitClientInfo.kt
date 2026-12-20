package com.matrix.messenger.call.livekit

import com.matrix.messenger.platform.appVersionName

/**
 * What the LiveKit server learns about this client from the websocket URL. The desktop build
 * binds the native WebRTC library like the C++ SDK does, so it reports that SDK: the server
 * treats it as a plain libwebrtc client and derives nothing from the HTTP user agent.
 */
internal actual fun liveKitClientInfo(): LiveKitClientInfo {
    val osName = System.getProperty("os.name").orEmpty()
    val os = when {
        osName.startsWith("Windows", ignoreCase = true) -> "windows"
        osName.startsWith("Mac", ignoreCase = true) -> "macos"
        osName.contains("Linux", ignoreCase = true) -> "linux"
        else -> osName.lowercase()
    }
    return LiveKitClientInfo(
        sdk = "cpp",
        version = appVersionName(),
        os = os,
        osVersion = System.getProperty("os.version").orEmpty(),
        deviceModel = System.getProperty("os.arch").orEmpty(),
        network = "",
    )
}
