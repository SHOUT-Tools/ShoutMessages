package tools.shout.mobile.utils.misc

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object Timestamp {

    fun getHumanReadable(ms: Long): String {
        val formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
        val instant = Instant.ofEpochMilli(1575959745000L)
        val date = LocalDateTime.ofInstant(instant, ZoneId.systemDefault())
        return formatter.format(date)
    }

    fun inSeconds(): Int {
        // Return: time in seconds
        return (System.currentTimeMillis() / 1000L).toInt()
    }

    fun inMs(): Long {
        return (System.currentTimeMillis())
    }

    fun timeElapsedSince(since: Long): Long {
        return inSeconds() - since
    }

    fun timeElapsedSince(since: Int): Long {
        return since.toLong() - since
    }

}
