package org.gisa.shout.handshake

import android.content.Context
import org.gisa.shout.extensions.bytesToDecimal
import org.gisa.shout.extensions.hash256
import org.gisa.shout.extensions.secureCopy
import org.gisa.shout.models.ShoutSessionId
import org.operatorfoundation.madh.Curve25519PublicKey

object OOBImpl {


    fun getOobCalculation(
        context: Context,
        aliceSessionId: ByteArray = "00000000000000000000000000000000".toByteArray(),
        bobSessionId: ByteArray,
        longTermIdentificationPublicKey: Curve25519PublicKey,
        incomingLongTermIdentificationPublicKey: Curve25519PublicKey
    ) : String {
        val hashIda = context.hash256(aliceSessionId)
        val hashIdb = context.hash256(bobSessionId)
        val hashLongTIPK = context.hash256(longTermIdentificationPublicKey.bytes)
        val hashIncomingLongTIPK = context.hash256(incomingLongTermIdentificationPublicKey.bytes)
        val inputHash = context.hash256(
            hashIda +
                hashIdb +
                hashLongTIPK +
                hashIncomingLongTIPK
        )
        val oob = context.secureCopy(inputHash, 24 / 8) // 24 bits = 3 bytes
        return context.bytesToDecimal(oob)
    }
}
