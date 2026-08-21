package com.alarmbot.feature.mafia

import com.alarmbot.engine.model.Command
import com.alarmbot.engine.model.DELAY_DEFAULT
import com.alarmbot.engine.model.Group1RoomTextResponse
import com.alarmbot.engine.model.Group2RoomTextResponse
import com.alarmbot.engine.model.None
import com.alarmbot.model.ChatRoomKey
import com.alarmbot.model.ChatRoomType

var GAME_KEY = ChatRoomKey(
    isGroupConversation = true,
    roomName = MafiaKeyword.PLACEHOLDER_ROOM_NAME,
    roomKey = ChatRoomType.GroupRoom1.roomKey.toString()
)

fun makeGroupCommand(text: String, delay: Long = DELAY_DEFAULT): Command =
    when (GAME_KEY.roomKey) {
        ChatRoomType.GroupRoom1.roomKey.toString() -> Group1RoomTextResponse(text, delay)
        ChatRoomType.GroupRoom2.roomKey.toString() -> Group2RoomTextResponse(text, delay)
        else -> None
    }
