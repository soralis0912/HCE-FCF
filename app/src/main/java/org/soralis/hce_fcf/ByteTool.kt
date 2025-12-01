package org.soralis.hce_fcf

class ByteTool {
    companion object {
        fun b(byte: Int) = byte.toByte()
    }
}

fun ByteArray.toHexString(): String = joinToString("") { "%02X".format(it) }

fun hexToBytes(hex: String): ByteArray {
    val cleaned = hex.trim().uppercase()
    val result = ByteArray(cleaned.length / 2)
    var i = 0
    while (i < cleaned.length) {
        val byte = cleaned.substring(i, i + 2).toInt(16).toByte()
        result[i / 2] = byte
        i += 2
    }
    return result
}
