package com.alarmbot.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.alarmbot.diagnostics.logging.Logger
import com.alarmbot.model.ChatRoomType
import com.alarmbot.model.FOLDING_TEXT
import com.alarmbot.engine.model.Command
import com.alarmbot.engine.model.LikeWeeklyRanking
import com.alarmbot.engine.model.MacroKakaoTalkRoomNews
import com.alarmbot.engine.model.None
import com.alarmbot.engine.model.OpenExternalUrl
import com.alarmbot.engine.model.QuizEnd
import com.alarmbot.engine.model.QuizStart
import com.alarmbot.engine.model.ResetMemberPoint
import com.alarmbot.engine.model.UpdateKakaoMembers
import com.alarmbot.engine.usecase.UseCasePoint
import com.alarmbot.exec.ShellCommandRunner
import com.alarmbot.feature.quiz.QuizContent
import com.alarmbot.kakao.ChatMembersObserver
import com.alarmbot.storage.database.member.model.MemberData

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
            MacroKakaoTalkRoomNews -> ShellCommandRunner.runNewsMacroScript()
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
    }
}
