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

package com.liulishuo.filedownloader

import android.os.Handler
import com.liulishuo.filedownloader.exception.FileDownloadNetworkPolicyException
import com.liulishuo.filedownloader.exception.FileDownloadOutOfSpaceException
import com.liulishuo.filedownloader.exception.FileDownloadSecurityException
import com.liulishuo.filedownloader.progress.ProgressAssist
import com.liulishuo.filedownloader.retry.RetryAssist
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.SpeedCalculator
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.exception.DownloadSecurityException
import com.liulishuo.okdownload.core.exception.NetworkPolicyException
import com.liulishuo.okdownload.core.exception.PreAllocateException
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.ArgumentMatchers.anyBoolean
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.doThrow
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
class CompatListenerAssistTest {

    @Mock
    private lateinit var callback: CompatListenerAssist.CompatListenerAssistCallback

    @Mock
    private lateinit var uiHander: Handler
    private lateinit var compatListenerAssist: CompatListenerAssist

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        compatListenerAssist = spy(CompatListenerAssist(callback, uiHander))
    }

    @After
    fun tearDown() {
        FileDownloadList.setSingleton(null)
    }

    @Test
    fun taskStart() {
        val mockDownloadTask: DownloadTask = mock()
        val mockTaskAdapter: DownloadTaskAdapter = mock()
        whenever(mockDownloadTask.getTag(DownloadTaskAdapter.KEY_TASK_ADAPTER)).thenReturn(null)

        compatListenerAssist.taskStart(mockDownloadTask)
        verify(callback, never()).pending(any<DownloadTaskAdapter>(), anyLong(), anyLong())
        verify(callback, never()).started(any<DownloadTaskAdapter>())

        whenever(mockDownloadTask.getTag(DownloadTaskAdapter.KEY_TASK_ADAPTER))
            .thenReturn(mockTaskAdapter)
        whenever(mockTaskAdapter.soFarBytesInLong).thenReturn(1L)
        whenever(mockTaskAdapter.totalBytesInLong).thenReturn(2L)

        compatListenerAssist.taskStart(mockDownloadTask)

        verify(callback).pending(mockTaskAdapter, 1L, 2L)
        verify(callback).started(mockTaskAdapter)
    }

    @Test
    fun connectStart() {
        val mockTask: DownloadTask = mock()
        val mockTaskAdapter: DownloadTaskAdapter = mock()
        val mockProgressAssist: ProgressAssist = mock()
        whenever(mockTask.getTag(DownloadTaskAdapter.KEY_TASK_ADAPTER)).thenReturn(null)
        whenever(mockTaskAdapter.progressAssist).thenReturn(mockProgressAssist)

        assertThat(compatListenerAssist.taskConnected.get()).isFalse()

        compatListenerAssist.connectStart(mockTask)
        assertThat(compatListenerAssist.taskConnected.get()).isTrue()
        verify(mockTaskAdapter, never()).soFarBytesInLong
        verify(mockTaskAdapter, never()).totalBytesInLong
        verify(mockTaskAdapter, never()).progressAssist
        verify(callback, never()).connected(
            any<DownloadTaskAdapter>(), anyOrNull(), anyBoolean(), anyLong(), anyLong()
        )

        compatListenerAssist.taskConnected.set(false)
        whenever(mockTask.getTag(DownloadTaskAdapter.KEY_TASK_ADAPTER)).thenReturn(mockTaskAdapter)
        whenever(mockTaskAdapter.soFarBytesInLong).thenReturn(1L)
        whenever(mockTaskAdapter.totalBytesInLong).thenReturn(2L)

        compatListenerAssist.connectStart(mockTask)

        verify(callback).connected(
            mockTaskAdapter,
            compatListenerAssist.etag,
            compatListenerAssist.isResumable,
            1L,
            2L
        )
        verify(mockProgressAssist).calculateCallbackMinIntervalBytes(2L)
        verify(mockProgressAssist).initSofarBytes(1L)
    }

    @Test
    fun fetchProgress() {
        val mockTask: DownloadTask = mock()
        val mockTaskAdapter: DownloadTaskAdapter = mock()
        val mockProgressAssist: ProgressAssist = mock()
        whenever(mockTask.getTag(DownloadTaskAdapter.KEY_TASK_ADAPTER)).thenReturn(null)
        whenever(mockTaskAdapter.progressAssist).thenReturn(mockProgressAssist)

        compatListenerAssist.fetchProgress(mockTask, 5)
        verify(mockTaskAdapter, never()).progressAssist
        verify(mockProgressAssist, never()).onProgress(mockTaskAdapter, 5, callback)

        whenever(mockTask.getTag(DownloadTaskAdapter.KEY_TASK_ADAPTER)).thenReturn(mockTaskAdapter)

        compatListenerAssist.fetchProgress(mockTask, 5)
        verify(mockProgressAssist).onProgress(mockTaskAdapter, 5, callback)
    }

    @Test
    fun taskEnd_doNothing() {
        val mockTask: DownloadTask = mock()
        whenever(mockTask.getTag(DownloadTaskAdapter.KEY_TASK_ADAPTER)).thenReturn(null)

        compatListenerAssist.taskEnd(mockTask, EndCause.CANCELED, null)
        verify(compatListenerAssist, never())
            .handleError(any<DownloadTaskAdapter>(), anyOrNull())
        verify(compatListenerAssist, never())
            .handleCanceled(any<DownloadTaskAdapter>())
        verify(compatListenerAssist, never())
            .handleWarn(any<DownloadTaskAdapter>(), anyOrNull(), anyOrNull())
        verify(compatListenerAssist, never())
            .handleComplete(any<DownloadTaskAdapter>())
        verify(compatListenerAssist, never()).onTaskFinish(any<DownloadTaskAdapter>())
    }

    @Test
    fun taskEnd_handleError() {
        val mockTask: DownloadTask = mock()
        val mockTaskAdapter: DownloadTaskAdapter = mock()
        val mockProgressAssist: ProgressAssist = mock()
        whenever(mockTask.getTag(DownloadTaskAdapter.KEY_TASK_ADAPTER)).thenReturn(mockTaskAdapter)
        whenever(mockTaskAdapter.progressAssist).thenReturn(mockProgressAssist)
        doNothing().whenever(compatListenerAssist).handleError(mockTaskAdapter, null)
        doNothing().whenever(compatListenerAssist).onTaskFinish(mockTaskAdapter)

        compatListenerAssist.taskEnd(mockTask, EndCause.PRE_ALLOCATE_FAILED, null)
        compatListenerAssist.taskEnd(mockTask, EndCause.ERROR, null)

        verify(compatListenerAssist, times(2)).handleError(mockTaskAdapter, null)
        verify(compatListenerAssist, times(2)).onTaskFinish(mockTaskAdapter)
        verify(mockProgressAssist, times(2)).clearProgress()
    }

    @Test
    fun taskEnd_handleCanceled() {
        val mockTask: DownloadTask = mock()
        val mockTaskAdapter: DownloadTaskAdapter = mock()
        val mockProgressAssist: ProgressAssist = mock()
        whenever(mockTask.getTag(DownloadTaskAdapter.KEY_TASK_ADAPTER)).thenReturn(mockTaskAdapter)
        whenever(mockTaskAdapter.progressAssist).thenReturn(mockProgressAssist)
        doNothing().whenever(compatListenerAssist).handleCanceled(mockTaskAdapter)
        doNothing().whenever(compatListenerAssist).onTaskFinish(mockTaskAdapter)

        compatListenerAssist.taskEnd(mockTask, EndCause.CANCELED, null)

        verify(compatListenerAssist).handleCanceled(mockTaskAdapter)
        verify(compatListenerAssist).onTaskFinish(mockTaskAdapter)
        verify(mockProgressAssist).clearProgress()
    }

    @Test
    fun taskEnd_handleWarn() {
        val mockTask: DownloadTask = mock()
        val mockTaskAdapter: DownloadTaskAdapter = mock()
        val mockSpeedCalculator: SpeedCalculator = mock()
        val mockProgressAssist = spy(ProgressAssist(-1, mockSpeedCalculator))
        whenever(mockTask.getTag(DownloadTaskAdapter.KEY_TASK_ADAPTER)).thenReturn(mockTaskAdapter)
        whenever(mockTaskAdapter.progressAssist).thenReturn(mockProgressAssist)
        doNothing().whenever(compatListenerAssist).handleWarn(
            any<DownloadTaskAdapter>(), anyOrNull(), anyOrNull()
        )
        doNothing().whenever(compatListenerAssist).onTaskFinish(mockTaskAdapter)

        compatListenerAssist.taskEnd(mockTask, EndCause.FILE_BUSY, null)
        compatListenerAssist.taskEnd(mockTask, EndCause.SAME_TASK_BUSY, null)

        verify(compatListenerAssist).handleWarn(mockTaskAdapter, EndCause.FILE_BUSY, null)
        verify(compatListenerAssist).handleWarn(mockTaskAdapter, EndCause.SAME_TASK_BUSY, null)
        verify(compatListenerAssist, times(2)).onTaskFinish(mockTaskAdapter)
        verify(mockProgressAssist, times(2)).clearProgress()
        verify(mockSpeedCalculator, times(2)).flush()
    }

    @Test
    fun taskEnd_handleComplete() {
        val mockTask: DownloadTask = mock()
        val mockTaskAdapter: DownloadTaskAdapter = mock()
        val mockProgressAssist: ProgressAssist = mock()
        whenever(mockTask.getTag(DownloadTaskAdapter.KEY_TASK_ADAPTER)).thenReturn(mockTaskAdapter)
        whenever(mockTaskAdapter.progressAssist).thenReturn(mockProgressAssist)
        doNothing().whenever(compatListenerAssist).handleComplete(mockTaskAdapter)
        doNothing().whenever(compatListenerAssist).onTaskFinish(mockTaskAdapter)

        compatListenerAssist.taskEnd(mockTask, EndCause.COMPLETED, null)

        verify(compatListenerAssist).handleComplete(mockTaskAdapter)
        verify(compatListenerAssist).onTaskFinish(mockTaskAdapter)
        verify(mockProgressAssist).clearProgress()
    }

    @Test
    fun handleCanceled() {
        val mockTaskAdapter: DownloadTaskAdapter = mock()
        val mockProgressAssist: ProgressAssist = mock()
        whenever(mockTaskAdapter.progressAssist).thenReturn(mockProgressAssist)
        whenever(mockProgressAssist.sofarBytes).thenReturn(1L)
        whenever(mockTaskAdapter.totalBytesInLong).thenReturn(2L)

        compatListenerAssist.handleCanceled(mockTaskAdapter)
        verify(callback).paused(mockTaskAdapter, 1L, 2L)
    }

    @Test
    fun handleWarn() {
        val mockTaskAdapter: DownloadTaskAdapter = mock()
        compatListenerAssist.handleWarn(mockTaskAdapter, null, null)

        verify(callback).warn(mockTaskAdapter)
    }

    @Test
    fun handleError_interceptByRetry() {
        val mockTaskAdapter: DownloadTaskAdapter = mock()
        val mockProgressAssist: ProgressAssist = mock()
        val mockRetryAssist: RetryAssist = mock()
        val mockTask: DownloadTask = mock()
        whenever(mockTaskAdapter.downloadTask).thenReturn(mockTask)
        whenever(mockTaskAdapter.progressAssist).thenReturn(mockProgressAssist)
        whenever(mockTaskAdapter.retryAssist).thenReturn(mockRetryAssist)
        whenever(mockProgressAssist.sofarBytes).thenReturn(1L)
        whenever(mockRetryAssist.canRetry()).thenReturn(true)
        whenever(mockRetryAssist.retriedTimes).thenReturn(1)

        compatListenerAssist.handleError(mockTaskAdapter, null)
        verify(callback).retry(mockTaskAdapter, null, 2, 1L)
        verify(mockRetryAssist).doRetry(mockTask)
        verify(callback, never()).error(any<DownloadTaskAdapter>(), any<Throwable>())
    }

    @Test
    fun handleError_withNetWorkPolicyException() {
        val mockTaskAdapter: DownloadTaskAdapter = mock()
        whenever(mockTaskAdapter.retryAssist).thenReturn(null)
        val netWorkPolicyException: Exception = mock<NetworkPolicyException>()

        compatListenerAssist.handleError(mockTaskAdapter, netWorkPolicyException)
        verify(callback, never()).retry(
            any<DownloadTaskAdapter>(), anyOrNull(), anyInt(), anyLong()
        )
        verify(callback).error(
            any<DownloadTaskAdapter>(), any<FileDownloadNetworkPolicyException>()
        )
    }

    @Test
    fun handleError_withPreAllocateException() {
        val mockTaskAdapter: DownloadTaskAdapter = mock()
        val mockProgressAssist: ProgressAssist = mock()
        whenever(mockTaskAdapter.progressAssist).thenReturn(mockProgressAssist)
        whenever(mockTaskAdapter.retryAssist).thenReturn(null)
        whenever(mockProgressAssist.sofarBytes).thenReturn(1L)
        val mockException: Exception = mock<PreAllocateException>()

        compatListenerAssist.handleError(mockTaskAdapter, mockException)

        verify(callback, never()).retry(
            any<DownloadTaskAdapter>(), anyOrNull(), anyInt(), anyLong()
        )
        val throwableCaptor = argumentCaptor<Throwable>()
        val taskCaptor = argumentCaptor<DownloadTaskAdapter>()
        verify(callback).error(taskCaptor.capture(), throwableCaptor.capture())
        assertThat(taskCaptor.firstValue).isEqualTo(mockTaskAdapter)
        assertThat(throwableCaptor.firstValue)
            .isExactlyInstanceOf(FileDownloadOutOfSpaceException::class.java)
    }

    @Test
    fun handleError_withDownloadSecurityException() {
        val mockTaskAdapter: DownloadTaskAdapter = mock()
        val mockProgressAssist: ProgressAssist = mock()
        whenever(mockTaskAdapter.progressAssist).thenReturn(mockProgressAssist)
        whenever(mockTaskAdapter.retryAssist).thenReturn(null)
        whenever(mockProgressAssist.sofarBytes).thenReturn(1L)
        val mockException: Exception = mock<DownloadSecurityException>()

        compatListenerAssist.handleError(mockTaskAdapter, mockException)

        verify(callback, never()).retry(
            any<DownloadTaskAdapter>(), anyOrNull(), anyInt(), anyLong()
        )
        val throwableCaptor = argumentCaptor<Throwable>()
        val taskCaptor = argumentCaptor<DownloadTaskAdapter>()
        verify(callback).error(taskCaptor.capture(), throwableCaptor.capture())
        assertThat(taskCaptor.firstValue).isEqualTo(mockTaskAdapter)
        assertThat(throwableCaptor.firstValue)
            .isExactlyInstanceOf(FileDownloadSecurityException::class.java)
    }

    @Test
    fun handleError_withOtherException() {
        val mockTaskAdapter: DownloadTaskAdapter = mock()
        whenever(mockTaskAdapter.retryAssist).thenReturn(null)
        val exception: Exception = mock()

        compatListenerAssist.handleError(mockTaskAdapter, exception)
        verify(callback, never()).retry(
            any<DownloadTaskAdapter>(), anyOrNull(), anyInt(), anyLong()
        )
        verify(callback).error(any<DownloadTaskAdapter>(), any<Throwable>())
    }

    @Test
    fun onTaskFinish() {
        val fileDownloadList = spy(FileDownloadList())
        FileDownloadList.setSingleton(fileDownloadList)
        val mockFinishListener: BaseDownloadTask.FinishListener = mock()
        val finishListeners = listOf(mockFinishListener)
        val mockTaskAdapter: DownloadTaskAdapter = mock()
        whenever(mockTaskAdapter.finishListeners).thenReturn(finishListeners)

        compatListenerAssist.onTaskFinish(mockTaskAdapter)

        verify(mockFinishListener).over(mockTaskAdapter)
        verify(fileDownloadList).remove(mockTaskAdapter)
    }

    @Test
    fun handleComplete_syncCallback() {
        val mockTaskAdapter: DownloadTaskAdapter = mock()
        val mockTask: DownloadTask = mock()
        whenever(mockTaskAdapter.downloadTask).thenReturn(mockTask)
        whenever(mockTask.isAutoCallbackToUIThread).thenReturn(false)

        compatListenerAssist.taskConnected.set(true)
        compatListenerAssist.handleComplete(mockTaskAdapter)

        verify(callback).blockComplete(mockTaskAdapter)
        verify(callback).completed(mockTaskAdapter)
        assertThat(compatListenerAssist.isReuseOldFile).isFalse()
    }

    @Test
    fun handleComplete_syncCallback_error() {
        val mockTaskAdapter: DownloadTaskAdapter = mock()
        val mockTask: DownloadTask = mock()
        val mockException: Exception = mock()
        whenever(mockTaskAdapter.downloadTask).thenReturn(mockTask)
        whenever(mockTask.isAutoCallbackToUIThread).thenReturn(false)
        doNothing().whenever(compatListenerAssist)
            .handleError(any<DownloadTaskAdapter>(), any<Exception>())
        doThrow(mockException).whenever(callback).blockComplete(mockTaskAdapter)

        compatListenerAssist.taskConnected.set(false)
        compatListenerAssist.handleComplete(mockTaskAdapter)

        verify(callback, never()).completed(mockTaskAdapter)
        verify(compatListenerAssist).handleError(any<DownloadTaskAdapter>(), any<Exception>())
        assertThat(compatListenerAssist.isReuseOldFile).isTrue()
    }

    @Test
    fun handleBlockComplete() {
        val mockTaskAdapter: DownloadTaskAdapter = mock()
        doAnswer { invocation ->
            invocation.getArgument<Runnable>(0).run()
            true
        }.whenever(uiHander).post(any())

        compatListenerAssist.handleBlockComplete(mockTaskAdapter)

        verify(callback).blockComplete(mockTaskAdapter)
        verify(callback).completed(mockTaskAdapter)
    }

    @Test
    fun handleBlockComplete_error() {
        val mockTaskAdapter: DownloadTaskAdapter = mock()
        doAnswer { invocation ->
            invocation.getArgument<Runnable>(0).run()
            true
        }.whenever(uiHander).post(any())
        doThrow(mock<Exception>()).whenever(callback).blockComplete(mockTaskAdapter)
        doNothing().whenever(compatListenerAssist)
            .handleError(any<DownloadTaskAdapter>(), any<Exception>())

        compatListenerAssist.handleBlockComplete(mockTaskAdapter)

        verify(compatListenerAssist)
            .handleError(any<DownloadTaskAdapter>(), any<Exception>())
        verify(callback, never()).completed(mockTaskAdapter)
    }
}
