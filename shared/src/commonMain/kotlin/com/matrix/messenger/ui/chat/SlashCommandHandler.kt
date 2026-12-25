package com.matrix.messenger.ui.chat

import com.matrix.messenger.data.model.UiEvent
import com.matrix.messenger.i18n.currentStrings

/**
 * Element-style slash commands, extracted from [ChatViewModel] so the command
 * grammar is a standalone, unit-testable collaborator instead of private
 * ViewModel state-machine code.
 */
class SlashCommandHandler(
    private val send: suspend (UiEvent) -> Unit,
    private val emote: suspend (roomId: String, text: String) -> Unit,
    private val join: suspend (target: String) -> Unit,
    private val leave: suspend (roomId: String) -> Unit,
    private val invite: suspend (roomId: String, userId: String) -> Unit,
    private val kick: suspend (roomId: String, userId: String) -> Unit,
    private val ban: suspend (roomId: String, userId: String, reason: String?) -> Unit,
    private val unban: suspend (roomId: String, userId: String) -> Unit,
) {
    /**
     * Returns true when [raw] was a command and must not be sent as a message.
     * Invalid usage throws [IllegalArgumentException] with a localized message.
     */
    suspend fun handle(
        raw: String,
        roomId: String,
    ): Boolean {
        if (!raw.startsWith("/")) return false
        val parts = raw.substring(1).split(' ').filter { it.isNotBlank() }
        val command = parts.firstOrNull()?.lowercase() ?: return false
        val args = parts.drop(1)

        fun requireUser(): String =
            args.firstOrNull()?.takeIf { it.startsWith("@") && it.contains(":") }
                ?: throw IllegalArgumentException(currentStrings.specifyUserId)

        when (command) {
            // "/me" keeps the rest of the line verbatim: collapsing the inner
            // spacing would change what the user actually wrote.
            "me" -> emote(roomId, raw.substring(3).trim())
            "join" -> {
                val target =
                    args.firstOrNull()
                        ?: throw IllegalArgumentException(currentStrings.specifyAliasOrRoomId)
                join(target)
                send(UiEvent.ShowSnackbar(currentStrings.joinedTarget(target)))
            }
            "leave" -> {
                leave(roomId)
                send(UiEvent.ShowSnackbar(currentStrings.leftRoom))
            }
            "invite" -> {
                invite(roomId, requireUser())
                send(UiEvent.ShowSnackbar(currentStrings.invitationSent))
            }
            "kick" -> {
                kick(roomId, requireUser())
                send(UiEvent.ShowSnackbar(currentStrings.memberKicked))
            }
            "ban" -> {
                ban(roomId, requireUser(), args.drop(1).joinToString(" ").ifBlank { null })
                send(UiEvent.ShowSnackbar(currentStrings.memberBanned))
            }
            "unban" -> {
                unban(roomId, requireUser())
                send(UiEvent.ShowSnackbar(currentStrings.memberUnbanned))
            }
            "help" -> send(UiEvent.ShowSnackbar(currentStrings.helpCommands))
            else -> throw IllegalArgumentException(currentStrings.unknownCommand(command))
        }
        return true
    }
}
