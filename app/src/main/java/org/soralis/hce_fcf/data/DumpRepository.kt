package org.soralis.hce_fcf.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import org.soralis.hce_fcf.model.CardDump

data class StoredDump(val name: String, val dump: CardDump)

class DumpRepository(
    context: Context,
    private val gson: Gson = Gson()
) {
    private val file = File(context.filesDir, "dumps.json")

    fun load(): List<StoredDump> {
        if (!file.exists()) return emptyList()
        val type = object : TypeToken<List<StoredDump>>() {}.type
        return runCatching { gson.fromJson<List<StoredDump>>(file.readText(), type) }.getOrDefault(emptyList())
    }

    fun add(dump: CardDump, name: String): List<StoredDump> {
        val dumps = load().toMutableList()
        dumps.add(0, StoredDump(name.ifBlank { dump.idm }, dump))
        save(dumps)
        return dumps
    }

    private fun save(dumps: List<StoredDump>) {
        file.writeText(gson.toJson(dumps))
    }
}
