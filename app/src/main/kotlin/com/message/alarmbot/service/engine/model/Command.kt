package com.message.alarmbot.service.engine.model

import com.message.alarmbot.model.ChatRoomKey

const val DELAY_DEFAULT = 500L
abstract class Command(open val delayMilliSeconds: Long)

object None : Command(DELAY_DEFAULT)
data class Group1RoomTextResponse(val text: String, override val delayMilliSeconds : Long = DELAY_DEFAULT) : Command(delayMilliSeconds)
data class Group2RoomTextResponse(val text: String, override val delayMilliSeconds : Long = DELAY_DEFAULT) : Command(delayMilliSeconds)
data class AdminRoomTextResponse(val text: String, override val delayMilliSeconds : Long = DELAY_DEFAULT) : Command(delayMilliSeconds)
data class IndividualRoomTextResponse(val userKey: ChatRoomKey, val text: String, override val delayMilliSeconds : Long = DELAY_DEFAULT) : Command(delayMilliSeconds)

data object ResetMemberPoint : Command(DELAY_DEFAULT)
data object LikeWeeklyRanking : Command(DELAY_DEFAULT)
data object UpdateKakaoMembers : Command(DELAY_DEFAULT)
data object MacroKakaoTalkRoomNews : Command(DELAY_DEFAULT)
data object QuizStart : Command(DELAY_DEFAULT)
data object QuizEnd : Command(DELAY_DEFAULT)
data class OpenExternalUrl(val url: String) : Command(DELAY_DEFAULT)
