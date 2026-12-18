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
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.cause.ResumeFailedCause
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations

class DownloadListener2Test {

    private val listener2: DownloadListener2 = object : DownloadListener2() {
        override fun taskStart(task: DownloadTask) {}

        override fun taskEnd(task: DownloadTask, cause: EndCause, realCause: Exception?) {}
    }

    @Mock
    private lateinit var task: DownloadTask

    @Mock
    private lateinit var info: BreakpointInfo

    @Mock
    private lateinit var cause: ResumeFailedCause

    @Mock
    private lateinit var headerFields: Map<String, List<String>>

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
    }

    @Test
    fun connectTrialStart() {
        listener2.connectTrialStart(task, headerFields)
    }

    @Test
    fun connectTrialEnd() {
        listener2.connectTrialEnd(task, 200, headerFields)
    }

    @Test
    fun downloadFromBeginning() {
        listener2.downloadFromBeginning(task, info, cause)
    }

    @Test
    fun downloadFromBreakpoint() {
        listener2.downloadFromBreakpoint(task, info)
    }

    @Test
    fun connectStart() {
        listener2.connectStart(task, 1, headerFields)
    }

    @Test
    fun connectEnd() {
        listener2.connectEnd(task, 1, 200, headerFields)
    }

    @Test
    fun fetchStart() {
        listener2.fetchStart(task, 1, 2)
    }

    @Test
    fun fetchProgress() {
        listener2.fetchProgress(task, 1, 2)
    }

    @Test
    fun fetchEnd() {
        listener2.fetchEnd(task, 1, 2)
    }
}
