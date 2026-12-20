package com.matrix.messenger.call.livekit

import android.os.Build
import com.matrix.messenger.platform.appVersionName

/** What the LiveKit server learns about this client from the websocket URL. */
internal actual fun liveKitClientInfo(): LiveKitClientInfo = LiveKitClientInfo(
    sdk = "android",
    version = appVersionName(),
    os = "android",
    osVersion = Build.VERSION.RELEASE.orEmpty(),
    deviceModel = listOf(Build.MANUFACTURER, Build.MODEL).filter { it.isNotBlank() }.joinToString(" "),
    network = "",
)
