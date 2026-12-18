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

package com.liulishuo.okdownload.kotlin

import android.net.Uri
import com.liulishuo.okdownload.DownloadListener
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.StatusUtil
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DownloadTaskFlowTest {

    private lateinit var task: DownloadTask
    private lateinit var original: DownloadListener
    private val info = mockk<BreakpointInfo>(relaxed = true)

    @Before
    fun setup() {
        try {
            OkDownload.setSingletonInstance(mockk(relaxed = true))
        } catch (ignore: IllegalArgumentException) {
        }
        mockkStatic(StatusUtil::class)
        every { StatusUtil.isSameTaskPendingOrRunning(any()) } returns true
        every { info.totalLength } returns 1000L
        every { info.totalOffset } returns 0L

        original = mockk(relaxed = true)
        task = DownloadTask.Builder("https://example.com/a", mockk<Uri>(relaxed = true)).build()
        task.enqueue(original)
    }

    @After
    fun tearDown() {
        unmockkStatic(StatusUtil::class)
    }

    /** Waits until a new progressFlow collector has installed its listener on [task]. */
    private suspend fun awaitNewListener(previous: DownloadListener?) {
        while (task.listener === previous) yield()
    }

    @Test
    fun `emits progress, keeps forwarding to the original listener and completes on taskEnd`() =
        runBlocking<Unit> {
            withTimeout(5_000) {
                val result = async { task.progressFlow().toList() }
                awaitNewListener(original)

                task.listener.taskStart(task)
                task.listener.downloadFromBreakpoint(task, info)
                task.listener.fetchProgress(task, 0, 200)
                task.listener.taskEnd(task, EndCause.COMPLETED, null)

                assertThat(result.await().map { it.currentOffset }).containsExactly(200L)
                verify { original.fetchProgress(task, 0, 200) }
                verify { original.taskEnd(task, EndCause.COMPLETED, null) }
                assertThat(task.listener).isSameAs(original)
            }
        }

    @Test
    fun `restores the original listener when collection is cancelled`() = runBlocking<Unit> {
        withTimeout(5_000) {
            val job = launch { task.progressFlow().collect { } }
            awaitNewListener(original)
            assertThat(task.listener).isNotSameAs(original)

            job.cancelAndJoin()
            assertThat(task.listener).isSameAs(original)
        }
    }

    @Test
    fun `two collectors both receive progress`() = runBlocking<Unit> {
        withTimeout(5_000) {
            val first = async { task.progressFlow().toList() }
            awaitNewListener(original)
            val firstTap = task.listener
            val second = async { task.progressFlow().toList() }
            awaitNewListener(firstTap)

            task.listener.taskStart(task)
            task.listener.downloadFromBreakpoint(task, info)
            task.listener.fetchProgress(task, 0, 300)
            task.listener.taskEnd(task, EndCause.COMPLETED, null)

            assertThat(first.await().map { it.currentOffset }).containsExactly(300L)
            assertThat(second.await().map { it.currentOffset }).containsExactly(300L)
            verify(exactly = 1) { original.fetchProgress(task, 0, 300) }
        }
    }

    @Test
    fun `completes immediately when the task is not running`() = runBlocking<Unit> {
        every { StatusUtil.isSameTaskPendingOrRunning(any()) } returns false
        withTimeout(5_000) {
            assertThat(task.progressFlow().toList()).isEmpty()
        }
        assertThat(task.listener).isSameAs(original)
    }
}
