package com.sujalx7.rustyrelay.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.sujalx7.rustyrelay.protocol.CodecKind
import com.sujalx7.rustyrelay.protocol.ProtocolConstants
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

data class MicSnapshot(
    val streaming: Boolean = false,
    val status: String = "Mic idle",
    val packetsSent: Long = 0,
    val error: String? = null,
)

/**
 * Captures the Android microphone via AudioRecord (48 kHz mono) and duplicates
 * each sample into stereo PCM16 frames (320 frames x 2 ch x 2 B = 1280 B) so it
 * matches RustyRelay PC's default UDP 59100 receiver (48 kHz stereo) byte-for-byte.
 */
class MicSender {
    private val running = AtomicBoolean(false)
    private var worker: Thread? = null

    @Volatile
    private var muted = false

    private val _state = MutableStateFlow(MicSnapshot())
    val state: StateFlow<MicSnapshot> = _state

    fun setMuted(value: Boolean) {
        muted = value
    }

    @SuppressLint("MissingPermission")
    fun start(targetHost: String, targetPort: Int = ProtocolConstants.DEFAULT_AUDIO_PORT) {
        stop()
        running.set(true)
        _state.value = MicSnapshot(streaming = true, status = "Starting mic...")

        worker = Thread {
            val sampleRate = 48_000
            val channelConfig = AudioFormat.CHANNEL_IN_MONO
            val encoding = AudioFormat.ENCODING_PCM_16BIT
            val framesPerPacket = 320 // matches PC default_frame_samples(2) = 1280 / 4
            val monoBytes = framesPerPacket * 2
            val stereoBytes = framesPerPacket * 4
            val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, encoding)
            var record: AudioRecord? = null
            var socket: DatagramSocket? = null

            try {
                val targetAddr = InetAddress.getByName(targetHost.trim())
                socket = DatagramSocket()
                record = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    channelConfig,
                    encoding,
                    minBuf.coerceAtLeast(monoBytes * 6),
                )
                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    throw IllegalStateException("Microphone initialization failed")
                }

                val monoPcm = ByteArray(monoBytes)
                val packetBuf = ByteArray(ProtocolConstants.HEADER_LEN + stereoBytes)
                val hdr = ByteBuffer.wrap(packetBuf, 0, ProtocolConstants.HEADER_LEN)
                    .order(ByteOrder.BIG_ENDIAN)

                var seq = 0L
                var ts = 0L
                var lastEmit = 0L
                record.startRecording()
                _state.value = MicSnapshot(streaming = true, status = "Streaming mic → $targetHost:$targetPort")

                while (running.get()) {
                    var offset = 0
                    while (offset < monoBytes && running.get()) {
                        val r = record.read(monoPcm, offset, monoBytes - offset)
                        if (r > 0) offset += r else break
                    }
                    if (offset < monoBytes) continue

                    // Duplicate mono sample into L+R stereo little-endian i16
                    var dst = ProtocolConstants.HEADER_LEN
                    var i = 0
                    while (i < monoBytes) {
                        val lo = if (muted) 0 else monoPcm[i]
                        val hi = if (muted) 0 else monoPcm[i + 1]
                        packetBuf[dst] = lo
                        packetBuf[dst + 1] = hi
                        packetBuf[dst + 2] = lo
                        packetBuf[dst + 3] = hi
                        i += 2
                        dst += 4
                    }

                    hdr.clear()
                    hdr.put(ProtocolConstants.MAGIC_0)
                    hdr.put(ProtocolConstants.MAGIC_1)
                    hdr.put(ProtocolConstants.PROTOCOL_VERSION.toByte())
                    hdr.put(CodecKind.PCM16.wireId.toByte())
                    hdr.putInt(seq.toInt())
                    hdr.putInt(ts.toInt())
                    hdr.putShort(stereoBytes.toShort())
                    hdr.putShort(if (muted) 2 else 0)

                    val dp = DatagramPacket(packetBuf, ProtocolConstants.HEADER_LEN + stereoBytes, targetAddr, targetPort)
                    socket.send(dp)

                    seq++
                    ts += framesPerPacket.toLong()
                    val now = System.currentTimeMillis()
                    if (now - lastEmit >= 250L) {
                        lastEmit = now
                        _state.value = MicSnapshot(
                            streaming = true,
                            status = "Streaming mic → $targetHost:$targetPort",
                            packetsSent = seq,
                        )
                    }
                }
            } catch (err: Exception) {
                if (running.get()) {
                    _state.value = MicSnapshot(
                        streaming = false,
                        status = "Mic error",
                        error = err.message ?: "Mic streaming failed",
                    )
                }
            } finally {
                running.set(false)
                runCatching { record?.stop(); record?.release() }
                runCatching { socket?.close() }
                if (_state.value.error == null) {
                    _state.value = MicSnapshot(streaming = false, status = "Mic idle")
                }
            }
        }.apply {
            name = "rustyrelay-mic-sender"
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    fun stop() {
        running.set(false)
        worker?.interrupt()
        worker = null
    }
}
