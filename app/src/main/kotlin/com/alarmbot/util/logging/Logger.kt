package com.alarmbot.util.logging

import android.util.Log
import kotlin.reflect.KProperty1

private const val MAX_DUMP_LENGTH = 300

object Logger {
    const val BASIC_TAG_NAME = "Careerbud"

    /**
     * 로그 호출 코드의 위치를 정확히하기 위해서 일부러 메소드를 중복하여 작성 (수정하지 말 것)
     */
    fun v(message: String) {
        Log.println(Log.VERBOSE, BASIC_TAG_NAME, changeMessage(message))
    }
    fun v(message: String, tag: String) {
        Log.println(Log.VERBOSE, tag, changeMessage(message))
    }
    fun d(message: String) {
        Log.println(Log.DEBUG, BASIC_TAG_NAME, changeMessage(message))
    }
    fun d(message: String, tag: String) {
        Log.println(Log.DEBUG, tag, changeMessage(message))
    }
    fun i(message: String) {
        Log.println(Log.INFO, BASIC_TAG_NAME, changeMessage(message))
    }
    fun i(message: String, tag: String) {
        Log.println(Log.INFO, tag, changeMessage(message))
    }
    fun w(message: String) {
        Log.println(Log.WARN, BASIC_TAG_NAME, changeMessage(message))
    }
    fun w(message: String, tag: String) {
        Log.println(Log.WARN, tag, changeMessage(message))
    }
    fun e(message: String) {
        Log.println(Log.ERROR, BASIC_TAG_NAME, changeMessage(message))
    }
    fun e(message: String, tag: String) {
        Log.println(Log.ERROR, tag, changeMessage(message))
    }

    fun print(message: String, tag: String, type: Int = Log.INFO) {
        Log.println(type, tag, message)
    }

    fun print(message: String, value: Any, tag: String, type: Int = Log.INFO) {
        val log: String = buildString {
            // 클래스 이름 추가
            append("$message ${value::class.simpleName} : ")

            // 속성 탐색
            value::class.members
                .filterIsInstance<KProperty1<Any, *>>()
                .forEach { property ->
                    // 속성 이름
                    append("${property.name}= ")

                    // 속성 값
                    val propertyValue = try {
                        property.get(value)
                    } catch (e: Exception) {
                        "Error"
                    }

                    when (propertyValue) {
                        // 기본 자료형은 값 출력
                        is Boolean, is String, is Int, is Long, is Double, is Float -> {
                            append(propertyValue)
                        }
                        // 나머지는 클래스 이름 출력
                        is Any -> {
                            append(propertyValue::class.simpleName)
                        }
                        else -> {
                            append("null")
                        }
                    }
                    append(", ")
                }
        }.removeSuffix(", ")

        val truncatedLog = if (log.length > MAX_DUMP_LENGTH) log.take(MAX_DUMP_LENGTH) + "..." else log
        Log.println(type, tag, truncatedLog)
    }

    private fun changeMessage(message: String): String {
        val msgBuilder = StringBuilder()
            .append(Thread.currentThread().stackTrace[4].methodName).append("()").append(" : ")
            .append('\t').append(message)
            .append(" (").append(Thread.currentThread().stackTrace[4].fileName).append(":")
            .append(Thread.currentThread().stackTrace[4].lineNumber).append(")")
        return msgBuilder.toString()
    }
}
