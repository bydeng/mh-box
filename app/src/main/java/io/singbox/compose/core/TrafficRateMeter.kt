package io.singbox.compose.core

import io.singbox.compose.data.TrafficSnapshot

/**
 * Converts cumulative mihomo counters into bytes-per-second rates using the
 * actual monotonic time between successful samples. Calls made after a failed
 * poll or a delayed poll therefore do not turn the whole accumulated delta into
 * an overstated instantaneous rate.
 */
internal class TrafficRateMeter {
    private var initialized = false
    private var lastUpload = 0L
    private var lastDownload = 0L
    private var lastSampleNanos = 0L

    fun reset() {
        initialized = false
        lastUpload = 0L
        lastDownload = 0L
        lastSampleNanos = 0L
    }

    /**
     * Returns null until there are two comparable samples. A counter reset or
     * a non-positive time step re-establishes the baseline and returns a zero
     * snapshot so an old rate is not left on screen.
     */
    fun sample(uploadTotal: Long, downloadTotal: Long, nowNanos: Long): TrafficSnapshot? {
        val upload = uploadTotal.coerceAtLeast(0)
        val download = downloadTotal.coerceAtLeast(0)
        if (!initialized) {
            initialized = true
            lastUpload = upload
            lastDownload = download
            lastSampleNanos = nowNanos
            return null
        }
        val elapsed = nowNanos - lastSampleNanos
        val counterReset = upload < lastUpload || download < lastDownload
        if (counterReset || elapsed < 0) {
            lastUpload = upload
            lastDownload = download
            lastSampleNanos = nowNanos
            return TrafficSnapshot()
        }
        // Ignore a duplicate timestamp without consuming its counter delta.
        if (elapsed == 0L) return null
        val uploadBytes = upload - lastUpload
        val downloadBytes = download - lastDownload
        lastUpload = upload
        lastDownload = download
        lastSampleNanos = nowNanos
        return TrafficSnapshot(
            uplink = bytesPerSecond(uploadBytes, elapsed),
            downlink = bytesPerSecond(downloadBytes, elapsed),
        )
    }

    private fun bytesPerSecond(bytes: Long, elapsedNanos: Long): Long {
        val rate = bytes.toDouble() * NANOS_PER_SECOND / elapsedNanos.toDouble()
        return if (rate.isFinite()) rate.toLong().coerceAtLeast(0) else Long.MAX_VALUE
    }

    private companion object {
        const val NANOS_PER_SECOND = 1_000_000_000.0
    }
}
