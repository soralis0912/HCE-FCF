package org.soralis.hce_fcf.data

import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonSyntaxException
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.IOException
import org.soralis.hce_fcf.model.Card

class CardsRepository(private val file: File, private val gson: Gson = Gson()) {
    private var cards: MutableList<Card> = mutableListOf()

    fun load(): MutableList<Card> {
        val type = object : TypeToken<MutableList<Card>>() {}.type
        cards = try {
            gson.fromJson(file.readText(), type) ?: mutableListOf()
        } catch (e: IOException) {
            Log.e("CardsRepository", "Save File Read Error", e)
            mutableListOf()
        } catch (e: JsonSyntaxException) {
            Log.e("CardsRepository", "Save File Syntax Error", e)
            mutableListOf()
        }
        return cards
    }

    fun add(card: Card) {
        cards.add(card)
        save()
    }

    fun delete(card: Card) {
        cards.remove(card)
        save()
    }

    fun all(): List<Card> = cards

    private fun save() {
        try {
            file.writeText(gson.toJson(cards).toString())
        } catch (e: IOException) {
            Log.e("CardsRepository", "Save File Write Error", e)
        }
    }
}
