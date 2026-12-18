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

import com.liulishuo.okdownload.core.cause.EndCause
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.doNothing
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
class DownloadSerialQueueTest {
    private lateinit var serialQueue: DownloadSerialQueue
    private lateinit var taskList: ArrayList<DownloadTask>

    @Mock
    private lateinit var listener: DownloadListener

    @Mock
    private lateinit var task1: DownloadTask

    @Mock
    private lateinit var task2: DownloadTask

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        taskList = spy(ArrayList())
        serialQueue = spy(DownloadSerialQueue(listener, taskList))
    }

    @Test
    fun setListener() {
        assertThat(serialQueue.listenerBunch.contain(listener)).isTrue()

        val anotherListener: DownloadListener = mock()
        serialQueue.setListener(anotherListener)

        assertThat(serialQueue.listenerBunch.contain(listener)).isFalse()
        assertThat(serialQueue.listenerBunch.contain(anotherListener)).isTrue()
    }

    @Test
    fun enqueue() {
        doNothing().whenever(serialQueue).startNewLooper()
        // order
        whenever(task1.compareTo(task2)).thenReturn(-1)

        serialQueue.enqueue(task2)
        serialQueue.enqueue(task1)

        verify(taskList).add(eq(task1))
        verify(taskList).add(eq(task2))

        assertThat(taskList).containsExactly(task1, task2)
    }

    @Test
    fun enqueue_newLooper() {
        doNothing().whenever(serialQueue).startNewLooper()

        serialQueue.paused = true
        serialQueue.enqueue(task1)
        verify(serialQueue, never()).startNewLooper()

        serialQueue.looping = true
        serialQueue.enqueue(task1)
        verify(serialQueue, never()).startNewLooper()

        serialQueue.paused = false
        serialQueue.looping = false
        serialQueue.enqueue(task1)
        verify(serialQueue).startNewLooper()
        assertThat(serialQueue.looping).isTrue()
    }

    @Test
    fun pause() {
        serialQueue.pause()

        assertThat(serialQueue.paused).isTrue()
    }

    @Test
    fun pause_isRunning_cancel() {
        serialQueue.runningTask = task1

        serialQueue.pause()
        verify(task1).cancel()
        assertThat(taskList[0]).isEqualTo(task1)
    }

    @Test
    fun resume() {
        serialQueue.paused = true
        serialQueue.looping = false

        doNothing().whenever(serialQueue).startNewLooper()
        taskList.add(mock())

        serialQueue.resume()

        verify(serialQueue).startNewLooper()
        assertThat(serialQueue.paused).isFalse()
        assertThat(serialQueue.looping).isTrue()
    }

    @Test
    fun resume_notPaused() {
        serialQueue = spy(DownloadSerialQueue())
        serialQueue.paused = false

        serialQueue.resume()

        verify(serialQueue, never()).startNewLooper()
    }

    @Test
    fun resume_listNotEmpty_unpark() {
        doNothing().whenever(serialQueue).startNewLooper()
        serialQueue.paused = true
        taskList.add(task1)

        serialQueue.resume()

        verify(serialQueue).startNewLooper()
    }

    @Test
    fun getWorkingTaskId() {
        assertThat(serialQueue.workingTaskId).isEqualTo(DownloadSerialQueue.ID_INVALID)

        whenever(task1.id).thenReturn(1)
        serialQueue.runningTask = task1

        assertThat(serialQueue.workingTaskId).isEqualTo(1)
    }

    @Test
    fun getWaitingTaskCount() {
        assertThat(serialQueue.waitingTaskCount).isZero()

        taskList.add(task1)
        assertThat(serialQueue.waitingTaskCount).isEqualTo(1)
    }

    @Test
    fun shutdown() {
        taskList.add(task1)
        serialQueue.runningTask = task2

        val tasks = serialQueue.shutdown()

        verify(task2).cancel()
        assertThat(serialQueue.shutedDown).isTrue()
        assertThat(tasks).containsExactly(task1)
    }

    @Test
    fun run() {
        // empty
        serialQueue.looping = true
        serialQueue.run()
        assertThat(serialQueue.looping).isFalse()

        // non empty but paused
        serialQueue.looping = true
        taskList.add(task1)
        taskList.add(task2)
        serialQueue.paused = true

        serialQueue.run()
        verify(task1, never()).execute(any())
        verify(task2, never()).execute(any())
        verify(taskList, never()).removeAt(any())
        assertThat(serialQueue.looping).isFalse()

        // non empty and non paused
        serialQueue.looping = true
        serialQueue.paused = false

        serialQueue.run()
        verify(task1).execute(any())
        verify(task2).execute(any())
        verify(taskList, times(2)).removeAt(eq(0))
        assertThat(serialQueue.looping).isFalse()
    }

    @Test
    fun taskStart() {
        serialQueue.taskStart(task1)
        assertThat(serialQueue.runningTask).isEqualTo(task1)
    }

    @Test
    fun taskEnd() {
        serialQueue.runningTask = task1
        serialQueue.taskEnd(task1, EndCause.COMPLETED, null)
        assertThat(serialQueue.runningTask).isNull()
    }
}
