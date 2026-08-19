package com.message.alarmbot.service.engine

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.message.alarmbot.model.ChatRoomKey
import com.message.alarmbot.model.ChatRoomType
import com.message.alarmbot.service.engine.model.AdminRoomTextResponse
import com.message.alarmbot.service.engine.model.Command
import com.message.alarmbot.service.engine.model.Group1RoomTextResponse
import com.message.alarmbot.service.engine.model.Group2RoomTextResponse
import com.message.alarmbot.service.engine.model.IndividualRoomTextResponse
import com.message.alarmbot.diagnostics.logging.Logger

/** Owns Kakao notification reply actions and knows how to route text commands. */
class ChatReplyActionRegistry(private val context: Context) {
    private val roomActions = mutableMapOf<String, Notification.Action>()
    private var group1Action: Notification.Action? = null
    private var group2Action: Notification.Action? = null
    private var adminAction: Notification.Action? = null

    fun register(room: ChatRoomKey, action: Notification.Action) {
        Logger.d("[reply.register] room=${room.roomKey} title=${action.title} inputs=${action.remoteInputs?.size ?: 0}")
        when (room.roomKey.toLongOrNull()) {
            ChatRoomType.GroupRoom1.roomKey -> group1Action = action
            ChatRoomType.GroupRoom2.roomKey -> group2Action = action
            ChatRoomType.AdminRoom.roomKey -> adminAction = action
            else -> roomActions[room.roomKey] = action
        }
    }

    fun send(command: Command): Boolean {
        val destination = when (command) {
            is Group1RoomTextResponse -> ChatRoomType.GroupRoom1.roomKey.toString() to command.text
            is Group2RoomTextResponse -> ChatRoomType.GroupRoom2.roomKey.toString() to command.text
            is AdminRoomTextResponse -> ChatRoomType.AdminRoom.roomKey.toString() to command.text
            is IndividualRoomTextResponse -> command.userKey.roomKey to command.text
            else -> return false
        }
        val action = when (command) {
            is Group1RoomTextResponse -> group1Action
            is Group2RoomTextResponse -> group2Action
            is AdminRoomTextResponse -> adminAction
            is IndividualRoomTextResponse -> roomActions[command.userKey.roomKey]
            else -> null
        }
        if (action == null) {
            Logger.e("[reply.missing] destination=${destination.first}")
            return false
        }
        Logger.d("[reply.send] destination=${destination.first}")
        action.sendText(context, destination.second)
        return true
    }

    fun send(room: ChatRoomType, text: String) {
        when (room) {
            ChatRoomType.GroupRoom1 -> group1Action
            ChatRoomType.GroupRoom2 -> group2Action
            ChatRoomType.AdminRoom -> adminAction
            is ChatRoomType.IndividualRoom -> roomActions[room.roomKey.toString()]
        }?.sendText(context, text)
    }

    private fun Notification.Action.sendText(context: Context, text: String) {
        val input = remoteInputs?.firstOrNull() ?: run {
            Logger.e("[reply.no_remote_input] title=$title")
            return
        }
        val intent = Intent().apply {
            val results = Bundle().apply { putCharSequence(input.resultKey, text) }
            RemoteInput.addResultsToIntent(arrayOf(input), this, results)
        }
        try {
            actionIntent.send(context, 0, intent)
            Logger.d("[reply.sent] title=$title")
        } catch (error: PendingIntent.CanceledException) {
            Logger.e("[reply.cancelled] ${error.message}")
        }
    }

}
