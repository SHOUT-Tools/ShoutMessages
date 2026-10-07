package tools.shout.mobile.utils.misc

import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

object Timestamp {

    fun getHumanReadable(ms: Long): String {
        val formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
        val instant = Instant.ofEpochMilli(ms)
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

    fun asFilename(): String {
        val sdf = SimpleDateFormat("MM-dd_HH-mm", Locale.getDefault())
        val date = Date(this.inMs())
        return "shout_log_${sdf.format(date)}.txt"
    }

}
