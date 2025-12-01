package org.soralis.hce_fcf

import android.Manifest
import android.app.AlertDialog
import android.content.ComponentName
import android.content.DialogInterface
import android.content.pm.PackageManager
import android.nfc.NfcAdapter
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import java.io.File
import org.soralis.hce_fcf.controller.FelicaReaderManager
import org.soralis.hce_fcf.controller.HceController
import org.soralis.hce_fcf.data.CardsRepository
import org.soralis.hce_fcf.data.DumpRepository
import org.soralis.hce_fcf.model.Card
import org.soralis.hce_fcf.model.CardDump
import org.soralis.hce_fcf.ui.CardTableRenderer

class MainActivity : AppCompatActivity() {
    private var nfcAdapter: NfcAdapter? = null
    private lateinit var hceController: HceController
    private lateinit var readerManager: FelicaReaderManager
    private lateinit var myComponentName: ComponentName

    private lateinit var editTextIDm: EditText
    private lateinit var editTextSys: EditText

    private lateinit var tableLayoutCard: TableLayout

    private lateinit var cardsRepo: CardsRepository
    private lateinit var dumpRepo: DumpRepository
    private lateinit var cardRenderer: CardTableRenderer

    private val jsonPath = "cards.json"
    private lateinit var jsonFile: File
    private var requestingLocationUpdates = false

    private val requestPermissionLauncher = registerForActivityResult<String, Boolean>(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        //⑦ ユーザーが権限を許可したか
        if (isGranted) {
            //⑧a 制限された機能にアクセスする
            requestingLocationUpdates = true
        } else {
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        editTextIDm = findViewById(R.id.editTextIDm)
        editTextSys = findViewById(R.id.editTextSys)

        tableLayoutCard = findViewById(R.id.tableLayoutCard)

        val btnUpdate = findViewById<Button>(R.id.button_update)
        btnUpdate.setOnClickListener {
            val idmInput = editTextIDm.text.toString()
            val sysInput = editTextSys.text.toString()

            val normalizedIdm = CardConfigStore.normalizeIdm(idmInput)
            val systemCodes = CardConfigStore.parseSystemCodes(sysInput)

            val resultIdm = normalizedIdm?.let { hceController.setIdm(it) } ?: false
            val resultSys = hceController.registerSystemCodes(systemCodes)

            if (resultIdm && resultSys) {
                CardConfigStore.saveActiveCard(
                    this,
                    ActiveCard(normalizedIdm!!, systemCodes)
                )
                val sysText = systemCodes.joinToString(",")
                editTextIDm.setText(normalizedIdm)
                editTextSys.setText(sysText)
                Toast.makeText(
                    applicationContext,
                    "Updated: $normalizedIdm $sysText",
                    Toast.LENGTH_LONG
                ).show()
            }
            if (!resultIdm) {
                Toast.makeText(
                    applicationContext,
                    "${getString(R.string.error_invalid)} ${getString(R.string.idm)}",
                    Toast.LENGTH_LONG
                )
                    .show()
            }
            if (!resultSys) {
                Toast.makeText(
                    applicationContext,
                    "${getString(R.string.error_invalid)} ${getString(R.string.system_code)}",
                    Toast.LENGTH_LONG
                )
                    .show()
            }
        }

        val btnSave = findViewById<Button>(R.id.button_save)
        btnSave.setOnClickListener {
            val idm = editTextIDm.text.toString()
            val sys = editTextSys.text.toString()

            val editTextName = EditText(this)
            editTextName.hint = "name"

            AlertDialog.Builder(this)
                .setTitle("Save")
                .setMessage("input card name")
                .setView(editTextName)
                .setPositiveButton("OK") { _, _ ->
                    val normalizedIdm = CardConfigStore.normalizeIdm(idm)
                    val systemCodes = CardConfigStore.parseSystemCodes(sys)
                    if (normalizedIdm == null || systemCodes.isEmpty()) {
                        Toast.makeText(
                            applicationContext,
                            getString(R.string.error_invalid),
                            Toast.LENGTH_LONG
                        ).show()
                        return@setPositiveButton
                    }
                    val sysText = systemCodes.joinToString(",")
                    addCard(Card(editTextName.text.toString(), normalizedIdm, sysText))
                }
                .setNegativeButton("cancel") { _, _ -> }
                .setCancelable(false)
                .show()
        }

        val btnRead = findViewById<Button>(R.id.button_read)
        btnRead.setOnClickListener {
            readerManager.enable(this)
            Toast.makeText(this, getString(R.string.reading_card), Toast.LENGTH_SHORT).show()
        }

        val btnShowBlocks = findViewById<Button>(R.id.button_show_blocks)
        btnShowBlocks.setOnClickListener {
            showLastDumpBlocks()
        }
        val btnSelectDump = findViewById<Button>(R.id.button_select_dump)
        btnSelectDump.setOnClickListener { showDumpPicker() }

        jsonFile = File(filesDir, jsonPath)
        cardsRepo = CardsRepository(jsonFile)
        dumpRepo = DumpRepository(this)
        cardRenderer = CardTableRenderer(
            context = this,
            tableLayout = tableLayoutCard,
            inflater = layoutInflater,
            onSelect = { card ->
                editTextIDm.setText(card.idm)
                editTextSys.setText(card.sys)
            },
            onDelete = { card ->
                cardsRepo.delete(card)
                renderCards()
            },
            untitledLabel = { index ->
                if (index > 1) "${getString(R.string.untitled)} $index" else getString(R.string.untitled)
            }
        )
        cardsRepo.load()
        renderCards()

        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION_NFCF)) {
            Log.e("FCFEmulator", "HCE-F is not supported")
            AlertDialog.Builder(this)
                .setTitle("Error").setMessage("HCE-F is not supported").setCancelable(false).show()
            btnUpdate.isEnabled = false
            return
        }

        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.NFC
            ) == PackageManager.PERMISSION_GRANTED
        ) {

            //⑧a 制限された機能にアクセスする
            requestingLocationUpdates = true
        } else if (ActivityCompat.shouldShowRequestPermissionRationale(
                this,
                Manifest.permission.NFC
            )
        ) {
            val builder = AlertDialog.Builder(this)

            fun toastMake(str: String) {
                val toast = Toast.makeText(this, str, Toast.LENGTH_SHORT)
                toast.show()
            }

            //⑤b 権限が必要な理由・メリットを説明
            builder.setMessage("hoge")
                .setPositiveButton("OK",
                    DialogInterface.OnClickListener { dialog: DialogInterface?, id: Int ->
                        requestPermissionLauncher.launch(
                            Manifest.permission.ACCESS_FINE_LOCATION
                        )
                    })
                .setNegativeButton("no_thanks") { dialog, id -> toastMake("fuga") }
            builder.create()
            builder.show()
        } else {
            //⑥ システム権限を要求する
            requestPermissionLauncher.launch(
                Manifest.permission.NFC
            )
        }

        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        if (nfcAdapter?.isEnabled != true) {
            Log.e("FCFEmulator", "NFC is off")
            AlertDialog.Builder(this)
                .setTitle("Error").setMessage("NFC is off").setCancelable(false).show()
            return
        }
        myComponentName = ComponentName(
            "org.soralis.hce_fcf",
            "org.soralis.hce_fcf.HCEFService"
        )
        hceController = HceController(this, myComponentName, nfcAdapter)
        readerManager = FelicaReaderManager(nfcAdapter) { result ->
            runCatching { result.getOrThrow() }
                .onSuccess { handleCardDump(it) }
                .onFailure { handleReadError(it) }
            runOnUiThread { readerManager.disable(this) }
        }
    }

    private fun handleCardDump(dump: org.soralis.hce_fcf.model.CardDump) {
        dumpRepo.add(dump, getString(R.string.card_from_read))
        CardConfigStore.saveCardDump(this, dump)
        val systemCodes = dump.systems.map { it.systemCode }
        val normalizedIdm = CardConfigStore.normalizeIdm(dump.idm) ?: dump.idm
        CardConfigStore.saveActiveCard(this, ActiveCard(normalizedIdm, systemCodes))
        runOnUiThread {
            editTextIDm.setText(normalizedIdm)
            editTextSys.setText(systemCodes.joinToString(","))
            hceController.setIdm(normalizedIdm)
            hceController.registerSystemCodes(systemCodes)
            addCard(
                Card(
                    getString(R.string.card_from_read),
                    normalizedIdm,
                    systemCodes.joinToString(",")
                )
            )
            Toast.makeText(
                this,
                getString(R.string.read_success, normalizedIdm, systemCodes.joinToString(",")),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun handleReadError(e: Throwable) {
        Log.e("FCFEmulator", "Failed to read card", e)
        runOnUiThread {
            Toast.makeText(
                this,
                getString(R.string.read_failed),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun addCard(card: Card) {
        cardsRepo.add(card)
        renderCards()
    }

    private fun renderCards() {
        cardRenderer.render(cardsRepo.all())
    }

    override fun onResume() {
        super.onResume()

        val activeCard = CardConfigStore.loadActiveCard(this)
        activeCard?.let {
            editTextIDm.setText(it.idm)
            editTextSys.setText(it.systemCodes.joinToString(","))
            hceController.setIdm(it.idm)
        }

        val orgSys = hceController.currentSystemCode()

        if (hceController.registerSystemCodes(listOf("1234"))) {
            findViewById<TextView>(R.id.textViewNoticeUnUnlocked).visibility = View.INVISIBLE
        }

        when {
            !orgSys.isNullOrEmpty() -> hceController.registerSystemCodes(listOf(orgSys))
            activeCard != null -> hceController.registerSystemCodes(activeCard.systemCodes)
        }

        hceController.enable()
    }

    override fun onPause() {
        super.onPause()
        hceController.disable()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)

        val idm = editTextIDm.text.toString()
        val sys = editTextSys.text.toString()

        outState.putString("IDm", idm)
        outState.putString("Sys", sys)
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)

        val idm = savedInstanceState.getString("IDm")
        val sys = savedInstanceState.getString("Sys")

        editTextIDm.setText(idm)
        editTextSys.setText(sys)
    }

    private fun showLastDumpBlocks() {
        val dump = CardConfigStore.loadCardDump(this)
        if (dump == null) {
            Toast.makeText(this, getString(R.string.no_dump), Toast.LENGTH_SHORT).show()
            return
        }
        val builder = StringBuilder()
        dump.systems.forEach { system ->
            builder.append("[SYS ").append(system.systemCode).append("]").append("\n")
            system.services.forEach { service ->
                builder.append("  SVC ").append(service.serviceCode).append("\n")
                service.blocks.forEach { block ->
                    builder.append("    B").append(block.blockNumber).append(": ")
                        .append(block.dataHex).append("\n")
                }
            }
        }
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.blocks_dialog_title))
            .setMessage(builder.toString())
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun showDumpPicker() {
        val dumps = dumpRepo.load()
        if (dumps.isEmpty()) {
            Toast.makeText(this, getString(R.string.no_dump), Toast.LENGTH_SHORT).show()
            return
        }
        val names = dumps.map { it.name }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.select_dump_title))
            .setItems(names) { _, which ->
                val selected = dumps[which]
                applyDump(selected.dump)
                CardConfigStore.saveActiveDumpName(this, selected.name)
                Toast.makeText(this, getString(R.string.selected_dump_applied), Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun applyDump(dump: CardDump) {
        CardConfigStore.saveCardDump(this, dump)
        val systemCodes = dump.systems.map { it.systemCode }
        val normalizedIdm = CardConfigStore.normalizeIdm(dump.idm) ?: dump.idm
        CardConfigStore.saveActiveCard(this, ActiveCard(normalizedIdm, systemCodes))
        editTextIDm.setText(normalizedIdm)
        editTextSys.setText(systemCodes.joinToString(","))
        hceController.setIdm(normalizedIdm)
        hceController.registerSystemCodes(systemCodes)
    }
}
