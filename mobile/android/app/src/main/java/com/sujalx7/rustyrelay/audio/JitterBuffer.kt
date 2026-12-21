package com.sujalx7.rustyrelay.audio

import com.sujalx7.rustyrelay.protocol.LatencyPreset
import java.util.TreeMap
import kotlin.math.ceil
import kotlin.math.max

data class JitterStats(
    val received: Long = 0,
    val lost: Long = 0,
    val lateDropped: Long = 0,
    val underruns: Long = 0,
    val bufferedPackets: Int = 0,
    val targetPackets: Int = 0,
    val estimatedLatencyMs: Float = 0f,
) {
    val lossPercent: Float
        get() {
            val total = received + lost
            return if (total <= 0L) 0f else (lost.toFloat() / total.toFloat()) * 100f
        }
}

class JitterBuffer(preset: LatencyPreset, private val frameDurationMs: Float) {
    @Volatile
    private var targetPackets: Int = max(1, ceil(preset.targetBufferMs / max(1f, frameDurationMs)).toInt())
    @Volatile
    private var maxPackets: Int = max(16, targetPackets * 6)
    private val queue = TreeMap<Long, ByteArray>()
    private var nextSeq: Long? = null
    private var primed: Boolean = false

    private var received: Long = 0
    private var lost: Long = 0
    private var lateDropped: Long = 0
    private var underruns: Long = 0

    /** Allows switching buffer preset live without reconnecting. */
    fun updatePreset(preset: LatencyPreset) {
        val nextTarget = max(1, ceil(preset.targetBufferMs / max(1f, frameDurationMs)).toInt())
        targetPackets = nextTarget
        maxPackets = max(16, nextTarget * 6)
        // If tightening buffer while connected, trim excess oldest frames immediately.
        while (queue.size > nextTarget + 2) {
            val oldest = queue.firstKey()
            queue.remove(oldest)
            val expected = nextSeq
            if (expected == null || oldest >= expected) {
                nextSeq = oldest + 1L
            }
            lateDropped++
        }
    }

    fun push(seq: Long, payload: ByteArray) {
        received++
        val expected = nextSeq
        if (expected != null && seq < expected) {
            if (primed) {
                lateDropped++
                return
            }
            nextSeq = seq
        }

        if (queue.size >= maxPackets) {
            val oldest = queue.firstKey()
            queue.remove(oldest)
            val currentExpected = nextSeq
            if (currentExpected == null || oldest >= currentExpected) {
                nextSeq = oldest + 1L
            }
            lateDropped++
        }

        queue[seq] = payload
        if (nextSeq == null) {
            nextSeq = seq
        }
        if (queue.size >= targetPackets) {
            primed = true
        }
    }

    fun pop(): ByteArray? {
        if (!primed) return null
        val expected = nextSeq ?: return null
        val exact = queue.remove(expected)
        if (exact != null) {
            nextSeq = expected + 1L
            return exact
        }

        if (queue.size >= targetPackets && queue.isNotEmpty()) {
            val firstAvail = queue.firstKey()
            if (firstAvail > expected) {
                lost += (firstAvail - expected)
                nextSeq = firstAvail + 1L
                return queue.remove(firstAvail)
            }
        }

        underruns++
        if (queue.isEmpty()) {
            primed = false
        }
        return null
    }

    fun stats(): JitterStats = JitterStats(
        received = received,
        lost = lost,
        lateDropped = lateDropped,
        underruns = underruns,
        bufferedPackets = queue.size,
        targetPackets = targetPackets,
        estimatedLatencyMs = queue.size * frameDurationMs,
    )
}
