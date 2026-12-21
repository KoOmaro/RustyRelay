package com.sujalx7.rustyrelay.protocol

import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder

object ProtocolConstants {
    const val MAGIC_0: Byte = 0x52 // 'R'
    const val MAGIC_1: Byte = 0x52 // 'R'
    const val PROTOCOL_VERSION: Int = 1
    const val HEADER_LEN: Int = 16
    const val MAX_PAYLOAD_LEN: Int = 1400
    const val DEFAULT_AUDIO_PORT: Int = 59100
    const val DEFAULT_CONTROL_PORT: Int = 59101
    const val SERVICE_TYPE: String = "_rustyrelay._udp."
}

enum class CodecKind(val wireId: Int) {
    OPUS(0),
    PCM16(1);

    companion object {
        fun fromWire(value: Int): CodecKind? = values().firstOrNull { it.wireId == value }
    }
}

enum class LatencyPreset(val label: String, val targetBufferMs: Int) {
    ULTRA_LOW("Ultra Low (10 ms)", 10),
    BALANCED("Balanced (25 ms)", 25),
    STABLE("Stable (60 ms)", 60),
}

data class PacketHeader(
    val version: Int,
    val codec: CodecKind,
    val seq: Long,
    val timestamp: Long,
    val payloadLen: Int,
    val flags: Int,
)

data class RelayPacket(
    val header: PacketHeader,
    val payload: ByteArray,
)

object PacketDecoder {
    fun decode(raw: ByteArray, length: Int = raw.size): RelayPacket? {
        if (length < ProtocolConstants.HEADER_LEN) return null
        if (raw[0] != ProtocolConstants.MAGIC_0 || raw[1] != ProtocolConstants.MAGIC_1) return null
        val version = raw[2].toInt() and 0xFF
        if (version != ProtocolConstants.PROTOCOL_VERSION) return null
        val codec = CodecKind.fromWire(raw[3].toInt() and 0xFF) ?: return null

        val buf = ByteBuffer.wrap(raw, 4, 12).order(ByteOrder.BIG_ENDIAN)
        val seq = buf.int.toLong() and 0xFFFF_FFFFL
        val timestamp = buf.int.toLong() and 0xFFFF_FFFFL
        val payloadLen = buf.short.toInt() and 0xFFFF
        val flags = buf.short.toInt() and 0xFFFF

        if (payloadLen > ProtocolConstants.MAX_PAYLOAD_LEN) return null
        if (length - ProtocolConstants.HEADER_LEN != payloadLen) return null

        val payload = raw.copyOfRange(ProtocolConstants.HEADER_LEN, ProtocolConstants.HEADER_LEN + payloadLen)
        return RelayPacket(
            header = PacketHeader(version, codec, seq, timestamp, payloadLen, flags),
            payload = payload,
        )
    }
}

data class StreamConfig(
    val sampleRate: Int,
    val channels: Int,
    val frameSamples: Int,
    val codec: String,
    val audioPort: Int,
)

sealed class ControlReply {
    data class Hello(val protocolVersion: Int, val deviceName: String, val pinRequired: Boolean) : ControlReply()
    data class PairOk(val sessionId: String, val config: StreamConfig) : ControlReply()
    data class PairRejected(val reason: String) : ControlReply()
}

object ControlJson {
    fun encodePair(deviceName: String, pin: String?, listenUdpPort: Int): String {
        val obj = JSONObject()
        obj.put("type", "pair")
        obj.put("device_name", deviceName)
        if (!pin.isNullOrBlank()) {
            obj.put("pin", pin.trim())
        } else {
            obj.put("pin", JSONObject.NULL)
        }
        obj.put("listen_udp_port", listenUdpPort)
        return obj.toString() + "\n"
    }

    fun decodeReply(line: String): ControlReply? {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.length > 4096) return null
        val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
        return when (obj.optString("type")) {
            "hello" -> ControlReply.Hello(
                protocolVersion = obj.optInt("protocol_version", 0),
                deviceName = obj.optString("device_name", "PC"),
                pinRequired = obj.optBoolean("pin_required", false),
            )
            "pair_ok" -> {
                val cfgObj = obj.optJSONObject("config") ?: return null
                ControlReply.PairOk(
                    sessionId = obj.optString("session_id", ""),
                    config = StreamConfig(
                        sampleRate = cfgObj.optInt("sampleRate", 48_000),
                        channels = cfgObj.optInt("channels", 2),
                        frameSamples = cfgObj.optInt("frameSamples", 320),
                        codec = cfgObj.optString("codec", "pcm16"),
                        audioPort = cfgObj.optInt("audioPort", ProtocolConstants.DEFAULT_AUDIO_PORT),
                    ),
                )
            }
            "pair_rejected" -> ControlReply.PairRejected(
                reason = obj.optString("reason", "Pairing rejected"),
            )
            else -> null
        }
    }
}
