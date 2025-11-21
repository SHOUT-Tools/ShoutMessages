package org.gisa.shout.services.session

import java.security.PublicKey
import java.util.UUID

sealed class ShoutHandshakeMessage {
    class InvitationToSession(val publicKeyHash: String)
    class BeginningPublicKeyExchange(val publicKey: PublicKey, val sessionId: UUID)
    class ReciprocatingWithOwnPublicKey(val publicKey: PublicKey)
}
