package com.message.alarmbot.service.handler

import com.message.alarmbot.model.Rank
import com.message.alarmbot.service.engine.model.Command
import com.message.alarmbot.service.engine.model.Group1RoomTextResponse
import com.message.alarmbot.service.engine.model.Message
import kotlinx.coroutines.channels.Channel

interface MessageHandler{
    val commandChannel : Channel<Command>
    val contentsName : String

    suspend fun request(message : Message)

    suspend fun rankCheckAndResponse(rank: String, min : Int = 0) : Boolean{
        return if(Rank.getRankByName(rank).rank < min){
            commandChannel.send(Group1RoomTextResponse("랭크가 낮아서 기능을 사용할 수 없습니다."))
            false
        }else {
            true
        }
    }
}