package org.gisa.shout.services.content.handlers

import android.content.Context

class MetadataMessagesUtils(context: Context): IShoutDecryptHandler {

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
