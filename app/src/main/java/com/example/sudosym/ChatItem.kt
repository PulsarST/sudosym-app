package com.example.sudosym

import android.content.Context
import android.text.format.DateFormat
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

sealed interface ChatItem {
    data class Message(val value: MessageDto, val time: String) : ChatItem
    data class DateHeader(val firstMessageId: String, val label: String) : ChatItem
}

internal fun chatItems(context: Context, messages: List<MessageDto>): List<ChatItem> {
    val locale = context.resources.configuration.locales[0]
    val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.ROOT).apply {
        isLenient = false
    }
    val clock = SimpleDateFormat("HH:mm", locale)
    val today = Calendar.getInstance()
    val yesterday = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    val messageDay = Calendar.getInstance()
    val date = SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "dMMMM"), locale)
    val dateWithYear = SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "ydMMMM"), locale)
    var previousDay: Pair<Int, Int>? = null

    return buildList {
        for (message in messages) {
            // The server can include microseconds; the UI only displays minutes.
            val timestamp = message.timeSended.replace(fractionalSeconds, "")
            val position = ParsePosition(0)
            val sentAt: Date? = parser.parse(timestamp, position)
                ?.takeIf { position.index == timestamp.length }
            if (sentAt != null) {
                messageDay.time = sentAt
                val day = messageDay.dayKey()
                if (day != previousDay) {
                    val label = when (day) {
                        today.dayKey() -> context.getString(R.string.today)
                        yesterday.dayKey() -> context.getString(R.string.yesterday)
                        else -> if (day.first == today.get(Calendar.YEAR)) {
                            date.format(sentAt)
                        } else {
                            dateWithYear.format(sentAt)
                        }
                    }
                    add(ChatItem.DateHeader(message.id, label))
                    previousDay = day
                }
            }
            add(ChatItem.Message(message, sentAt?.let(clock::format).orEmpty()))
        }
    }
}

private val fractionalSeconds = Regex("\\.\\d+(?=Z|[+-])")
private fun Calendar.dayKey() = get(Calendar.YEAR) to get(Calendar.DAY_OF_YEAR)
