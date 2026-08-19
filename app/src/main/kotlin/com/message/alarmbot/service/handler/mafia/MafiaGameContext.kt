package com.message.alarmbot.service.handler.mafia

import com.message.alarmbot.model.ChatRoomKey
import com.message.alarmbot.model.ChatRoomType
import com.message.alarmbot.service.engine.model.Command
import com.message.alarmbot.service.engine.model.DELAY_DEFAULT
import com.message.alarmbot.service.engine.model.Group1RoomTextResponse
import com.message.alarmbot.service.engine.model.Group2RoomTextResponse
import com.message.alarmbot.service.engine.model.None

var GAME_KEY = ChatRoomKey(
    isGroupConversation = true,
    roomName = "임시",
    roomKey = ChatRoomType.GroupRoom1.roomKey.toString()
)

fun makeGroupCommand(text: String, delay: Long = DELAY_DEFAULT): Command =
    when (GAME_KEY.roomKey) {
        ChatRoomType.GroupRoom1.roomKey.toString() -> Group1RoomTextResponse(text, delay)
        ChatRoomType.GroupRoom2.roomKey.toString() -> Group2RoomTextResponse(text, delay)
        else -> None
    }

object MafiaCommands {
    const val HOST_PREFIX = "."
    const val RULE = "규칙"
    const val PARTICIPATE = "참여"
    const val REMAINING_TIME = "시간"
    const val END = "종료"
    const val MISSION = "미션"
    const val CHECK = "확인"
    const val SKIP = "스킵"
}

// Compatibility aliases used by the state handler. Keep command vocabulary in
// one object while the legacy state machine is incrementally decomposed.
const val hostKeyword = MafiaCommands.HOST_PREFIX
const val questionGameRule = MafiaCommands.RULE
const val participateGame = MafiaCommands.PARTICIPATE
const val gameRemainingTime = MafiaCommands.REMAINING_TIME
const val gameEndText = MafiaCommands.END
const val mission = MafiaCommands.MISSION
const val checkGame = MafiaCommands.CHECK
const val timeSkip = MafiaCommands.SKIP

data class MafiaPlayMetaData(
    val hostName: String = "",
    val hostKey: String = "",
    val allPlayers: MutableList<Player> = mutableListOf(),
    val isBeginner: Boolean = false,
    val isStart: Boolean = false,
    var playStep: Int = 0,
    val mission: String = "",
    val missions: List<String> = emptyList()
)

data class RequestData(
    val chatRoomKey: ChatRoomKey,
    val userName: String,
    val userKey: String,
    val text: String
)

fun Player.isUser(userName: String, roomKey: ChatRoomKey): Boolean =
    name == userName || name == roomKey.roomName

