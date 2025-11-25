package org.gisa.shout.services.session

import java.security.PublicKey
import java.util.UUID

sealed class ShoutHandshakeMessage {
    class InvitationToSession(val publicKeyHash: String): ShoutHandshakeMessage()
    class AcceptInvitationAndSharePublicKey(val publicKey: PublicKey, val sessionId: UUID): ShoutHandshakeMessage()
    class ReciprocatingWithOwnPublicKey(val publicKey: PublicKey): ShoutHandshakeMessage()

    class DemoMockProgress(val text: String): ShoutHandshakeMessage()

    class DemoMockResolution(): ShoutHandshakeMessage()

}
