package org.gisa.shout.services.session

import org.gisa.shout.models.ShoutSessionId
import java.security.PublicKey
import java.util.UUID

// Used for parsing incoming handshake events
sealed class ShoutHandshakeMessage {
    class InvitationToSession(val publicKeyHash: String): ShoutHandshakeMessage()
    class AcceptInvitationAndSharePublicKey(val publicKey: PublicKey, val sessionId: UUID): ShoutHandshakeMessage()
    class ReciprocatingWithOwnPublicKey(val publicKey: PublicKey): ShoutHandshakeMessage()
    class LocalUserVerifiedMatchingOOBCodes(): ShoutHandshakeMessage()
}

class ShoutVerificationEvent(val sessionId: ShoutSessionId, val phoneNumber: String)
