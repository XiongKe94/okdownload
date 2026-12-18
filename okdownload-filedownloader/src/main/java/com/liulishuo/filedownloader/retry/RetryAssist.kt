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

package com.liulishuo.filedownloader.retry

import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.DownloadTask
import java.util.concurrent.atomic.AtomicInteger

class RetryAssist(
    @get:VisibleForTesting
    val retryTimes: Int
) {

    @VisibleForTesting
    val retriedTimesCounter: AtomicInteger = AtomicInteger(0)

    val retriedTimes: Int get() = retriedTimesCounter.get()

    fun doRetry(task: DownloadTask) {
        val retryingTime = retriedTimesCounter.incrementAndGet()
        if (retryingTime > retryTimes) {
            throw RuntimeException("retry has exceeded limit")
        }
        task.enqueue(task.listener)
    }

    fun canRetry(): Boolean = retriedTimesCounter.get() < retryTimes
}
