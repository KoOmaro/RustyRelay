package com.sujalx7.rustyrelay.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import com.sujalx7.rustyrelay.protocol.CodecKind
import com.sujalx7.rustyrelay.protocol.ControlJson
import com.sujalx7.rustyrelay.protocol.ControlReply
import com.sujalx7.rustyrelay.protocol.LatencyPreset
import com.sujalx7.rustyrelay.protocol.PacketDecoder
import com.sujalx7.rustyrelay.protocol.ProtocolConstants
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicBoolean

data class ClientSnapshot(
    val status: String = "Disconnected",
    val connected: Boolean = false,
    val error: String? = null,
    val jitter: JitterStats = JitterStats(),
    val sampleRate: Int = 48_000,
    val channels: Int = 2,
    val bitrateKbps: Int = 0,
    val elapsedSecs: Int = 0,
    val latencyHistory: List<Float> = emptyList(),
)

class RelayClient {
    private val running = AtomicBoolean(false)
    private var worker: Thread? = null

    @Volatile
    private var volume: Float = 1.0f

    @Volatile
    private var muted: Boolean = false

    @Volatile
    private var activeTrack: AudioTrack? = null

    @Volatile
    private var activeJitter: JitterBuffer? = null

    @Volatile
    private var customDeviceName: String? = null

    private val _state = MutableStateFlow(ClientSnapshot())
    val state: StateFlow<ClientSnapshot> = _state

    fun setVolume(value: Float) {
        volume = value.coerceIn(0f, 1f)
        applyGain()
    }

    fun setMuted(value: Boolean) {
        muted = value
        applyGain()
    }

    fun setDeviceName(name: String) {
        customDeviceName = name.trim().ifEmpty { null }
    }

    /** Updates buffer preset immediately while connected. */
    fun setLatencyPreset(preset: LatencyPreset) {
        activeJitter?.updatePreset(preset)
    }

    private fun applyGain() {
        val gain = if (muted) 0f else volume
        runCatching { activeTrack?.setVolume(gain) }
    }

    fun start(host: String, port: Int, pin: String?, preset: LatencyPreset) {
        stop()
        running.set(true)
        _state.value = ClientSnapshot(status = "Connecting to $host:$port...")

        worker = Thread {
            var udpSocket: DatagramSocket? = null
            var tcpSocket: Socket? = null
            var track: AudioTrack? = null
            val startedMs = System.currentTimeMillis()
            val history = ArrayDeque<Float>(40)
            var bytesWindow = 0L
            var windowStartMs = startedMs

            try {
                udpSocket = DatagramSocket(null).apply {
                    reuseAddress = true
                    bind(InetSocketAddress(0))
                    soTimeout = 50
                }
                val localUdpPort = udpSocket.localPort

                tcpSocket = Socket().apply {
                    connect(InetSocketAddress(host.trim(), port), 5_000)
                    soTimeout = 5_000
                    tcpNoDelay = true
                }
                val reader = BufferedReader(InputStreamReader(tcpSocket.getInputStream(), Charsets.UTF_8))
                val helloLine = reader.readLine() ?: throw IllegalStateException("Sender closed connection")
                val hello = ControlJson.decodeReply(helloLine) as? ControlReply.Hello
                    ?: throw IllegalStateException("Invalid hello from sender")
                if (hello.protocolVersion != ProtocolConstants.PROTOCOL_VERSION) {
                    throw IllegalStateException("Protocol version mismatch (${hello.protocolVersion})")
                }
                if (hello.pinRequired && pin.isNullOrBlank()) {
                    throw IllegalStateException("PIN required by sender")
                }

                val defaultName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifEmpty { "Android" }
                val deviceName = (customDeviceName ?: defaultName).take(48)
                val pairLine = ControlJson.encodePair(deviceName, pin, localUdpPort)
                tcpSocket.getOutputStream().write(pairLine.toByteArray(Charsets.UTF_8))
                tcpSocket.getOutputStream().flush()

                val replyLine = reader.readLine() ?: throw IllegalStateException("No pairing reply")
                val pairOk = when (val reply = ControlJson.decodeReply(replyLine)) {
                    is ControlReply.PairOk -> reply
                    is ControlReply.PairRejected -> throw IllegalStateException(reply.reason)
                    else -> throw IllegalStateException("Unexpected pairing reply")
                }

                val cfg = pairOk.config
                val channelMask = if (cfg.channels == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
                val minBuf = AudioTrack.getMinBufferSize(cfg.sampleRate, channelMask, AudioFormat.ENCODING_PCM_16BIT)
                val builder = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(cfg.sampleRate)
                            .setChannelMask(channelMask)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(minBuf.coerceAtLeast(4096))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                }

                track = builder.build()
                activeTrack = track
                applyGain()
                track.play()

                val frameMs = (cfg.frameSamples.toFloat() / cfg.sampleRate.coerceAtLeast(1)) * 1000f
                val jitter = JitterBuffer(preset, frameMs)
                activeJitter = jitter
                val recvBuf = ByteArray(ProtocolConstants.HEADER_LEN + ProtocolConstants.MAX_PAYLOAD_LEN)
                val datagram = DatagramPacket(recvBuf, recvBuf.size)
                var lastEmit = 0L

                _state.value = ClientSnapshot(
                    status = "Connected · ${hello.deviceName}",
                    connected = true,
                    sampleRate = cfg.sampleRate,
                    channels = cfg.channels,
                )

                while (running.get()) {
                    try {
                        udpSocket.receive(datagram)
                        bytesWindow += datagram.length.toLong()
                        val pkt = PacketDecoder.decode(datagram.data, datagram.length)
                        if (pkt != null && pkt.header.codec == CodecKind.PCM16) {
                            jitter.push(pkt.header.seq, pkt.payload)
                        }
                    } catch (_: SocketTimeoutException) {
                    }

                    while (true) {
                        val frame = jitter.pop() ?: break
                        track.write(frame, 0, frame.size, AudioTrack.WRITE_NON_BLOCKING)
                    }

                    val now = System.currentTimeMillis()
                    if (now - lastEmit >= 250L) {
                        val dtMs = (now - windowStartMs).coerceAtLeast(1L)
                        val kbps = ((bytesWindow * 8L) / dtMs).toInt()
                        if (dtMs >= 1000L) {
                            bytesWindow = 0L
                            windowStartMs = now
                        }
                        val js = jitter.stats()
                        if (history.size >= 40) history.removeFirst()
                        history.addLast(js.estimatedLatencyMs)

                        lastEmit = now
                        _state.value = ClientSnapshot(
                            status = "Connected · ${hello.deviceName}",
                            connected = true,
                            jitter = js,
                            sampleRate = cfg.sampleRate,
                            channels = cfg.channels,
                            bitrateKbps = kbps,
                            elapsedSecs = ((now - startedMs) / 1000L).toInt(),
                            latencyHistory = history.toList(),
                        )
                    }
                }
            } catch (err: Exception) {
                if (running.get()) {
                    _state.value = ClientSnapshot(
                        status = "Error",
                        connected = false,
                        error = err.message ?: "Connection failed",
                    )
                }
            } finally {
                running.set(false)
                activeTrack = null
                activeJitter = null
                runCatching { track?.stop(); track?.release() }
                runCatching { udpSocket?.close() }
                runCatching { tcpSocket?.close() }
                if (_state.value.error == null) {
                    _state.value = ClientSnapshot(status = "Disconnected", connected = false)
                }
            }
        }.apply {
            name = "rustyrelay-audio-client"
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
