package org.soralis.hce_fcf.controller

import android.nfc.NfcAdapter
import android.nfc.Tag
import org.soralis.hce_fcf.data.FelicaReader
import org.soralis.hce_fcf.model.CardDump

class FelicaReaderManager(
    private val adapter: NfcAdapter?,
    private val onResult: (Result<CardDump>) -> Unit
) {
    private val flags = NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK

    fun enable(target: android.app.Activity) {
        adapter?.enableReaderMode(target, ::onTagDiscovered, flags, null)
    }

    fun disable(target: android.app.Activity) {
        adapter?.disableReaderMode(target)
    }

    private fun onTagDiscovered(tag: Tag?) {
        if (tag == null) return
        val result = runCatching {
            FelicaReader(tag).readCard()
        }
        onResult(result)
    }
}
