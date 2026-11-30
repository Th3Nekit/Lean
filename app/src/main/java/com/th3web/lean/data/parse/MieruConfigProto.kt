package com.th3web.lean.data.parse

import android.util.Base64
import com.th3web.lean.data.model.Outbound

internal object MieruConfigProto {
    data class Entry(val name: String, val outbound: Outbound.Mieru)

    fun parse(payload: String): List<Entry> = runCatching {
        val bytes = Base64.decode(payload, Base64.DEFAULT)
        val out = mutableListOf<Entry>()
        Reader(bytes).forEachField { field, reader ->
            if (field == FIELD_PROFILES) out += profile(reader.lengthDelimited())
            else reader.skip(field)
        }
        out
    }.getOrDefault(emptyList())

    private fun profile(bytes: ByteArray): List<Entry> {
        var name = ""
        var username = ""
        var password = ""
        var mtu = ShareLinks.DEFAULT_MIERU_MTU
        val servers = mutableListOf<ByteArray>()
        Reader(bytes).forEachField { field, reader ->
            when (field) {
                1 -> name = reader.string()
                2 -> {
                    val user = reader.lengthDelimited()
                    Reader(user).forEachField { f, r ->
                        when (f) {
                            1 -> username = r.string()
                            2 -> password = r.string()
                            else -> r.skip(f)
                        }
                    }
                }
                3 -> servers += reader.lengthDelimited()
                4 -> mtu = reader.varint().toInt().takeIf { it in ShareLinks.MIERU_MTU_RANGE } ?: mtu
                else -> reader.skip(field)
            }
        }
        return servers.flatMap { endpoints(it, name, username, password, mtu) }
    }

    private fun endpoints(
        bytes: ByteArray,
        profileName: String,
        username: String,
        password: String,
        mtu: Int,
    ): List<Entry> {
        var host = ""
        var domain = ""
        val bindings = mutableListOf<Pair<Int, String>>()
        Reader(bytes).forEachField { field, reader ->
            when (field) {
                1 -> host = reader.string()
                2 -> domain = reader.string()
                3 -> binding(reader.lengthDelimited())?.let { bindings += it }
                else -> reader.skip(field)
            }
        }
        val server = domain.ifBlank { host }
        if (server.isBlank()) return emptyList()
        val label = profileName.ifBlank { server }
        return bindings.mapIndexed { index, (port, transport) ->
            Entry(
                name = if (bindings.size > 1) "$label #${index + 1}" else label,
                outbound = Outbound.Mieru(
                    server = server,
                    serverPort = port,
                    transport = transport,
                    username = username,
                    password = password,
                    mtu = mtu,
                ),
            )
        }
    }

    private fun binding(bytes: ByteArray): Pair<Int, String>? {
        var port = 0
        var protocol = 0L
        var range = ""
        Reader(bytes).forEachField { field, reader ->
            when (field) {
                1 -> port = reader.varint().toInt()
                2 -> protocol = reader.varint()
                3 -> range = reader.string()
                else -> reader.skip(field)
            }
        }
        val resolved = if (port != 0) port else range.substringBefore('-').trim().toIntOrNull() ?: 0
        if (resolved !in 1..65535) return null
        return resolved to transportOf(protocol)
    }

    private fun transportOf(value: Long): String = if (value == 1L) "UDP" else "TCP"

    private const val FIELD_PROFILES = 1

    private class Reader(private val bytes: ByteArray) {
        private var pos = 0

        fun forEachField(block: (field: Int, reader: Reader) -> Unit) {
            while (pos < bytes.size) {
                val key = varint()
                val field = (key ushr 3).toInt()
                wireType = (key and 0x7).toInt()
                if (field <= 0) return
                block(field, this)
            }
        }

        private var wireType = 0

        fun varint(): Long {
            var result = 0L
            var shift = 0
            while (pos < bytes.size) {
                val b = bytes[pos++].toInt()
                result = result or ((b and 0x7F).toLong() shl shift)
                if (b and 0x80 == 0) break
                shift += 7
                if (shift > 63) break
            }
            return result
        }

        fun lengthDelimited(): ByteArray {
            val length = varint().toInt()
            if (length < 0 || pos + length > bytes.size) {
                pos = bytes.size
                return ByteArray(0)
            }
            val slice = bytes.copyOfRange(pos, pos + length)
            pos += length
            return slice
        }

        fun string(): String = String(lengthDelimited(), Charsets.UTF_8)

        fun skip(@Suppress("UNUSED_PARAMETER") field: Int) {
            when (wireType) {
                0 -> varint()
                1 -> pos += 8
                2 -> lengthDelimited()
                5 -> pos += 4
                else -> pos = bytes.size
            }
            if (pos > bytes.size) pos = bytes.size
        }
    }
}
