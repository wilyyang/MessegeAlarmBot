package com.alarmbot.core.notification

import android.app.Notification
import android.app.Person
import android.os.Bundle
import android.os.Parcelable
import android.service.notification.StatusBarNotification
import com.alarmbot.model.ChatRoomKey
import com.alarmbot.model.KAKAO_PACKAGE_NAME
import com.alarmbot.model.REPLY_ACTION_INDEX
import com.alarmbot.util.logging.Logger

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
        // A comment posted in a Kakao thread produces a notification whose reply
        // action targets that thread. Registering it would route every later bot
        // response into the thread instead of the main chat, so skip it.
        val threadId = notification.threadId()
        if (threadId != MAIN_CHAT_THREAD_ID) {
            Logger.d("[reply.skip_thread] room=${room.roomKey} threadId=$threadId")
            return null
        }
        val action = notification.actions?.getOrNull(REPLY_ACTION_INDEX) ?: return null
        return KakaoNotificationReply(room, sender, action, text)
    }

    private fun Notification.threadId(): Long {
        if (extras.containsKey(THREAD_ID_KEY)) return extras.getLong(THREAD_ID_KEY)
        val messages = extras.getParcelableArray(MESSAGES_KEY, Parcelable::class.java)
        val lastMessage = messages?.lastOrNull() as? Bundle ?: return MAIN_CHAT_THREAD_ID
        return lastMessage.getBundle(MESSAGE_EXTRAS_KEY)?.getLong(THREAD_ID_KEY) ?: MAIN_CHAT_THREAD_ID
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
        // The notification tag is "<myUserId>_<chatId>", and the shortcut id is
        // the bare chat id.
        val notificationId = shortcutId?.takeIf { it.toLongOrNull() != null }
            ?: sbnKey.split(KEY_SEPARATOR).getOrNull(ROOM_KEY_INDEX)?.substringAfterLast(TAG_SEPARATOR)
        val isGroup = extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)
        val roomName = extras.getString(Notification.EXTRA_SUB_TEXT).orEmpty()
        if (notificationId?.toLongOrNull() != null) {
            // 1:1 rooms are also addressed by the sender's name (mafia DMs).
            val name = if (isGroup) roomName else sender.name?.toString().orEmpty()
            return ChatRoomKey(isGroup, name, notificationId)
        }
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
        const val TAG_SEPARATOR = "_"
        const val THREAD_ID_KEY = "threadId"
        const val MESSAGE_EXTRAS_KEY = "extras"
        const val MAIN_CHAT_THREAD_ID = 0L
    }
}
