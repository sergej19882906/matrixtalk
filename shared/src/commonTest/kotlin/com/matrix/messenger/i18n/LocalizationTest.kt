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
        val pairs =
            listOf(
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
        assertTrue(ru !== by)
        assertTrue(en !== by)
        // Key labels are translated, and the language picker shows the native name.
        assertEquals("Беларуская", by.languageBelarusian)
        assertEquals("Пацвердзіць", by.confirm)
    }

    @Test
    fun belarusianLabelsAreTranslatedAndUseBelarusianOrthography() {
        val values =
            listOf(
                ByStrings.search,
                ByStrings.cancel,
                ByStrings.chats,
                ByStrings.newChat,
                ByStrings.settingsTitle,
                ByStrings.actionLogin,
                ByStrings.actionReply,
                ByStrings.roomsCount(3),
                ByStrings.threadTitle,
                ByStrings.threadReply(2),
                ByStrings.weekdayName(1),
                ByStrings.monthName(1),
                ByStrings.errorUnknown,
                ByStrings.pushStatusUnavailable,
                ByStrings.crossSigningNotConfigured,
                ByStrings.verifyMatch,
                ByStrings.leaveRoomAction,
                ByStrings.bridgeCategory("messengers"),
            )
        values.forEach { value ->
            assertTrue(value.isNotBlank())
            listOf('и', 'щ', 'ъ', 'И', 'Щ', 'Ъ').forEach { letter ->
                assertTrue(!value.contains(letter), "Belarusian string contains Russian-only letter '$letter': $value")
            }
        }
        assertEquals("Пошук", ByStrings.search)
        assertEquals("Новы чат", ByStrings.newChat)
        assertEquals("Налады", ByStrings.settingsTitle)
        assertEquals("Адказаць", ByStrings.actionReply)
        assertEquals("Панядзелак", ByStrings.weekdayName(1))
        assertEquals("студзеня", ByStrings.monthName(1))
        assertEquals("Нітка", ByStrings.threadTitle)
        assertNotEquals(RuStrings.search, ByStrings.search)
        assertNotEquals(RuStrings.errorUnknown, ByStrings.errorUnknown)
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
