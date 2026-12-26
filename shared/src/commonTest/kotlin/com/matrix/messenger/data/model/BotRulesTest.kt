package com.matrix.messenger.data.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BotRulesTest {

    @Test
    fun aBotIsSpottedByItsName() {
        val rules = BotRules()
        assertTrue(rules.ruleFor("@telegram_bot:example.org", null).isBot)
        assertTrue(rules.ruleFor("@alice:example.org", "Telegram Bot").isBot)
        assertFalse(rules.ruleFor("@alice:example.org", "Alice").isBot)
    }

    @Test
    fun theRuleOfABotWinsOverTheHeuristic() {
        val rules = BotRules(
            byUser = mapOf(
                "@helper:example.org" to BotRule(isBot = true),
                "@telegram_bot:example.org" to BotRule(isBot = false),
            ),
        )
        // A user without "bot" in the name can be declared a bot.
        assertTrue(rules.ruleFor("@helper:example.org", "Helper").isBot)
        // A bot can be treated as an ordinary user.
        assertFalse(rules.ruleFor("@telegram_bot:example.org", null).isBot)
    }

    @Test
    fun theMessagesOfAMutedBotAreHidden() {
        val rules = BotRules(
            byUser = mapOf("@telegram_bot:example.org" to BotRule(isBot = true, muted = true)),
        )
        assertTrue(rules.hidesMessages("@telegram_bot:example.org", null))
        assertFalse(rules.hidesMessages("@alice:example.org", null))
    }

    @Test
    fun theMessagesOfAllBotsCanBeHidden() {
        val rules = BotRules(showBotMessages = false)
        // The switch hides the messages of the bots, not of the people.
        assertTrue(rules.hidesMessages("@telegram_bot:example.org", null))
        assertFalse(rules.hidesMessages("@alice:example.org", null))
    }

    @Test
    fun aUserWithoutARuleKeepsItsMessages() {
        val rules = BotRules(showBotMessages = true)
        assertFalse(rules.hidesMessages("@telegram_bot:example.org", null))
    }

    @Test
    fun theBadgeFollowsTheRule() {
        val rules = BotRules(
            byUser = mapOf(
                "@quiet_bot:example.org" to BotRule(isBot = true, showBadge = false),
            ),
        )
        val rule = rules.ruleFor("@quiet_bot:example.org", null)
        assertTrue(rule.isBot)
        assertFalse(rule.showBadge)
        // Without a rule the badge follows the heuristic.
        val plain = rules.ruleFor("@alice:example.org", "Alice")
        assertEquals(false, plain.isBot)
        assertEquals(false, plain.showBadge)
    }
}
