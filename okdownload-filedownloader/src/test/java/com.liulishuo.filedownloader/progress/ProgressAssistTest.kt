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

import com.liulishuo.filedownloader.CompatListenerAssist
import com.liulishuo.filedownloader.DownloadTaskAdapter
import com.liulishuo.filedownloader.FileDownloader
import com.liulishuo.okdownload.SpeedCalculator
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class ProgressAssistTest {

    @Test
    fun calculateCallbackMinIntervalBytes_noCallback() {
        val progressAssist = ProgressAssist(0, SpeedCalculator())

        progressAssist.calculateCallbackMinIntervalBytes(0)
        assertThat(progressAssist.callbackMinIntervalBytes)
            .isEqualTo(ProgressAssist.NO_ANY_PROGRESS_CALLBACK.toLong())

        progressAssist.calculateCallbackMinIntervalBytes(100)
        assertThat(progressAssist.callbackMinIntervalBytes)
            .isEqualTo(ProgressAssist.NO_ANY_PROGRESS_CALLBACK.toLong())
    }

    @Test
    fun calculateCallbackMinIntervalBytes_minIntervalBytes() {
        val progressAssist = ProgressAssist(10, SpeedCalculator())

        progressAssist.calculateCallbackMinIntervalBytes(-1)
        assertThat(progressAssist.callbackMinIntervalBytes)
            .isEqualTo(ProgressAssist.CALLBACK_SAFE_MIN_INTERVAL_BYTES.toLong())

        progressAssist.calculateCallbackMinIntervalBytes(1)
        assertThat(progressAssist.callbackMinIntervalBytes)
            .isEqualTo(ProgressAssist.CALLBACK_SAFE_MIN_INTERVAL_BYTES.toLong())
    }

    @Test
    fun calculateCallbackMinIntervalBytes() {
        val progressAssist = ProgressAssist(5, SpeedCalculator())

        progressAssist.calculateCallbackMinIntervalBytes(100)

        assertThat(progressAssist.callbackMinIntervalBytes).isEqualTo(20L)
    }

    @Test
    fun canCallbackProgress() {
        val progressAssist = ProgressAssist(5, SpeedCalculator())
        progressAssist.callbackMinIntervalBytes = ProgressAssist.NO_ANY_PROGRESS_CALLBACK.toLong()

        assertThat(progressAssist.canCallbackProgress(Long.MAX_VALUE)).isEqualTo(false)
        assertThat(progressAssist.incrementBytes.get()).isEqualTo(0L)

        progressAssist.callbackMinIntervalBytes = 10

        assertThat(progressAssist.canCallbackProgress(5)).isEqualTo(false)
        assertThat(progressAssist.incrementBytes.get()).isEqualTo(5L)
        assertThat(progressAssist.canCallbackProgress(5)).isEqualTo(true)
        assertThat(progressAssist.incrementBytes.get()).isEqualTo(0L)
        assertThat(progressAssist.canCallbackProgress(12)).isEqualTo(true)
        assertThat(progressAssist.incrementBytes.get()).isEqualTo(2L)
    }

    @Test
    fun onProgress() {
        val progressAssist = ProgressAssist(5, SpeedCalculator())
        progressAssist.calculateCallbackMinIntervalBytes(100)

        assertThat(progressAssist.callbackMinIntervalBytes).isEqualTo(20L)

        val mockTask = spy(FileDownloader.impl.create("url"))
        val callback: CompatListenerAssist.CompatListenerAssistCallback = mock()
        doReturn(100L).whenever(mockTask).totalBytesInLong

        repeat(100) {
            progressAssist.onProgress(mockTask, 1, callback)
        }

        verify(callback, times(5)).progress(eq(mockTask), anyLong(), eq(100L))
        assertThat(progressAssist.sofarBytes).isEqualTo(100L)
    }

    @Test
    fun onProgress_noAnyProgress() {
        val mockSpeedCalculator: SpeedCalculator = mock()
        val progressAssist = ProgressAssist(-1, mockSpeedCalculator)
        progressAssist.calculateCallbackMinIntervalBytes(100)

        assertThat(progressAssist.callbackMinIntervalBytes)
            .isEqualTo(ProgressAssist.NO_ANY_PROGRESS_CALLBACK.toLong())

        val mockTask = spy(FileDownloader.impl.create("url"))
        val callback: CompatListenerAssist.CompatListenerAssistCallback = mock()
        doReturn(100L).whenever(mockTask).totalBytesInLong

        repeat(100) {
            progressAssist.onProgress(mockTask, 1, callback)
        }

        verify(mockSpeedCalculator, times(100)).downloading(1)
        verify(callback, never()).progress(any<DownloadTaskAdapter>(), anyLong(), anyLong())
        assertThat(progressAssist.sofarBytes).isEqualTo(100L)
    }

    @Test
    fun clearProgress() {
        val progressAssist = ProgressAssist(5, SpeedCalculator())
        progressAssist.incrementBytes.set(100)
        progressAssist.sofarBytesCounter.set(100)

        progressAssist.clearProgress()

        assertThat(progressAssist.incrementBytes.get()).isEqualTo(0L)
        assertThat(progressAssist.sofarBytesCounter.get()).isEqualTo(0L)
    }

    @Test
    fun initSofarBytes() {
        val progressAssist = ProgressAssist(5, SpeedCalculator())
        progressAssist.initSofarBytes(100)
        assertThat(progressAssist.sofarBytesCounter.get()).isEqualTo(100L)
    }
}
