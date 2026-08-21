package com.alarmbot.feature.media

object MediaMessages {
    const val NO_YOUTUBE_REGISTERED = "등록된 유튜브가 없습니다."

    fun invalidYoutubeLink() = "유튜브 링크만 등록할 수 있습니다. 예: .${MediaKeyword.YOUTUBE_ADD} https://youtu.be/영상ID"

    fun youtubeAdded(number: Int, url: String) = "유튜브 ${number}번을 등록했습니다. 곧 재생합니다.\n$url"

    fun youtubeList(items: List<YoutubeItem>): String = buildString {
        appendLine("[유튜브 목록]")
        items.forEachIndexed { index, item ->
            appendLine("${index + 1}. ${item.url} (${item.addedBy})")
        }
    }.trimEnd()

    fun youtubeRemoved(number: Int) = "유튜브 ${number}번을 삭제했습니다."

    fun noYoutubeToRemove() = "삭제할 유튜브 번호가 없습니다. .${MediaKeyword.YOUTUBE_REMOVE} 번호"

    fun youtubePlaying(number: Int, url: String) = "유튜브 ${number}번을 재생합니다.\n$url"

    fun noYoutubeToPlay() = "재생할 유튜브 번호가 없습니다. .${MediaKeyword.YOUTUBE_PLAY} 번호"

    fun volumeChanged(sign: String, percent: Int, userName: String) = "미디어 볼륨 $sign: $percent% ($userName)"

    fun currentVolume(percent: Int) = "현재 미디어 볼륨: $percent%"
}
