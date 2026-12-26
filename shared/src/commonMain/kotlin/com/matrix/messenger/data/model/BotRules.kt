package com.matrix.messenger.data.model

import kotlinx.serialization.Serializable

/**
 * What the client does with one bot.
 *
 * The rule of a bot wins over the heuristic that spots bots by their name: a
 * user can be declared a bot even without "bot" in the name, and a bot can be
 * treated as an ordinary user.
 */
@Serializable
data class BotRule(
    /** The user is a bot: the badge and the other bot rules apply. */
    val isBot: Boolean = true,
    /** The messages of the bot are hidden in the chat. */
    val muted: Boolean = false,
    /** The badge is shown next to the name of the bot. */
    val showBadge: Boolean = true,
    /**
     * The commands the bot understands (e.g. "tg", "link"); they are offered as
     * a hint when the input starts with the prefix of a command.
     */
    val commands: List<String> = emptyList(),
)

/** The bot rules of one account. */
@Serializable
data class BotRules(
    /** null = the messages of the bots are shown (the default). */
    val showBotMessages: Boolean? = null,
    /** The rule of every bot the user configured, by the user id of the bot. */
    val byUser: Map<String, BotRule> = emptyMap(),
) {
    /**
     * The rule of a bot.
     *
     * Without a rule of its own the bot is spotted by its name, the way Element
     * does it.
     */
    fun ruleFor(userId: String, displayName: String?): BotRule {
        byUser[userId]?.let { return it }
        val bot = isBotUser(userId, displayName)
        return BotRule(isBot = bot, showBadge = bot)
    }

    /**
     * Whether the messages of the bot are hidden.
     *
     * The rule of the bot wins; without one the global switch decides, and it
     * hides the messages of every bot (the spotted ones included).
     */
    fun hidesMessages(userId: String, displayName: String?): Boolean {
        val rule = byUser[userId]
        if (rule != null) return rule.muted && rule.isBot
        if (showBotMessages == false) return isBotUser(userId, displayName)
        return false
    }
}

/**
 * The badge of a message follows the bot rules of the account.
 *
 * The rules may change while the room is open, so the badge is applied to the
 * messages that are shown.
 */
fun Message.withBotRules(rules: BotRules): Message {
    val rule = rules.ruleFor(senderId, senderName)
    val badge = rule.isBot && rule.showBadge
    return if (isBot == rule.isBot && showBotBadge == badge) {
        this
    } else {
        copy(isBot = rule.isBot, showBotBadge = badge)
    }
}

/** The badge of a member follows the bot rules of the account. */
fun RoomMemberInfo.withBotRules(rules: BotRules): RoomMemberInfo {
    val rule = rules.ruleFor(userId, name)
    val badge = rule.isBot && rule.showBadge
    return if (isBot == rule.isBot && showBotBadge == badge) {
        this
    } else {
        copy(isBot = rule.isBot, showBotBadge = badge)
    }
}

/**
 * One bot the account knows.
 *
 * The bots of the bridges are found in the rooms (the `m.bridge` state names
 * them); the user can add the others by their user id.
 */
data class BotInfo(
    val userId: String,
    val name: String? = null,
    /** The network the bot belongs to ("Telegram", "IRC", ...); null for a manual bot. */
    val network: String? = null,
    /** The bot was found in the rooms of the account, not added by hand. */
    val isBridgeBot: Boolean = false,
)
