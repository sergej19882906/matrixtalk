package com.matrix.messenger.i18n

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class LocalizationTest {
    @Test
    fun languageCodesMapWithRussianFallback() {
        assertEquals(AppLanguage.RU, AppLanguage.fromCode("ru"))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("EN"))
        assertEquals(AppLanguage.RU, AppLanguage.fromCode(null))
        assertEquals(AppLanguage.RU, AppLanguage.fromCode("de"))
    }

    @Test
    fun bothLanguagesAreCompleteAndDistinct() {
        val pairs = listOf(
            RuStrings.languageName to EnStrings.languageName,
            RuStrings.chats to EnStrings.chats,
            RuStrings.settingsTitle to EnStrings.settingsTitle,
            RuStrings.actionReply to EnStrings.actionReply,
            RuStrings.deepLinkJoinTitle to EnStrings.deepLinkJoinTitle,
        )
        pairs.forEach { (ru, en) ->
            assertTrue(ru.isNotBlank())
            assertTrue(en.isNotBlank())
            assertNotEquals(ru, en)
        }
    }
}
