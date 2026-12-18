/*
 * Copyright (c) 2017 LingoChamp Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.liulishuo.okdownload

import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.core.Util
import kotlin.math.max

class SpeedCalculator {

    @VisibleForTesting
    var timestamp = 0L

    @VisibleForTesting
    var increaseBytes = 0L

    @VisibleForTesting
    var bytesPerSecond = 0L

    @VisibleForTesting
    var beginTimestamp = 0L

    @VisibleForTesting
    var endTimestamp = 0L

    @VisibleForTesting
    var allIncreaseBytes = 0L

    @Synchronized
    fun reset() {
        timestamp = 0
        increaseBytes = 0
        bytesPerSecond = 0

        beginTimestamp = 0
        endTimestamp = 0
        allIncreaseBytes = 0
    }

    // convenience for unit test
    @VisibleForTesting
    fun nowMillis(): Long = SystemClock.uptimeMillis()

    @Synchronized
    fun downloading(increaseBytes: Long) {
        if (timestamp == 0L) {
            timestamp = nowMillis()
            beginTimestamp = timestamp
        }

        this.increaseBytes += increaseBytes
        allIncreaseBytes += increaseBytes
    }

    @Synchronized
    fun flush() {
        val nowMillis = nowMillis()
        val sinceNowIncreaseBytes = increaseBytes
        val durationMillis = max(1, nowMillis - timestamp)

        increaseBytes = 0
        timestamp = nowMillis

        // precision loss
        bytesPerSecond = (sinceNowIncreaseBytes.toFloat() / durationMillis * 1000f).toLong()
    }

    /**
     * Get instant bytes per-second.
     */
    fun getInstantBytesPerSecondAndFlush(): Long {
        flush()
        return bytesPerSecond
    }

    /**
     * Get bytes per-second and only if duration is greater than or equal to 1 second will flush and
     * re-calculate speed.
     */
    @Synchronized
    fun getBytesPerSecondAndFlush(): Long {
        val interval = nowMillis() - timestamp
        if (interval < 1000 && bytesPerSecond != 0L) return bytesPerSecond

        // the first time we using 500 milliseconds to let speed valid more quick
        if (bytesPerSecond == 0L && interval < 500) return 0

        return getInstantBytesPerSecondAndFlush()
    }

    val bytesPerSecondFromBegin: Long
        @Synchronized get() {
            val endTimestamp = if (endTimestamp == 0L) nowMillis() else endTimestamp
            val sinceNowIncreaseBytes = allIncreaseBytes
            val durationMillis = max(1, endTimestamp - beginTimestamp)

            // precision loss
            return (sinceNowIncreaseBytes.toFloat() / durationMillis * 1000f).toLong()
        }

    @Synchronized
    fun endTask() {
        endTimestamp = nowMillis()
    }

    /**
     * Get instant speed
     */
    fun instantSpeed(): String = getSpeedWithSIAndFlush()

    /**
     * Get speed with at least one second duration.
     */
    fun speed(): String = humanReadableSpeed(getBytesPerSecondAndFlush(), true)

    /**
     * Get last time calculated speed.
     */
    fun lastSpeed(): String = humanReadableSpeed(bytesPerSecond, true)

    val instantSpeedDurationMillis: Long
        @Synchronized get() = nowMillis() - timestamp

    /**
     * With wikipedia: https://en.wikipedia.org/wiki/Kibibyte
     *
     * 1KiB = 2^10B = 1024B
     * 1MiB = 2^10KB = 1024KB
     */
    fun getSpeedWithBinaryAndFlush(): String =
        humanReadableSpeed(getInstantBytesPerSecondAndFlush(), false)

    /**
     * With wikipedia: https://en.wikipedia.org/wiki/Kilobyte
     *
     * 1KB = 1000B
     * 1MB = 1000KB
     */
    fun getSpeedWithSIAndFlush(): String =
        humanReadableSpeed(getInstantBytesPerSecondAndFlush(), true)

    fun averageSpeed(): String = speedFromBegin()

    fun speedFromBegin(): String = humanReadableSpeed(bytesPerSecondFromBegin, true)

    private companion object {
        private fun humanReadableSpeed(bytes: Long, si: Boolean): String =
            Util.humanReadableBytes(bytes, si) + "/s"
    }
}
