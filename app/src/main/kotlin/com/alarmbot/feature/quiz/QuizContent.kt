package com.alarmbot.feature.quiz

import com.alarmbot.engine.model.AdminRoomTextResponse
import com.alarmbot.engine.model.Command
import com.alarmbot.engine.model.Group1RoomTextResponse
import com.alarmbot.engine.model.Message
import com.alarmbot.feature.MessageHandler
import com.alarmbot.model.ChatRoomType
import com.alarmbot.storage.database.member.dao.MemberDatabaseDao
import com.alarmbot.storage.database.quiz.dao.QuizDatabaseDao
import com.alarmbot.storage.database.quiz.model.QuizData
import com.alarmbot.util.timing.toTimeFormatDate
import kotlinx.coroutines.channels.Channel

class QuizContent(
    override val commandChannel: Channel<Command>,
    private val quizDatabaseDao: QuizDatabaseDao,
    private val memberDatabaseDao: MemberDatabaseDao
) : MessageHandler {
    override val contentsName: String = "퀴즈"
    private var isQuiz = false
    private var currentQuiz: QuizData? = null
    private var isActive = true

    override suspend fun request(message: Message) {
        val user = memberDatabaseDao.getMember(message.userId).getOrNull(0)
        // Compare room keys, not types: group and admin keys may be the same room
        // (e.g. while testing), and a message only gets the first matching type.
        val roomKey = message.type.roomKey
        if (roomKey == ChatRoomType.GroupRoom1.roomKey && isActive) {
            if (message is Message.Talk && user != null) {
                if (isQuiz) {
                    currentQuiz?.let { quiz ->
                        if (message.text.trim() == quiz.answer.trim()) {
                            memberDatabaseDao.updateMemberGiftPoints(user.userId, user.giftPoints + 1)
                            resetQuiz()
                            commandChannel.send(Group1RoomTextResponse(text = QuizMessages.correctAnswer(quiz.quiz, user.latestName)))
                        }
                    }
                }
            }
        }
        if (roomKey == ChatRoomType.AdminRoom.roomKey) {
            if (message is Message.Talk) {
                when {
                    message.text.startsWith(QuizKeyword.ADD_PREFIX) -> addQuiz(message)
                    message.text.startsWith(QuizKeyword.SHOW_PREFIX) -> showQuiz(message)
                    message.text.startsWith(QuizKeyword.DELETE_PREFIX) -> deleteQuiz(message)
                    message.text == QuizKeyword.STOP -> {
                        isActive = false
                        commandChannel.send(AdminRoomTextResponse(text = QuizMessages.STOPPED))
                    }
                    message.text == QuizKeyword.RESUME -> {
                        isActive = true
                        commandChannel.send(AdminRoomTextResponse(text = QuizMessages.RESUMED))
                    }
                }
            }
        }
    }

    private suspend fun addQuiz(message: Message.Talk) {
        val updateTime = System.currentTimeMillis()
        val cleaned = message.text.removePrefix(QuizKeyword.ADD_COMMAND).trim()

        val lastColonIndex = cleaned.lastIndexOf(':')
        val (quiz, answer) =
            if (lastColonIndex != -1) {
                cleaned.substring(0, lastColonIndex).trim() to
                    cleaned.substring(lastColonIndex + 1).trim()
            } else {
                cleaned to ""   // 콜론이 없는 경우
            }

        if (quiz.isEmpty() || answer.isEmpty()) {
            commandChannel.send(AdminRoomTextResponse(text = QuizMessages.ADD_FAILED))
        } else {
            val key = quizDatabaseDao.insertQuiz(
                QuizData(
                    updateTime = updateTime,
                    userKey = message.userId,
                    category = "일반",
                    difficulty = 1,
                    quiz = quiz,
                    answer = answer
                )
            )
            commandChannel.send(AdminRoomTextResponse(text = QuizMessages.added(key)))
        }
    }

    private suspend fun showQuiz(message: Message.Talk) {
        val number = message.text.substringAfter(" ", "").toIntOrNull()?.toLong()
        val quiz = number?.let { quizDatabaseDao.getSelectQuiz(it) }

        val quizResultText = quiz?.let {
            val latestName = memberDatabaseDao.getMember(it.userKey).getOrNull(0)?.latestName ?: "-"
            QuizMessages.detail(it.quiz, it.answer, it.updateTime.toTimeFormatDate(), latestName)
        } ?: QuizMessages.NOT_FOUND
        commandChannel.send(AdminRoomTextResponse(text = quizResultText))
    }

    private suspend fun deleteQuiz(message: Message.Talk) {
        val number = message.text.substringAfter(" ", "").toIntOrNull()?.toLong()
        val quiz = number?.let { quizDatabaseDao.getSelectQuiz(it) }
        val quizDeleteText = if (quiz != null) {
            quizDatabaseDao.deleteQuiz(number)
            QuizMessages.deleted(number)
        } else {
            QuizMessages.NOT_FOUND
        }
        commandChannel.send(AdminRoomTextResponse(text = quizDeleteText))
    }

    suspend fun sendQuizStart() {
        if (!isActive) return

        currentQuiz = quizDatabaseDao.getRandomQuiz()
        currentQuiz?.let { quiz ->
            isQuiz = true

            val circles = quiz.answer.map { ch ->
                if (ch == ' ') ' ' else '○'
            }.joinToString("")
            commandChannel.send(Group1RoomTextResponse(text = QuizMessages.started(quiz.quiz, circles)))
        }
    }

    suspend fun sendQuizEnd() {
        if (isQuiz && isActive) {
            currentQuiz?.let {
                commandChannel.send(Group1RoomTextResponse(text = QuizMessages.NO_ANSWER))
                resetQuiz()
            }
        }
    }

    private fun resetQuiz() {
        isQuiz = false
        currentQuiz = null
    }
}
