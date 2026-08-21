package com.alarmbot.feature.quiz

object QuizMessages {
    const val ADD_FAILED = "퀴즈 추가에 실패했습니다."
    const val NOT_FOUND = "등록된 퀴즈가 없습니다."
    const val STOPPED = "퀴즈가 중지됩니다."
    const val RESUMED = "퀴즈가 재개됩니다."
    const val NO_ANSWER = "퀴즈를 맞춘 사람이 없습니다."

    fun correctAnswer(quizText: String, userName: String) = "$quizText\n\n${userName}님 정답입니다. (포인트 추가 + 1)"

    fun added(key: Long) = "퀴즈가 추가되었습니다. (key = $key)"

    fun detail(quiz: String, answer: String, updatedAt: String, authorName: String) =
        "$quiz\n- 정답 : $answer\n\n⏱ $updatedAt - $authorName"

    fun deleted(key: Long) = "퀴즈가 삭제되었습니다. (key = $key)"

    fun started(quizText: String, hintCircles: String) = "[퀴즈]\n$quizText\n\n힌트 : $hintCircles"
}
