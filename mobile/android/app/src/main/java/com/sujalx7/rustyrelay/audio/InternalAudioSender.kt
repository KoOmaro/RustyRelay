package com.sujalx7.rustyrelay.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.os.Build
import androidx.annotation.RequiresApi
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

data class InternalAudioSnapshot(
    val streaming: Boolean = false,
    val status: String = "Phone audio idle",
    val packetsSent: Long = 0,
    val reconnecting: Boolean = false,
    val error: String? = null,
)

/**
 * Captures internal Android playback audio (music, videos, games) via
 * AudioPlaybackCapture API (Android 10+ / API 29+) and streams stereo PCM16
 * frames (48 kHz, 320 frames x 2 ch x 2 B = 1280 B) over UDP 59100 to RustyRelay PC.
 *
 * Works completely independently from [MicSender].
 */
class InternalAudioSender {
    private val running = AtomicBoolean(false)
    private var worker: Thread? = null
    private var activeProjection: MediaProjection? = null

    @Volatile
    private var muted = false

    private val _state = MutableStateFlow(InternalAudioSnapshot())
    val state: StateFlow<InternalAudioSnapshot> = _state

    fun setMuted(value: Boolean) {
        muted = value
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    @SuppressLint("MissingPermission")
    fun start(
        projection: MediaProjection,
        targetHost: String,
        targetPort: Int = ProtocolConstants.DEFAULT_AUDIO_PORT,
    ) {
        stop()
        activeProjection = projection
        running.set(true)
        _state.value = InternalAudioSnapshot(
            streaming = true,
            status = "Starting phone audio capture...",
        )

        val projectionCallback = object : MediaProjection.Callback() {
            override fun onStop() {
                if (running.get()) {
                    _state.value = InternalAudioSnapshot(
                        streaming = false,
                        status = "Capture stopped by Android",
                    )
                    running.set(false)
                }
            }
        }
        runCatching { projection.registerCallback(projectionCallback, null) }

        worker = Thread {
            val sampleRate = 48_000
            val channelMask = AudioFormat.CHANNEL_IN_STEREO
            val encoding = AudioFormat.ENCODING_PCM_16BIT
            val framesPerPacket = 320 // matches PC default_frame_samples(2) = 1280 / 4
            val stereoBytes = framesPerPacket * 4
            val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelMask, encoding)
            var record: AudioRecord? = null
            var socket: DatagramSocket? = null

            try {
                val config = AudioPlaybackCaptureConfiguration.Builder(projection)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build()

                val format = AudioFormat.Builder()
                    .setEncoding(encoding)
                    .setSampleRate(sampleRate)
                    .setChannelMask(channelMask)
                    .build()

                record = AudioRecord.Builder()
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(minBuf.coerceAtLeast(stereoBytes * 8))
                    .setAudioPlaybackCaptureConfig(config)
                    .build()

                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    throw IllegalStateException("AudioPlaybackCapture initialization failed")
                }

                var targetAddr = InetAddress.getByName(targetHost.trim())
                socket = DatagramSocket()

                val packetBuf = ByteArray(ProtocolConstants.HEADER_LEN + stereoBytes)
                val hdr = ByteBuffer.wrap(packetBuf, 0, ProtocolConstants.HEADER_LEN)
                    .order(ByteOrder.BIG_ENDIAN)

                var seq = 0L
                var ts = 0L
                var lastEmit = 0L
                var reconnectDelayMs = 400L

                record.startRecording()
                _state.value = InternalAudioSnapshot(
                    streaming = true,
                    status = "Streaming phone audio → $targetHost:$targetPort",
                )

                while (running.get()) {
                    var offset = 0
                    while (offset < stereoBytes && running.get()) {
                        val r = record.read(
                            packetBuf,
                            ProtocolConstants.HEADER_LEN + offset,
                            stereoBytes - offset,
                        )
                        if (r > 0) {
                            offset += r
                        } else if (r < 0) {
                            break
                        }
                    }
                    if (offset < stereoBytes) continue

                    if (muted) {
                        java.util.Arrays.fill(
                            packetBuf,
                            ProtocolConstants.HEADER_LEN,
                            ProtocolConstants.HEADER_LEN + stereoBytes,
                            0.toByte(),
                        )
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

                    try {
                        val dp = DatagramPacket(
                            packetBuf,
                            ProtocolConstants.HEADER_LEN + stereoBytes,
                            targetAddr,
                            targetPort,
                        )
                        socket?.send(dp)
                        reconnectDelayMs = 400L
                    } catch (_: Exception) {
                        // Brief network interruption — keep capture alive and retry automatically
                        if (!running.get()) break
                        _state.value = InternalAudioSnapshot(
                            streaming = true,
                            reconnecting = true,
                            status = "Reconnecting to $targetHost...",
                            packetsSent = seq,
                        )
                        try {
                            Thread.sleep(reconnectDelayMs)
                        } catch (_: InterruptedException) {
                            break
                        }
                        reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(3000L)
                        runCatching {
                            socket?.close()
                            socket = DatagramSocket()
                            targetAddr = InetAddress.getByName(targetHost.trim())
                        }
                        continue
                    }

                    seq++
                    ts += framesPerPacket.toLong()
                    val now = System.currentTimeMillis()
                    if (now - lastEmit >= 250L) {
                        lastEmit = now
                        _state.value = InternalAudioSnapshot(
                            streaming = true,
                            status = "Streaming phone audio → $targetHost:$targetPort",
                            packetsSent = seq,
                        )
                    }
                }
            } catch (err: Exception) {
                if (running.get()) {
                    _state.value = InternalAudioSnapshot(
                        streaming = false,
                        status = "Phone audio error",
                        error = err.message ?: "Internal audio capture failed",
                    )
                }
            } finally {
                running.set(false)
                runCatching { record?.stop(); record?.release() }
                runCatching { socket?.close() }
                runCatching {
                    projection.unregisterCallback(projectionCallback)
                    projection.stop()
                }
                if (activeProjection === projection) {
                    activeProjection = null
                }
                if (_state.value.error == null) {
                    _state.value = InternalAudioSnapshot(
                        streaming = false,
                        status = "Phone audio idle",
                    )
                }
            }
        }.apply {
            name = "rustyrelay-internal-audio-sender"
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    fun stop() {
        running.set(false)
        worker?.interrupt()
        worker = null
        runCatching { activeProjection?.stop() }
        activeProjection = null
    }
}
