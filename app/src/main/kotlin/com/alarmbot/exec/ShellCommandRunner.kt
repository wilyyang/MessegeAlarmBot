package com.alarmbot.exec

import com.alarmbot.diagnostics.logging.Logger

/** 실제 su/shell 프로세스를 실행하는 코드는 이 파일에만 있다. (단순 텍스트 응답과 구분) */
object ShellCommandRunner {
    private const val NEWS_MACRO_PATH = "/storage/emulated/0/Documents/ChatBot/news_macro.sh"

    fun runNewsMacroScript() {
        try {
            val exitCode = Runtime.getRuntime()
                .exec(arrayOf("su", "-c", "sh \"$NEWS_MACRO_PATH\""))
                .waitFor()
            Logger.d("[macro] 스크립트 종료 코드: $exitCode")
        } catch (error: Exception) {
            Logger.e("[macro] 스크립트 실행 실패 ${error.message}")
        }
    }

    fun checkRootAccess() {
        val cmd = arrayOf("su", "-c", "ls")
        try {
            val process = Runtime.getRuntime().exec(cmd)
            val resultCode = process.waitFor()
            Logger.d("[super] 권한 얻기 성공 : $resultCode")
        } catch (e: Exception) {
            Logger.e("[super] 권한 얻기 실패 ${e.message}")
        }
    }
}
