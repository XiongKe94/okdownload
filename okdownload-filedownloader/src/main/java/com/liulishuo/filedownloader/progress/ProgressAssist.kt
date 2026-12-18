/*
 * Copyright (c) 2018 LingoChamp Inc.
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

package com.liulishuo.filedownloader.progress

import androidx.annotation.VisibleForTesting
import com.liulishuo.filedownloader.CompatListenerAssist
import com.liulishuo.filedownloader.DownloadTaskAdapter
import com.liulishuo.okdownload.SpeedCalculator
import com.liulishuo.okdownload.core.Util
import java.util.concurrent.atomic.AtomicLong

class ProgressAssist(
    private val maxProgressCount: Int,
    private val speedCalculator: SpeedCalculator = SpeedCalculator()
) {

    @VisibleForTesting
    val sofarBytesCounter: AtomicLong = AtomicLong(0)

    @VisibleForTesting
    val incrementBytes: AtomicLong = AtomicLong(0)

    @VisibleForTesting
    var callbackMinIntervalBytes: Long = CALLBACK_SAFE_MIN_INTERVAL_BYTES.toLong()

    fun calculateCallbackMinIntervalBytes(contentLength: Long) {
        callbackMinIntervalBytes = if (maxProgressCount <= 0) {
            NO_ANY_PROGRESS_CALLBACK.toLong()
        } else if (contentLength == TOTAL_VALUE_IN_CHUNKED_RESOURCE) {
            CALLBACK_SAFE_MIN_INTERVAL_BYTES.toLong()
        } else {
            val minIntervalBytes = contentLength / maxProgressCount
            if (minIntervalBytes <= 0) CALLBACK_SAFE_MIN_INTERVAL_BYTES.toLong()
            else minIntervalBytes
        }
        Util.d(
            TAG,
            "contentLength: $contentLength callbackMinIntervalBytes: $callbackMinIntervalBytes"
        )
    }

    fun onProgress(
        downloadTaskAdapter: DownloadTaskAdapter,
        increaseBytes: Long,
        callback: CompatListenerAssist.CompatListenerAssistCallback
    ) {
        speedCalculator.downloading(increaseBytes)
        val sofar = sofarBytesCounter.addAndGet(increaseBytes)
        if (canCallbackProgress(increaseBytes)) {
            callback.progress(downloadTaskAdapter, sofar, downloadTaskAdapter.totalBytesInLong)
        }
    }

    @VisibleForTesting
    fun canCallbackProgress(increaseBytes: Long): Boolean {
        if (callbackMinIntervalBytes == NO_ANY_PROGRESS_CALLBACK.toLong()) return false
        val increment = incrementBytes.addAndGet(increaseBytes)
        if (increment >= callbackMinIntervalBytes) {
            incrementBytes.addAndGet(-callbackMinIntervalBytes)
            return true
        }
        return false
    }

    val sofarBytes: Long get() = sofarBytesCounter.get()

    fun clearProgress() {
        Util.d(
            TAG,
            "clear progress, sofar: " + sofarBytesCounter.get()
                + " increment: " + incrementBytes.get()
        )
        sofarBytesCounter.set(0)
        incrementBytes.set(0)
        speedCalculator.flush()
    }

    fun initSofarBytes(soFarBytes: Long) {
        Util.d(TAG, "init sofar: $soFarBytes")
        sofarBytesCounter.set(soFarBytes)
    }

    /**
     * The speed in KB/s; reading it flushes the underlying [SpeedCalculator].
     */
    val speed: Long get() = speedCalculator.getBytesPerSecondAndFlush() / 1024

    companion object {
        internal const val CALLBACK_SAFE_MIN_INTERVAL_BYTES = 1
        internal const val NO_ANY_PROGRESS_CALLBACK = -1
        private const val TOTAL_VALUE_IN_CHUNKED_RESOURCE = -1L
        private const val TAG = "ProgressAssist"
    }
}
