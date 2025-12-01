package org.soralis.hce_fcf

import android.content.Context
import com.google.gson.Gson
import org.soralis.hce_fcf.model.CardDump
import java.io.File

data class ActiveCard(val idm: String, val systemCodes: List<String>)

object CardConfigStore {
    private const val PREF_NAME = "active_card"
    private const val KEY_IDM = "idm"
    private const val KEY_SYSTEM_CODES = "system_codes"
    private const val KEY_ACTIVE_DUMP_NAME = "active_dump_name"
    private const val DUMP_FILE = "card_dump.json"

    private val idmPattern = Regex("^[0-9A-F]{16}$")
    private val systemCodePattern = Regex("^[0-9A-F]{4}$")
    private val delimiterRegex = Regex("[,;\\s]+")

    fun normalizeIdm(input: String): String? {
        val normalized = input.trim().uppercase()
        return if (idmPattern.matches(normalized)) normalized else null
    }

    fun parseSystemCodes(raw: String): List<String> {
        val normalized = raw.trim().uppercase()
        if (normalized.isEmpty()) return emptyList()
        return normalized.split(delimiterRegex)
            .map { it.trim() }
            .filter { it.isNotEmpty() && systemCodePattern.matches(it) }
            .distinct()
    }

    fun systemCodeToBytes(systemCode: String): ByteArray? {
        val normalized = systemCode.trim().uppercase()
        if (!systemCodePattern.matches(normalized)) return null
        val high = normalized.substring(0, 2).toInt(16).toByte()
        val low = normalized.substring(2, 4).toInt(16).toByte()
        return byteArrayOf(high, low)
    }

    fun saveActiveCard(context: Context, card: ActiveCard) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_IDM, card.idm)
            .putString(KEY_SYSTEM_CODES, card.systemCodes.joinToString(","))
            .apply()
    }

    fun loadActiveCard(context: Context): ActiveCard? {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val idm = prefs.getString(KEY_IDM, null)?.trim()?.uppercase()
        val systemCodes = prefs.getString(KEY_SYSTEM_CODES, null)?.let { parseSystemCodes(it) }
            ?: emptyList()
        if (idm == null || !idmPattern.matches(idm) || systemCodes.isEmpty()) {
            return null
        }
        return ActiveCard(idm, systemCodes)
    }

    fun saveActiveDumpName(context: Context, name: String) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_ACTIVE_DUMP_NAME, name)
            .apply()
    }

    fun loadActiveDumpName(context: Context): String? {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ACTIVE_DUMP_NAME, null)
    }

    fun saveCardDump(context: Context, dump: CardDump) {
        val file = File(context.filesDir, DUMP_FILE)
        file.writeText(Gson().toJson(dump))
    }

    fun loadCardDump(context: Context): CardDump? {
        val file = File(context.filesDir, DUMP_FILE)
        if (!file.exists()) return null
        return runCatching {
            Gson().fromJson(file.readText(), CardDump::class.java)
        }.getOrNull()
    }
}
