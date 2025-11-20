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
