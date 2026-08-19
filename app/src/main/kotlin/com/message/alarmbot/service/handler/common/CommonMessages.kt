package com.message.alarmbot.service.handler.common

import com.message.alarmbot.model.FOLDING_TEXT
import com.message.alarmbot.service.handler.mafia.arrayOfMafiaMissions

fun mafiaMissionText(): String = buildString {
    appendLine("🎲 마피아 미션")
    appendLine(FOLDING_TEXT)
    append(arrayOfMafiaMissions.joinToString("\n"))
}
