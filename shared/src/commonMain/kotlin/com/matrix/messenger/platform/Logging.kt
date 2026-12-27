package com.matrix.messenger.platform

import de.connect2x.lognity.api.backend.Backend
import de.connect2x.lognity.backend.DefaultBackend

private var lognityInstalled = false

/**
 * Installs the lognity backend so Trixnity 5 logs are emitted on all platforms
 * (by default lognity discards everything through [de.connect2x.lognity.api.backend.NoopBackend]).
 * The default level can be overridden with the `lognity.default.level` system
 * property or the `LOGNITY_DEFAULT_LEVEL` environment variable.
 */
fun installLognityLogging() {
    if (lognityInstalled) return
    lognityInstalled = true
    if (Backend.name == DefaultBackend.name) return
    Backend.set(DefaultBackend)
}
