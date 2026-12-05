package com.alarmbot.feature.bot

object AiBotConfig {
    const val MODEL_NAME = "gemini-3.6-flash"
    /** minimal ≈ 1.6s per answer; the model default thinks for ~6s. */
    const val THINKING_LEVEL = "minimal"
    const val BOT_START_PREFIX = "단감"
    const val BOT_SUMMARY_START_PREFIX = "단감 요약"
    const val BOT_ID = 421448547L
    const val CHAT_BOT_ID = 8201629100799150694L
    const val REQUEST_TEXT_LIMIT = 1000
    const val MESSAGE_TEXT_LIMIT = 300
    const val MAX_MESSAGE_SIZE = 20
    const val REQUEST_POINT = 2
    const val REQUEST_SUMMARY_POINT = 2

    const val ROLE_USER = "user"
    const val ROLE_MODEL = "model"
}
