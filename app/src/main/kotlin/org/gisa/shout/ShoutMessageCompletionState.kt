package org.gisa.shout.models

sealed class ShoutMessageCompletionState {
    data object COMPLETE : ShoutMessageCompletionState()
    data class INCOMPLETE_NO_TERMINAL_YET(val numParts: Int, val lastPartReceived: Long) : ShoutMessageCompletionState()
    data class INCOMPLETE_FINISHED_WITH_MISSING_PARTS(val numParts: Int, val lastPartReceived: Long, val missingPartsIndices: List<Int>) : ShoutMessageCompletionState()
    data object UNKNOWN
}
