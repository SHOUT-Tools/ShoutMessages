package org.fossify.messages.models.shout

/**
 * AnnotatedShout
 *
 * This model safeguards types and enums so that we can reliably annotate outgoing Shout messages
 */

enum class PurposeEnum(char: Char) {
    CONTINUES('|'),
    TERMINATES(']'),
    RESENDING(char = '!')
}

data class AnnotatedOutgoingShout(
    val id: Long,
    val index: Int,
    val randomNonce: String,
    val purpose: PurposeEnum,
    val ciphertext: String,
    val newRatchetPublicKey: String,
    val authTag: String
) {

    fun toSMStext(): String {
        // TODO: Produce sendable Shout concatenating header, metadata, encrypted text, ratchet key
        return "TODO"
    }
}
