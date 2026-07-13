package tools.shout.mobile.models

sealed class ShoutMessageCompletionStatus {
    data object CompleteStatus : ShoutMessageCompletionStatus()
    data class IncompleteStillAwaitingFinishMarkerStatus(val numParts: Int, val lastPartReceived: Long) : ShoutMessageCompletionStatus()
    data class IncompleteFinishedWithMissingParts(val numParts: Int, val lastPartReceived: Long, val missingPartsIndices: List<Int>) : ShoutMessageCompletionStatus()
}
