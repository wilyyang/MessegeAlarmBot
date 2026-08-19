package com.message.alarmbot.service.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.message.alarmbot.diagnostics.logging.Logger
import com.message.alarmbot.model.ChatRoomType
import com.message.alarmbot.model.FOLDING_TEXT
import com.message.alarmbot.service.engine.model.Command
import com.message.alarmbot.service.engine.model.LikeWeeklyRanking
import com.message.alarmbot.service.engine.model.MacroKakaoTalkRoomNews
import com.message.alarmbot.service.engine.model.None
import com.message.alarmbot.service.engine.model.OpenExternalUrl
import com.message.alarmbot.service.engine.model.QuizEnd
import com.message.alarmbot.service.engine.model.QuizStart
import com.message.alarmbot.service.engine.model.ResetMemberPoint
import com.message.alarmbot.service.engine.model.UpdateKakaoMembers
import com.message.alarmbot.service.engine.usecase.UseCasePoint
import com.message.alarmbot.service.handler.quiz.QuizContent
import com.message.alarmbot.service.kakao.ChatMembersObserver
import com.message.alarmbot.storage.database.member.model.MemberData

/** Executes non-text commands; text responses are delegated to the registry. */
class CommandExecutor(
    private val context: Context,
    private val replyActions: ChatReplyActionRegistry,
    private val pointUseCase: UseCasePoint,
    private val quizHandler: QuizContent,
    private val membersObserver: ChatMembersObserver
) {
    suspend fun execute(command: Command) {
        if (command !is None) Logger.v("[command] $command")
        if (replyActions.send(command)) return

        when (command) {
            ResetMemberPoint -> resetDailyPoints()
            LikeWeeklyRanking -> publishWeeklyRanking()
            UpdateKakaoMembers -> updateKakaoMembers()
            MacroKakaoTalkRoomNews -> runNewsMacro()
            QuizStart -> quizHandler.sendQuizStart()
            QuizEnd -> quizHandler.sendQuizEnd()
            is OpenExternalUrl -> openExternalUrl(command.url)
            else -> Unit
        }
    }

    private fun openExternalUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }.onFailure { error ->
            Logger.e("[youtube] 외부 재생 앱 실행 실패: ${error.message}")
        }
    }

    private suspend fun resetDailyPoints() {
        pointUseCase.resetAllMembersGiftPoints()
        replyActions.send(ChatRoomType.GroupRoom1, DAILY_POINTS_MESSAGE)
    }

    private suspend fun publishWeeklyRanking() {
        val title = buildList {
            pointUseCase.updatePrimeMinister()?.let {
                add("* 새로운 야당대표는 ${it.latestName}님 입니다!")
            }
            pointUseCase.updateSeoulMayor()?.let {
                add("* 새로운 서울시장은 ${it.latestName}님 입니다!")
            }
        }.joinToString("\n\n")
        val (likes, dislikes) = pointUseCase.getTop10MembersByLikesAndDislikesWeekly()
        val ranking = buildString {
            if (title.isNotBlank()) appendLine(title).appendLine()
            appendLine("* 한주간 랭킹 입니다! * $FOLDING_TEXT")
            appendLine()
            appendLine("[주간 좋아요! 랭킹]")
            appendRanking(likes, MemberData::likesWeekly)
            appendLine().appendLine()
            appendLine("[주간 싫어요! 랭킹]")
            appendRanking(dislikes, MemberData::dislikesWeekly)
        }.trimEnd()

        pointUseCase.resetAllMembersWeeklyLikesAndDislikes()
        replyActions.send(ChatRoomType.GroupRoom1, ranking)
    }

    private suspend fun updateKakaoMembers() {
        val result = if (membersObserver.walCheckpoint()) "성공" else "실패"
        replyActions.send(ChatRoomType.GroupRoom1, "유저 업데이트 $result")
    }

    private fun runNewsMacro() {
        try {
            val exitCode = Runtime.getRuntime()
                .exec(arrayOf("su", "-c", "sh \"$NEWS_MACRO_PATH\""))
                .waitFor()
            Logger.d("[macro] 스크립트 종료 코드: $exitCode")
        } catch (error: Exception) {
            Logger.e("[macro] 스크립트 실행 실패 ${error.message}")
        }
    }

    private fun StringBuilder.appendRanking(
        members: List<MemberData>,
        score: (MemberData) -> Long
    ) {
        members.filter { score(it) > 0 }.forEachIndexed { index, member ->
            appendLine("${index + 1}. ${member.latestName} : ${score(member)}")
        }
    }

    private companion object {
        const val DAILY_POINTS_MESSAGE = "데일리 포인트가 지급되었습니다!"
        const val NEWS_MACRO_PATH = "/storage/emulated/0/Documents/ChatBot/news_macro.sh"
    }
}
