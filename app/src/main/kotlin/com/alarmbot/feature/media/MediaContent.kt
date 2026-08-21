package com.alarmbot.feature.media

import android.content.Context
import android.media.AudioManager
import android.net.Uri
import com.alarmbot.engine.model.Command
import com.alarmbot.engine.model.Group1RoomTextResponse
import com.alarmbot.engine.model.Message
import com.alarmbot.engine.model.OpenExternalUrl
import com.alarmbot.feature.MessageHandler
import com.alarmbot.model.ChatRoomType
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
            MediaKeyword.STATUS_VOLUME -> respond(currentVolumeText())
            MediaKeyword.INCREASE_VOLUME, MediaKeyword.INCREASE_VOLUME_ALIAS -> changeVolume(message, +VOLUME_STEP_PERCENT)
            MediaKeyword.DECREASE_VOLUME, MediaKeyword.DECREASE_VOLUME_ALIAS -> changeVolume(message, -VOLUME_STEP_PERCENT)
            MediaKeyword.YOUTUBE_LIST -> listYoutube()
            else -> when {
                input.startsWith("${MediaKeyword.YOUTUBE_ADD} ") -> addYoutube(input.substringAfter(' ').trim(), message.userName)
                input.startsWith("${MediaKeyword.YOUTUBE_REMOVE} ") -> removeYoutube(input.substringAfter(' ').trim())
                input.startsWith("${MediaKeyword.YOUTUBE_PLAY} ") -> playYoutube(input.substringAfter(' ').trim())
            }
        }
    }

    private suspend fun addYoutube(rawUrl: String, userName: String) {
        val url = normalizeYoutubeUrl(rawUrl)
        if (url == null) {
            respond(MediaMessages.invalidYoutubeLink())
            return
        }
        val number = youtubePlaylist.add(url, userName)
        respond(MediaMessages.youtubeAdded(number, url))
        commandChannel.send(OpenExternalUrl(url))
    }

    private suspend fun listYoutube() {
        val items = youtubePlaylist.list()
        respond(if (items.isEmpty()) MediaMessages.NO_YOUTUBE_REGISTERED else MediaMessages.youtubeList(items))
    }

    private suspend fun removeYoutube(rawIndex: String) {
        val index = rawIndex.toIntOrNull()?.minus(1)
        val removed = index?.let(youtubePlaylist::remove)
        respond(removed?.let { MediaMessages.youtubeRemoved(index + 1) } ?: MediaMessages.noYoutubeToRemove())
    }

    private suspend fun playYoutube(rawIndex: String) {
        val index = rawIndex.toIntOrNull()?.minus(1)
        val item = index?.let(youtubePlaylist::get)
        if (item == null) {
            respond(MediaMessages.noYoutubeToPlay())
            return
        }
        respond(MediaMessages.youtubePlaying(index + 1, item.url))
        commandChannel.send(OpenExternalUrl(item.url))
    }

    private suspend fun changeVolume(message: Message.Talk, direction: Int) {
        val maximum = audioManager.getStreamMaxVolume(STREAM)
        val current = audioManager.getStreamVolume(STREAM)
        val step = max(1, (maximum * VOLUME_STEP_PERCENT / 100f).roundToInt())
        val target = (current + if (direction > 0) step else -step).coerceIn(0, maximum)
        audioManager.setStreamVolume(STREAM, target, 0)
        val sign = if (direction > 0) "+$VOLUME_STEP_PERCENT%" else "-$VOLUME_STEP_PERCENT%"
        respond(MediaMessages.volumeChanged(sign, volumePercent(target, maximum), message.userName))
    }

    private fun currentVolumeText(): String {
        val maximum = audioManager.getStreamMaxVolume(STREAM)
        return MediaMessages.currentVolume(volumePercent(audioManager.getStreamVolume(STREAM), maximum))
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
    }
}
