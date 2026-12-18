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

import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Test
import org.mockito.kotlin.mock

class FileDownloadMonitorTest {

    @After
    fun tearDown() {
        FileDownloadMonitor.releaseGlobalMonitor()
    }

    @Test
    fun monitor_notSet_null() {
        // upstream #468: used to throw NullPointerException
        FileDownloadMonitor.releaseGlobalMonitor()

        assertThat(FileDownloadMonitor.isValid).isFalse()
        assertThat(FileDownloadMonitor.monitor).isNull()
    }

    @Test
    fun monitor_set() {
        val monitor = mock<FileDownloadMonitor.IMonitor>()
        FileDownloadMonitor.setGlobalMonitor(monitor)

        assertThat(FileDownloadMonitor.isValid).isTrue()
        assertThat(FileDownloadMonitor.monitor).isSameAs(monitor)

        FileDownloadMonitor.releaseGlobalMonitor()
        assertThat(FileDownloadMonitor.monitor).isNull()
    }
}
