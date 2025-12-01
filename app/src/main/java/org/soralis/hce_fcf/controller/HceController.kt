package org.soralis.hce_fcf.controller

import android.app.Activity
import android.content.ComponentName
import android.nfc.NfcAdapter
import android.nfc.cardemulation.NfcFCardEmulation
import org.soralis.hce_fcf.ActiveCard

class HceController(
    private val activity: Activity,
    private val componentName: ComponentName,
    adapter: NfcAdapter?
) {
    private val nfcFCardEmulation: NfcFCardEmulation? = adapter?.let { NfcFCardEmulation.getInstance(it) }

    fun enable() {
        nfcFCardEmulation?.enableService(activity, componentName)
    }

    fun disable() {
        nfcFCardEmulation?.disableService(activity)
    }

    fun setIdm(idm: String): Boolean {
        nfcFCardEmulation?.disableService(activity)
        val result = nfcFCardEmulation?.setNfcid2ForService(componentName, idm)
        nfcFCardEmulation?.enableService(activity, componentName)
        return result == true
    }

    fun registerSystemCodes(systemCodes: List<String>): Boolean {
        if (systemCodes.isEmpty()) return false
        nfcFCardEmulation?.disableService(activity)
        val result =
            nfcFCardEmulation?.registerSystemCodeForService(componentName, systemCodes.first())
        nfcFCardEmulation?.enableService(activity, componentName)
        return result == true
    }

    fun applyActiveCard(activeCard: ActiveCard?) {
        activeCard ?: return
        setIdm(activeCard.idm)
        registerSystemCodes(activeCard.systemCodes)
    }

    fun currentSystemCode(): String? = nfcFCardEmulation?.getSystemCodeForService(componentName)
}
