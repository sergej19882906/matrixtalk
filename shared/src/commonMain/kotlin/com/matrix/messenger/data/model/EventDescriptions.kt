package com.matrix.messenger.data.model

import com.matrix.messenger.i18n.AppStrings
import com.matrix.messenger.i18n.currentStrings

/**
 * Human-readable descriptions of room state events, rendered as centered
 * system rows in the timeline (Element style: "X joined the room").
 */
object EventDescriptions {

    fun member(
        membership: String,
        sender: String,
        subject: String,
        newDisplayName: String?,
        previousMembership: String? = null,
        previousDisplayName: String? = null,
        strings: AppStrings = currentStrings
    ): String = when (membership) {
            "join" -> when {
                previousMembership == "join" && previousDisplayName != newDisplayName ->
                    strings.eventDisplayNameChanged(subject, newDisplayName)
                previousMembership == "join" -> strings.eventProfileUpdated(subject)
                previousMembership == null -> strings.eventMemberInfoUpdated(sender, subject)
                sender == subject -> strings.eventJoined(sender)
                else -> strings.eventAdded(sender, subject)
            }
            "invite" -> strings.eventInvited(sender, subject)
            "ban" -> strings.eventBanned(sender, subject)
            "leave" ->
                if (sender == subject) strings.eventLeft(sender)
                else strings.eventKicked(sender, subject)
            "knock" -> strings.eventKnocking(subject)
            else -> strings.eventMembershipChanged(sender, subject, membership)
        }

    fun topic(sender: String, topic: String?, strings: AppStrings = currentStrings): String =
        strings.eventTopicChanged(sender, topic)

    fun roomName(sender: String, name: String?, strings: AppStrings = currentStrings): String =
        strings.eventNameChanged(sender, name)

    fun avatarChanged(sender: String, strings: AppStrings = currentStrings): String =
        strings.eventAvatarChanged(sender)
}
