package com.message.alarmbot.service.handler.media

import android.content.Context
import android.media.AudioManager
import android.net.Uri
import com.message.alarmbot.model.ChatRoomType
import com.message.alarmbot.service.engine.model.Command
import com.message.alarmbot.service.engine.model.Group1RoomTextResponse
import com.message.alarmbot.service.engine.model.Message
import com.message.alarmbot.service.engine.model.OpenExternalUrl
import com.message.alarmbot.service.handler.MessageHandler
import com.message.alarmbot.service.handler.youtube.YoutubePlaylistStore
import kotlinx.coroutines.channels.Channel
import kotlin.math.max
import kotlin.math.roundToInt

/** Owns user-facing media controls: YouTube playlist and STREAM_MUSIC volume. */
class MediaContent(
    override val commandChannel: Channel<Command>,
    context: Context
) : MessageHandler {
    override val contentsName = "미디어"
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val youtubePlaylist = YoutubePlaylistStore(context)

    override suspend fun request(message: Message) {
        if (message !is Message.Talk || message.type != ChatRoomType.GroupRoom1) return
        when (val input = message.text.trim()) {
            STATUS_VOLUME -> respond(currentVolumeText())
            INCREASE_VOLUME, INCREASE_VOLUME_ALIAS -> changeVolume(message, +VOLUME_STEP_PERCENT)
            DECREASE_VOLUME, DECREASE_VOLUME_ALIAS -> changeVolume(message, -VOLUME_STEP_PERCENT)
            YOUTUBE_LIST -> listYoutube()
            else -> when {
                input.startsWith("$YOUTUBE_ADD ") -> addYoutube(input.substringAfter(' ').trim(), message.userName)
                input.startsWith("$YOUTUBE_REMOVE ") -> removeYoutube(input.substringAfter(' ').trim())
                input.startsWith("$YOUTUBE_PLAY ") -> playYoutube(input.substringAfter(' ').trim())
            }
        }
    }

    private suspend fun addYoutube(rawUrl: String, userName: String) {
        val url = normalizeYoutubeUrl(rawUrl)
        if (url == null) {
            respond("유튜브 링크만 등록할 수 있습니다. 예: .$YOUTUBE_ADD https://youtu.be/영상ID")
            return
        }
        val number = youtubePlaylist.add(url, userName)
        respond("유튜브 ${number}번을 등록했습니다. 곧 재생합니다.\n$url")
        commandChannel.send(OpenExternalUrl(url))
    }

    private suspend fun listYoutube() {
        val items = youtubePlaylist.list()
        respond(if (items.isEmpty()) "등록된 유튜브가 없습니다." else buildString {
            appendLine("[유튜브 목록]")
            items.forEachIndexed { index, item ->
                appendLine("${index + 1}. ${item.url} (${item.addedBy})")
            }
        }.trimEnd())
    }

    private suspend fun removeYoutube(rawIndex: String) {
        val index = rawIndex.toIntOrNull()?.minus(1)
        val removed = index?.let(youtubePlaylist::remove)
        respond(removed?.let { "유튜브 ${index + 1}번을 삭제했습니다." }
            ?: "삭제할 유튜브 번호가 없습니다. .$YOUTUBE_REMOVE 번호")
    }

    private suspend fun playYoutube(rawIndex: String) {
        val index = rawIndex.toIntOrNull()?.minus(1)
        val item = index?.let(youtubePlaylist::get)
        if (item == null) {
            respond("재생할 유튜브 번호가 없습니다. .$YOUTUBE_PLAY 번호")
            return
        }
        respond("유튜브 ${index + 1}번을 재생합니다.\n${item.url}")
        commandChannel.send(OpenExternalUrl(item.url))
    }

    private suspend fun changeVolume(message: Message.Talk, direction: Int) {
        val maximum = audioManager.getStreamMaxVolume(STREAM)
        val current = audioManager.getStreamVolume(STREAM)
        val step = max(1, (maximum * VOLUME_STEP_PERCENT / 100f).roundToInt())
        val target = (current + if (direction > 0) step else -step).coerceIn(0, maximum)
        audioManager.setStreamVolume(STREAM, target, 0)
        val sign = if (direction > 0) "+$VOLUME_STEP_PERCENT%" else "-$VOLUME_STEP_PERCENT%"
        respond("미디어 볼륨 $sign: ${volumePercent(target, maximum)}% (${message.userName})")
    }

    private fun currentVolumeText(): String {
        val maximum = audioManager.getStreamMaxVolume(STREAM)
        return "현재 미디어 볼륨: ${volumePercent(audioManager.getStreamVolume(STREAM), maximum)}%"
    }

    private fun volumePercent(current: Int, maximum: Int) =
        if (maximum == 0) 0 else (current * 100f / maximum).roundToInt()

    private fun normalizeYoutubeUrl(raw: String): String? = runCatching {
        val uri = Uri.parse(raw)
        val host = uri.host?.lowercase() ?: return null
        if (uri.scheme !in setOf("http", "https")) return null
        if (host !in setOf("youtube.com", "www.youtube.com", "m.youtube.com", "youtu.be")) return null
        raw
    }.getOrNull()

    private suspend fun respond(text: String) = commandChannel.send(Group1RoomTextResponse(text))

    private companion object {
        const val STREAM = AudioManager.STREAM_MUSIC
        const val VOLUME_STEP_PERCENT = 5
        const val STATUS_VOLUME = ".볼륨"
        const val INCREASE_VOLUME = ".볼륨증가"
        const val DECREASE_VOLUME = ".볼륨감소"
        const val INCREASE_VOLUME_ALIAS = ".볼륨+"
        const val DECREASE_VOLUME_ALIAS = ".볼륨-"
        const val YOUTUBE_ADD = ".유튜브"
        const val YOUTUBE_LIST = ".유튜브목록"
        const val YOUTUBE_REMOVE = ".유튜브삭제"
        const val YOUTUBE_PLAY = ".유튜브재생"
    }
}
