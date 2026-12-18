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

import com.liulishuo.okdownload.DownloadListener
import com.liulishuo.okdownload.DownloadTask
import org.assertj.core.api.Assertions.assertThat
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class RetryAssistTest {

    private lateinit var retryAssist: RetryAssist
    private val retryTimes = 2

    @Before
    fun setup() {
        retryAssist = RetryAssist(2)
    }

    @Test
    fun constructor() {
        assertThat(retryAssist.retryTimes).isEqualTo(retryTimes)
        assertThat(retryAssist.retriedTimes).isEqualTo(0)
    }

    @Test
    fun doRetry() {
        val task: DownloadTask = mock()

        // the mocked task has no listener, so it is re-enqueued with `null`; Kotlin can't pass
        // `null` to the non-null `enqueue(DownloadListener)`, hence the captor.
        retryAssist.doRetry(task)
        argumentCaptor<DownloadListener>().apply {
            verify(task).enqueue(capture())
            assertThat(allValues).hasSize(1).containsOnlyNulls()
        }

        retryAssist.doRetry(task)
        argumentCaptor<DownloadListener>().apply {
            verify(task, times(2)).enqueue(capture())
            assertThat(allValues).hasSize(2).containsOnlyNulls()
        }
    }

    @Test
    fun doRetry_error() {
        val task: DownloadTask = mock()
        retryAssist.doRetry(task)
        retryAssist.doRetry(task)
        // will throw error
        assertThrows(RuntimeException::class.java) { retryAssist.doRetry(task) }
    }

    @Test
    fun canRetry() {
        retryAssist.retriedTimesCounter.set(0)
        assertThat(retryAssist.canRetry()).isTrue()
        retryAssist.retriedTimesCounter.set(1)
        assertThat(retryAssist.canRetry()).isTrue()
        retryAssist.retriedTimesCounter.set(2)
        assertThat(retryAssist.canRetry()).isFalse()
    }
}
