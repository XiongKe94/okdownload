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


package com.liulishuo.okdownload.core.listener

import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.cause.ResumeFailedCause
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.eq
import org.mockito.kotlin.spy
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class DownloadListener3Test {

    // Kotlin `protected` members are not visible from the same package (unlike Java), so the
    // abstract hooks are widened to public here to be able to verify them on the spy.
    open class TestDownloadListener3 : DownloadListener3() {
        public override fun started(task: DownloadTask) {}

        override fun retry(task: DownloadTask, cause: ResumeFailedCause) {}

        override fun connected(
            task: DownloadTask, blockCount: Int, currentOffset: Long,
            totalLength: Long
        ) {
        }

        override fun progress(task: DownloadTask, currentOffset: Long, totalLength: Long) {}

        public override fun completed(task: DownloadTask) {}

        public override fun canceled(task: DownloadTask) {}

        public override fun error(task: DownloadTask, e: Exception) {}

        public override fun warn(task: DownloadTask) {}
    }

    private lateinit var listener3: TestDownloadListener3

    @Mock
    private lateinit var task: DownloadTask

    @Mock
    private lateinit var realCause: Exception

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        listener3 = spy(TestDownloadListener3())
        // if here isn't set manually there is a different instance on callback, it's very odd.
        listener3.assist.setCallback(listener3)
    }

    @Test
    fun end() {
        listener3.taskStart(task)
        verify(listener3).started(eq(task))

        listener3.taskEnd(task, EndCause.COMPLETED, realCause)
        verify(listener3).completed(eq(task))

        listener3.taskEnd(task, EndCause.CANCELED, realCause)
        verify(listener3).canceled(eq(task))

        listener3.taskEnd(task, EndCause.ERROR, realCause)
        verify(listener3).error(eq(task), eq(realCause))

        listener3.taskEnd(task, EndCause.PRE_ALLOCATE_FAILED, realCause)
        verify(listener3, times(2)).error(eq(task), eq(realCause))

        listener3.taskEnd(task, EndCause.FILE_BUSY, realCause)
        verify(listener3).warn(eq(task))

        listener3.taskEnd(task, EndCause.SAME_TASK_BUSY, realCause)
        verify(listener3, times(2)).warn(eq(task))
    }
}
