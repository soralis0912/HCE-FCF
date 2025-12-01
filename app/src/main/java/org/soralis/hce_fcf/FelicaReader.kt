package org.soralis.hce_fcf

import android.nfc.Tag
import android.nfc.tech.NfcF
import android.util.Log
import java.io.IOException
import kotlin.math.min

data class BlockDump(val blockNumber: Int, val dataHex: String)
data class ServiceDump(val serviceCode: String, val blocks: List<BlockDump>)
data class SystemDump(val systemCode: String, val services: List<ServiceDump>)
data class CardDump(val idm: String, val pmm: String, val systems: List<SystemDump>)

class FelicaReader(private val tag: Tag) {
    private val nfcF: NfcF = NfcF.get(tag) ?: throw IllegalStateException("NFC-F is not supported on this tag")

    private val logTag = "FelicaReader"
    private val readMaxBlocks = 4
    private val maxServiceScan = 16

    fun readCard(): CardDump {
        return withConnection {
            val poll = pollSystem(0xFFFF)
                ?: throw IOException("Failed to poll card")
            val (idm, pmm) = poll
            val systemCodes = requestSystemCodes(idm).ifEmpty { listOf(0xFFFF) }

            val systems = systemCodes.take(4).map { systemCode ->
                val (scopedIdm, scopedPmm) = pollSystem(systemCode) ?: poll
                val services = discoverServices(scopedIdm).mapNotNull { service ->
                    val blocks = readAvailableBlocks(scopedIdm, service)
                    if (blocks.isEmpty()) return@mapNotNull null
                    ServiceDump(
                        serviceCode = String.format("%04X", service),
                        blocks = blocks.map { BlockDump(it.first, it.second.toHexString()) }
                    )
                }
                SystemDump(
                    systemCode = String.format("%04X", systemCode),
                    services = services
                )
            }

            CardDump(
                idm = idm.toHexString(),
                pmm = pmm.toHexString(),
                systems = systems
            )
        }
    }

    private fun readAvailableBlocks(idm: ByteArray, serviceCode: Int): List<Pair<Int, ByteArray>> {
        val blocks = mutableListOf<Pair<Int, ByteArray>>()
        for (blockNumber in 0 until readMaxBlocks) {
            val data = readWithoutEncryption(idm, serviceCode, listOf(blockNumber))
            if (data.isEmpty()) break
            blocks += blockNumber to data.first()
        }
        return blocks
    }

    private fun readWithoutEncryption(
        idm: ByteArray,
        serviceCode: Int,
        blockNumbers: List<Int>
    ): List<ByteArray> {
        if (blockNumbers.isEmpty()) return emptyList()
        val frame = buildReadCommand(idm, serviceCode, blockNumbers)
        val response = transceive(frame)
        if (response.size < 12 || response[1].toInt() != 0x07) {
            return emptyList()
        }
        val sf1 = response[10].toInt() and 0xFF
        val sf2 = response[11].toInt() and 0xFF
        if (sf1 != 0 || sf2 != 0) {
            return emptyList()
        }
        val blocks = mutableListOf<ByteArray>()
        var offset = 13
        repeat(blockNumbers.size) {
            if (offset + 16 > response.size) return@repeat
            blocks += response.copyOfRange(offset, offset + 16)
            offset += 16
        }
        return blocks
    }

    private fun discoverServices(idm: ByteArray): List<Int> {
        val services = mutableListOf<Int>()
        var index = 0
        while (index < maxServiceScan) {
            val code = searchServiceCode(idm, index) ?: break
            if (code and 0x1 == 0x1) {
                services += code
            }
            index++
        }
        return services
    }

    private fun pollSystem(systemCode: Int): Pair<ByteArray, ByteArray>? {
        val body = ByteArray(1 + 2 + 1 + 1)
        body[0] = 0x00
        body[1] = ((systemCode shr 8) and 0xFF).toByte()
        body[2] = (systemCode and 0xFF).toByte()
        body[3] = 0x00
        body[4] = 0x00
        val frame = addLength(body)
        val response = transceive(frame)
        if (response.size < 18 || response[1].toInt() != 0x01) {
            return null
        }
        val idm = response.copyOfRange(2, 10)
        val pmm = response.copyOfRange(10, min(18, response.size))
        return idm to pmm
    }

    private fun requestSystemCodes(idm: ByteArray): List<Int> {
        val body = ByteArray(1 + 8)
        body[0] = 0x0C
        System.arraycopy(idm, 0, body, 1, 8)
        val frame = addLength(body)
        val response = transceive(frame)
        if (response.size < 12 || response[1].toInt() != 0x0D) {
            return emptyList()
        }
        val count = response[10].toInt() and 0xFF
        if (count == 0) return emptyList()
        val codes = mutableListOf<Int>()
        var offset = 11
        repeat(count) {
            if (offset + 1 >= response.size) return@repeat
            val value =
                ((response[offset].toInt() and 0xFF) shl 8) or (response[offset + 1].toInt() and 0xFF)
            codes += value
            offset += 2
        }
        return codes
    }

    private fun searchServiceCode(idm: ByteArray, serviceIndex: Int): Int? {
        val body = ByteArray(1 + 8 + 2)
        body[0] = 0x0A
        System.arraycopy(idm, 0, body, 1, 8)
        body[9] = (serviceIndex and 0xFF).toByte()
        body[10] = ((serviceIndex shr 8) and 0xFF).toByte()
        val frame = addLength(body)
        val response = transceive(frame)
        if (response.size < 12 || response[1].toInt() != 0x0B) {
            return null
        }
        val payload = response.copyOfRange(10, response.size)
        if (payload.size != 2) return null
        val code =
            (payload[0].toInt() and 0xFF) or ((payload[1].toInt() and 0xFF) shl 8)
        if (code == 0xFFFF) return null
        return code
    }

    private fun buildReadCommand(
        idm: ByteArray,
        serviceCode: Int,
        blockNumbers: List<Int>
    ): ByteArray {
        val serviceLe =
            byteArrayOf((serviceCode and 0xFF).toByte(), ((serviceCode shr 8) and 0xFF).toByte())
        val blockList = ByteArray(blockNumbers.size * 2)
        var offset = 0
        blockNumbers.forEach { block ->
            blockList[offset++] = (0x80).toByte()
            blockList[offset++] = block.toByte()
        }

        val body = ByteArray(1 + 8 + 1 + 2 + 1 + blockList.size)
        offset = 0
        body[offset++] = 0x06
        System.arraycopy(idm, 0, body, offset, 8)
        offset += 8
        body[offset++] = 0x01
        System.arraycopy(serviceLe, 0, body, offset, 2)
        offset += 2
        body[offset++] = blockNumbers.size.toByte()
        System.arraycopy(blockList, 0, body, offset, blockList.size)

        return addLength(body)
    }

    private fun addLength(payload: ByteArray): ByteArray {
        val frame = ByteArray(payload.size + 1)
        frame[0] = (payload.size + 1).toByte()
        System.arraycopy(payload, 0, frame, 1, payload.size)
        return frame
    }

    private fun transceive(frame: ByteArray): ByteArray {
        return try {
            nfcF.transceive(frame)
        } catch (e: IOException) {
            Log.e(logTag, "transceive failed", e)
            ByteArray(0)
        }
    }

    private inline fun <T> withConnection(block: () -> T): T {
        nfcF.connect()
        return try {
            block()
        } finally {
            runCatching { nfcF.close() }
        }
    }
}
