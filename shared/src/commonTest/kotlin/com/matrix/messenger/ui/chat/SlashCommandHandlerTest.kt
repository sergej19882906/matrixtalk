package com.matrix.messenger.ui.chat

import com.matrix.messenger.data.model.UiEvent
import com.matrix.messenger.i18n.AppLanguage
import com.matrix.messenger.i18n.EnStrings
import com.matrix.messenger.i18n.Localization
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Grammar tests for the slash commands extracted from [ChatViewModel].
 * The handler reads strings through `currentStrings`, so the test pins the
 * language to EN first (in-process, no persistence involved).
 */
class SlashCommandHandlerTest {
    /** The language the app had before this class started. */
    private val previousLanguage = Localization.language.value

    init {
        // The handler reads currentStrings; pin the language to EN in-process.
        Localization.setLanguageForTests(AppLanguage.EN)
    }

    @AfterTest
    fun restorePreviousLanguage() {
        // The language is global state: leaving it on EN would break every
        // other test class that asserts the default (Russian) wording.
        Localization.setLanguageForTests(previousLanguage)
    }

    private class Recorder {
        val events = mutableListOf<UiEvent>()
        val emotes = mutableListOf<Pair<String, String>>()
        val joins = mutableListOf<String>()
        val leaves = mutableListOf<String>()
        val invites = mutableListOf<Pair<String, String>>()
        val kicks = mutableListOf<Pair<String, String>>()
        val bans = mutableListOf<Triple<String, String, String?>>()
        val unbans = mutableListOf<Pair<String, String>>()

        fun handler() =
            SlashCommandHandler(
                send = { events += it },
                emote = { roomId, text -> emotes += roomId to text },
                join = { joins += it },
                leave = { leaves += it },
                invite = { r, u -> invites += r to u },
                kick = { r, u -> kicks += r to u },
                ban = { r, u, reason -> bans += Triple(r, u, reason) },
                unban = { r, u -> unbans += r to u },
            )
    }

    @Test
    fun plainMessageIsNotACommand() =
        runTest {
            val rec = Recorder()
            assertFalse(rec.handler().handle("hello", "!room:server"))
            assertTrue(rec.events.isEmpty())
        }

    @Test
    fun meEmotesTheWholeArgumentLine() =
        runTest {
            val rec = Recorder()
            assertTrue(rec.handler().handle("/me  waves   happily ", "!room:server"))
            assertEquals(listOf("!room:server" to "waves   happily"), rec.emotes.map { (r, t) -> r to t.trim() })
        }

    @Test
    fun joinLeaveInviteRouteToCallbacks() =
        runTest {
            val rec = Recorder()
            val h = rec.handler()
            assertTrue(h.handle("/join #alias:server", "!room:server"))
            assertTrue(h.handle("/leave", "!room:server"))
            assertTrue(h.handle("/invite @bob:server", "!room:server"))
            assertEquals(listOf("#alias:server"), rec.joins)
            assertEquals(listOf("!room:server"), rec.leaves)
            assertEquals(listOf("!room:server" to "@bob:server"), rec.invites)
            // Each successful command confirms with a snackbar.
            assertEquals(3, rec.events.size)
            assertTrue(rec.events.all { it is UiEvent.ShowSnackbar })
        }

    @Test
    fun banTakesOptionalReasonAndUnbanRequiresUser() =
        runTest {
            val rec = Recorder()
            val h = rec.handler()
            assertTrue(h.handle("/ban @spam:server spamming ads", "!room:server"))
            assertTrue(h.handle("/unban @spam:server", "!room:server"))
            assertEquals(Triple("!room:server", "@spam:server", "spamming ads"), rec.bans.single())
            assertEquals("!room:server" to "@spam:server", rec.unbans.single())
        }

    @Test
    fun moderationCommandsRejectNonMatrixUserIds() =
        runTest {
            val rec = Recorder()
            val h = rec.handler()
            val error = assertFailsWith<IllegalArgumentException> { h.handle("/kick bob", "!room:server") }
            assertEquals(EnStrings.specifyUserId, error.message)
            assertFailsWith<IllegalArgumentException> { h.handle("/invite", "!room:server") }
            assertTrue(rec.kicks.isEmpty() && rec.invites.isEmpty())
        }

    @Test
    fun joinWithoutTargetAndUnknownCommandThrowLocalizedErrors() =
        runTest {
            val rec = Recorder()
            val h = rec.handler()
            assertEquals(
                EnStrings.specifyAliasOrRoomId,
                assertFailsWith<IllegalArgumentException> { h.handle("/join", "!r:s") }.message,
            )
            assertEquals(
                EnStrings.unknownCommand("dance"),
                assertFailsWith<IllegalArgumentException> { h.handle("/dance", "!r:s") }.message,
            )
        }

    @Test
    fun helpListsCommandsViaSnackbar() =
        runTest {
            val rec = Recorder()
            assertTrue(rec.handler().handle("/HELP", "!room:server"))
            assertEquals(UiEvent.ShowSnackbar(EnStrings.helpCommands), rec.events.single())
        }
}
