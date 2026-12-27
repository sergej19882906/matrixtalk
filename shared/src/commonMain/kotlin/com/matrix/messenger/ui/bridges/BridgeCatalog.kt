package com.matrix.messenger.ui.bridges

/** One bridge the app knows: its name, its protocol and its image. */
internal data class BridgeInfo(
    val name: String,
    val protocol: String,
    /** Bridge id (telegram, whatsapp, ...), used for the localization. */
    val id: String,
    /** Category id: "messengers", "networks", "integrations". */
    val category: String,
    /** Our GHCR image slug (matrixtalk-<image>), null when none is published. */
    val image: String? = null,
)

/** The bridges the app offers. */
internal val bridges = listOf(
    BridgeInfo("Telegram", "mautrix-telegram", "telegram", "messengers", image = "mautrix-telegram"),
    BridgeInfo("WhatsApp", "mautrix-whatsapp", "whatsapp", "messengers", image = "mautrix-whatsapp"),
    BridgeInfo("Signal", "mautrix-signal", "signal", "messengers", image = "mautrix-signal"),
    BridgeInfo("Meta (Facebook, Instagram)", "mautrix-meta", "meta", "messengers", image = "mautrix-meta"),
    BridgeInfo("Google Messages", "mautrix-gmessages", "gmessages", "messengers", image = "mautrix-gmessages"),
    BridgeInfo("Discord", "mautrix-discord", "discord", "messengers", image = "mautrix-discord"),
    BridgeInfo("Slack", "mautrix-slack", "slack", "messengers"),
    BridgeInfo("IRC", "heisenbridge", "irc", "networks", image = "heisenbridge"),
    BridgeInfo("XMPP", "biboumi / matrix-xmpp", "xmpp", "networks"),
    BridgeInfo("Email", "mautrix-email", "email", "networks"),
    BridgeInfo("GitHub / GitLab / Jira", "matrix-hookshot", "hookshot", "integrations", image = "hookshot"),
    BridgeInfo("RSS / Atom", "mautrix-rss", "rss", "integrations")
)

/** The bridge with this id; null when the app does not know it. */
internal fun bridgeById(bridgeId: String): BridgeInfo? =
    bridges.firstOrNull { it.id == bridgeId }
