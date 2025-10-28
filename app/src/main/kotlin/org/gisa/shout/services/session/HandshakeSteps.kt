package org.gisa.shout.services.session

import java.security.PublicKey
import java.util.UUID

sealed class HandshakeMessage {
    class RequestSessionWithDigest(val publicKeyHash: String)
    class AgreeToSessionWithPublicKey(val publicKey: PublicKey, val sessionId: UUID)
    class ReciprocateWithPublicKey(val publicKey: PublicKey)
}
