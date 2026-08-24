package com.alarmbot.feature.topic

import com.alarmbot.model.FOLDING_TEXT
import com.alarmbot.model.Rank
import com.alarmbot.storage.database.topic.model.TopicData
import com.alarmbot.storage.database.topic.model.TopicReplyData
import com.alarmbot.util.timing.toTimeFormatDate

object TopicMessages {
    const val NO_TOPICS = "등록된 주제가 없습니다."
    const val DELETE_NUMBER_REQUIRED = "삭제할 주제 넘버를 지정해주세요."
    const val NO_TOPIC_TO_DELETE = "삭제할 주제가 없어요."
    const val NO_REPLY_TO_DELETE = "삭제할 답글이 없어요."
    const val REPLY_ADDED = "답글이 추가되었습니다."

    fun insufficientTier(rank: Rank) = "티어가 부족합니다. (현재 ${rank.tier} 티어 : ${rank.korName})"

    fun topicAdded(key: Long) = "주제가 추가되었습니다. (key = $key)"

    fun recommendation(topic: TopicData, authorName: String, repliesText: String): String =
        "${TopicKeyword.REPLY_PREFIX}${topic.idx}. ${topic.topic} \n- ${topic.updateTime.toTimeFormatDate()} $authorName" + repliesText

    fun replies(entries: List<Pair<TopicReplyData, String>>): String {
        if (entries.isEmpty()) return ""
        return FOLDING_TEXT + entries.joinToString("") { (reply, name) -> "\nㄴ ${reply.reply} - $name" }
    }

    fun topicListHeader(start: Int, end: Int) = "* 주제 목록입니다. ($start - $end)$FOLDING_TEXT\n\n"

    fun topicListEntry(idx: Long, briefText: String) = "($idx) $briefText"

    fun topicDeleted(number: Int) = "$number 번 주제가 삭제되었습니다."

    fun replyDeleted(topicNumber: Int, replyNumber: Int) = "$topicNumber 주제의 $replyNumber 번 답글이 삭제되었습니다."
}
