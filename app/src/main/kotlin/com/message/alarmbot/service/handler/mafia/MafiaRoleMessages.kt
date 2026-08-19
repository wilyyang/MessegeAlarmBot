package com.message.alarmbot.service.handler.mafia

import com.message.alarmbot.service.handler.mafia.MafiaText.ASSIGN_JOB_AGENT
import com.message.alarmbot.service.handler.mafia.MafiaText.ASSIGN_JOB_BODYGUARD
import com.message.alarmbot.service.handler.mafia.MafiaText.ASSIGN_JOB_CITIZEN
import com.message.alarmbot.service.handler.mafia.MafiaText.ASSIGN_JOB_DOCTOR
import com.message.alarmbot.service.handler.mafia.MafiaText.ASSIGN_JOB_FOOL
import com.message.alarmbot.service.handler.mafia.MafiaText.ASSIGN_JOB_MAGICIAN
import com.message.alarmbot.service.handler.mafia.MafiaText.ASSIGN_JOB_MAFIA
import com.message.alarmbot.service.handler.mafia.MafiaText.ASSIGN_JOB_POLICE
import com.message.alarmbot.service.handler.mafia.MafiaText.ASSIGN_JOB_POLITICIAN
import com.message.alarmbot.service.handler.mafia.MafiaText.ASSIGN_JOB_SHAMAN
import com.message.alarmbot.service.handler.mafia.MafiaText.ASSIGN_JOB_SOLDIER

fun Player.assignmentMessage(mission: String, confirmation: Boolean = false): String {
    val role = when (this) {
        is Player.Assign.Citizen -> ASSIGN_JOB_CITIZEN
        is Player.Assign.Politician -> ASSIGN_JOB_POLITICIAN
        is Player.Assign.Agent -> ASSIGN_JOB_AGENT
        is Player.Assign.Soldier -> ASSIGN_JOB_SOLDIER
        is Player.Assign.Police -> ASSIGN_JOB_POLICE
        is Player.Assign.Shaman -> ASSIGN_JOB_SHAMAN
        is Player.Assign.Doctor -> ASSIGN_JOB_DOCTOR
        is Player.Assign.Bodyguard -> ASSIGN_JOB_BODYGUARD
        is Player.Assign.Magician -> ASSIGN_JOB_MAGICIAN
        is Player.Assign.Fool -> ASSIGN_JOB_FOOL
        is Player.Assign.Mafia -> "$ASSIGN_JOB_MAFIA\n- 미션을 꼭 수행 해주세요!\n- 미션 : $mission"
        else -> return ""
    }
    return if (confirmation) "[재확인]$role" else role
}
