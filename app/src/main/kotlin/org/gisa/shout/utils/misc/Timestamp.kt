package org.gisa.shout.utils.misc

object Timestamp {

    fun inSeconds(): Int {
        // Return: time in seconds
        return (System.currentTimeMillis() / 1000L).toInt()
    }

    fun inMs(): Long {
        return (System.currentTimeMillis() / 1000L)
    }

    fun timeElapsedSince(since: Long): Long {
        return inSeconds() - since
    }

    fun timeElapsedSince(since: Int): Long {
        return since.toLong() - since
    }

}
