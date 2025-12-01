package org.soralis.hce_fcf.model

data class Card(val name: String, val idm: String, val sys: String)
data class BlockDump(val blockNumber: Int, val dataHex: String)
data class ServiceDump(val serviceCode: String, val blocks: List<BlockDump>)
data class SystemDump(val systemCode: String, val services: List<ServiceDump>)
data class CardDump(val idm: String, val pmm: String, val systems: List<SystemDump>)
