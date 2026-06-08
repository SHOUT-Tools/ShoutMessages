package org.gisa.shout.utils.misc

object TimeUtils {

    fun getTimestampSeconds(): Int {
        // Return: time in seconds
        return (System.currentTimeMillis() / 1000L).toInt()
    }

    fun getNowTimestampMs(): Long {
        return (System.currentTimeMillis() / 1000L)
    }

    fun timeElapsedSince(since: Long): Long {
        return getTimestampSeconds() - since
    }

    fun timeElapsedSince(since: Int): Long {
        return since.toLong() - since
    }

}
