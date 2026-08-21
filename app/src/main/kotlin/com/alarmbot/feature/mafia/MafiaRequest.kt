package com.alarmbot.feature.mafia

import com.alarmbot.model.ChatRoomKey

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
