package com.matrix.messenger.i18n

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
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

    @Test
    fun appLanguageBelarusianCodeIsBe() {
        assertEquals("be", AppLanguage.BY.code)
    }

    @Test
    fun stringsForBelarusianIsDistinctAndComplete() {
        val by = Localization.stringsFor(AppLanguage.BY)
        val ru = Localization.stringsFor(AppLanguage.RU)
        val en = Localization.stringsFor(AppLanguage.EN)
        assertNotSame(ru, by)
        assertNotSame(en, by)
        // Key labels are translated, and the language picker shows the native name.
        assertEquals("Беларуская", by.languageBelarusian)
        assertEquals("Пацвердзіць", by.confirm)
    }

    @Test
    fun setBelarusianLanguageUpdatesStrings() {
        try {
            Localization.setLanguageForTests(AppLanguage.BY)
            assertEquals(AppLanguage.BY, Localization.language.value)
            assertEquals("Беларуская", Localization.strings.value.languageBelarusian)
        } finally {
            Localization.setLanguageForTests(AppLanguage.RU)
        }
    }
}
