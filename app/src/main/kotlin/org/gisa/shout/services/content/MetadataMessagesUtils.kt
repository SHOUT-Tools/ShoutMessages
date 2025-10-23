package org.gisa.shout.services.content

import android.content.Context

// Handshake, ratchet, error

class MetadataMessagesUtils(context: Context) {

    fun handleDecryptedMetadataMessage() {

    }

    private fun handleHandshakeMessage() {
        // TODO: Figure out handshake states and which handshake kinds we need
    }

    private fun handleRatchetMessage() {

    }

    private fun handleErrorMessage() {

    }


    /**
     * Utilities for handling metadata that is present in the decrypted plaintext (as opposed to
     * the metadata in the Shout transport layer)
     *
     * @property context Application context
     */

    class ContentMetadataUtils(context: Context) {

    }
}
