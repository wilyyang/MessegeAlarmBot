package com.message.alarmbot.service

import android.app.Notification
import android.app.Person
import android.os.Bundle
import android.os.Parcelable
import android.service.notification.StatusBarNotification
import com.message.alarmbot.model.ChatRoomKey
import com.message.alarmbot.model.KAKAO_PACKAGE_NAME
import com.message.alarmbot.model.REPLY_ACTION_INDEX

data class KakaoNotificationReply(
    val room: ChatRoomKey,
    val sender: Person,
    val action: Notification.Action,
    val text: String
)

/** Converts a Kakao status-bar notification into the bot's reply model. */
class KakaoNotificationParser {
    fun parse(sbn: StatusBarNotification?): KakaoNotificationReply? {
        if (sbn?.packageName != KAKAO_PACKAGE_NAME) return null
        val notification = sbn.notification ?: return null
        val text = notification.extras.getCharSequence(Notification.EXTRA_TEXT)
            ?.toString()
            ?.takeIf(String::isNotBlank)
            ?: return null
        val sender = notification.sender() ?: return null
        val room = notification.roomKey(sbn.key, sender) ?: return null
        val action = notification.actions?.getOrNull(REPLY_ACTION_INDEX) ?: return null
        return KakaoNotificationReply(room, sender, action, text)
    }

    private fun Notification.sender(): Person? {
        val messages = extras.getParcelableArray(MESSAGES_KEY, Parcelable::class.java)
        val firstMessage = messages?.firstOrNull() as? Bundle ?: return null
        return firstMessage.getParcelable(SENDER_PERSON_KEY, Person::class.java)
    }

    private fun Notification.roomKey(sbnKey: String, sender: Person): ChatRoomKey? {
        // Kakao's open-chat notifications may incorrectly mark group
        // conversations as non-group. The numeric sbn key segment is the
        // actual chat-room key and must take precedence.
        val notificationId = sbnKey.split(KEY_SEPARATOR).getOrNull(ROOM_KEY_INDEX)
        if (notificationId?.toLongOrNull() != null) {
            val roomName = extras.getString(Notification.EXTRA_SUB_TEXT).orEmpty()
            return ChatRoomKey(true, roomName, notificationId)
        }
        val isGroup = extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)
        val roomName = extras.getString(Notification.EXTRA_SUB_TEXT).orEmpty()
        if (isGroup && roomName.isNotBlank()) {
            val groupId = notificationId ?: return null
            return ChatRoomKey(true, roomName, groupId)
        }
        val senderName = sender.name?.toString()?.takeIf(String::isNotBlank) ?: return null
        return ChatRoomKey(false, senderName, senderName)
    }

    private companion object {
        const val MESSAGES_KEY = "android.messages"
        const val SENDER_PERSON_KEY = "sender_person"
        const val KEY_SEPARATOR = "|"
        const val ROOM_KEY_INDEX = 3
    }
}
