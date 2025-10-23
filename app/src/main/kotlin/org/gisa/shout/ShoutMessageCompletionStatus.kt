package org.gisa.shout.models

sealed class ShoutMessageCompletionStatus {
    data object COMPLETE : ShoutMessageCompletionStatus()
    data class INCOMPLETE_NO_TERMINAL_YET(val numParts: Int, val lastPartReceived: Long) : ShoutMessageCompletionStatus()
    data class INCOMPLETE_FINISHED_WITH_MISSING_PARTS(val numParts: Int, val lastPartReceived: Long, val missingPartsIndices: List<Int>) : ShoutMessageCompletionStatus()
    data object UNKNOWN
}
