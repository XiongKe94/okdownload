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


package com.liulishuo.okdownload.core.file

import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.TestUtils.mockOkDownload
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.io.File
import java.io.IOException

class ProcessFileStrategyTest {
    private lateinit var strategy: ProcessFileStrategy

    @Mock
    private lateinit var task: DownloadTask

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
        strategy = ProcessFileStrategy()
    }

    @Test
    fun discardProcess() {
        val existFile = File("./exist-path")
        existFile.createNewFile()

        whenever(task.file).thenReturn(existFile)

        strategy.discardProcess(task)

        assertThat(existFile.exists()).isFalse()
    }

    @Test(expected = IOException::class)
    fun discardProcess_deleteFailed() {
        val file: File = mock()
        whenever(task.file).thenReturn(file)
        whenever(file.exists()).thenReturn(true)
        whenever(file.delete()).thenReturn(false)

        strategy.discardProcess(task)
    }

    @Test
    fun isPreAllocateLength() {
        mockOkDownload()

        // no pre-allocate set on task.
        whenever(task.setPreAllocateLength).thenReturn(null)

        val factory = OkDownload.with().outputStreamFactory
        whenever(factory.supportSeek()).thenReturn(false)

        assertThat(strategy.isPreAllocateLength(task)).isFalse()
        whenever(factory.supportSeek()).thenReturn(true)

        assertThat(strategy.isPreAllocateLength(task)).isTrue()

        // pre-allocate set on task.
        whenever(task.setPreAllocateLength).thenReturn(false)
        assertThat(strategy.isPreAllocateLength(task)).isFalse()

        whenever(task.setPreAllocateLength).thenReturn(true)
        assertThat(strategy.isPreAllocateLength(task)).isTrue()

        // pre-allocate set on task is true but can't support seek.
        whenever(factory.supportSeek()).thenReturn(false)
        assertThat(strategy.isPreAllocateLength(task)).isFalse()
    }
}
