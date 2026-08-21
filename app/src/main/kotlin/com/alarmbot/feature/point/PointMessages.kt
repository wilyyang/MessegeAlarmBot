package com.alarmbot.feature.point

import com.alarmbot.model.FOLDING_TEXT
import com.alarmbot.model.Rank
import com.alarmbot.storage.database.member.model.MemberData

object PointMessages {
    const val SELF_TARGET_ERROR = "자기 자신에게 좋아요나 싫어요를 할 수 없습니다."

    fun overallRanking(likes: List<MemberData>, dislikes: List<MemberData>): String {
        var responseText = "🏆 유저 전체 랭킹!\n$FOLDING_TEXT\n"
        responseText += "[좋아요! 랭킹]\n"
        responseText += likes.mapIndexed { index, it ->
            if (it.likes > 0) "${index + 1}. ${it.latestName} : ${it.likes}\n" else ""
        }.joinToString("")

        responseText += "\n\n[싫어요! 랭킹]\n"
        responseText += dislikes.mapIndexed { index, it ->
            if (it.dislikes > 0) "${index + 1}. ${it.latestName} : ${it.dislikes}\n" else ""
        }.joinToString("")
        return responseText
    }

    fun weeklyRanking(likesWeekly: List<MemberData>, dislikesWeekly: List<MemberData>): String {
        var responseText = "🏆 유저 주간 랭킹!\n$FOLDING_TEXT\n"
        responseText += "[주간 좋아요! 랭킹]\n"
        responseText += likesWeekly.mapIndexed { index, it ->
            if (it.likesWeekly > 0) "${index + 1}. ${it.latestName} : ${it.likesWeekly}\n" else ""
        }.joinToString("")

        responseText += "\n\n[주간 싫어요! 랭킹]\n"
        responseText += dislikesWeekly.mapIndexed { index, it ->
            if (it.dislikesWeekly > 0) "${index + 1}. ${it.latestName} : ${it.dislikesWeekly}\n" else ""
        }.joinToString("")
        return responseText
    }

    fun likeGiven(
        giverName: String,
        targetName: String,
        isLikeText: String,
        point: Long,
        currentScore: Long,
        previousRankName: String,
        newRank: Rank
    ): String = "${giverName}님이 ${targetName}님에게 " +
        "$isLikeText +${point}! " +
        "(${targetName}의 현재 $isLikeText : $currentScore)" +
        if (previousRankName != newRank.name) {
            "\n계급이 변경되었습니다. (${Rank.getRankByName(previousRankName).korName} -> ${newRank.korName})"
        } else ""

    fun noPointOrTarget(userName: String, giftPoints: Long): String =
        "${userName}님의 증정 포인트가 없거나 대상이 없습니다. (현재 포인트 : $giftPoints)"
}
