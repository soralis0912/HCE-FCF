package org.soralis.hce_fcf.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TableLayout
import android.widget.TextView
import android.widget.Toast
import org.soralis.hce_fcf.R
import org.soralis.hce_fcf.model.Card

class CardTableRenderer(
    private val context: Context,
    private val tableLayout: TableLayout,
    private val inflater: LayoutInflater,
    private val onSelect: (Card) -> Unit,
    private val onDelete: (Card) -> Unit,
    private val untitledLabel: (Int) -> String
) {

    fun render(cards: List<Card>) {
        tableLayout.removeAllViews()
        var untitledCount = 1
        cards.forEach { card ->
            val row = inflater.inflate(R.layout.table_row_card, null)
            var name = card.name
            if (name.isEmpty()) {
                name = untitledLabel(untitledCount)
                untitledCount++
            }
            row.findViewById<TextView>(R.id.card_name).text = name
            row.findViewById<TextView>(R.id.card_idm).text = card.idm
            row.findViewById<TextView>(R.id.card_sys).text = card.sys
            row.findViewById<ImageButton>(R.id.card_delete).setOnClickListener {
                onDelete(card)
                Toast.makeText(context, R.string.card_deleted, Toast.LENGTH_SHORT).show()
            }
            row.setOnClickListener { onSelect(card) }
            tableLayout.addView(
                row,
                TableLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
    }
}
