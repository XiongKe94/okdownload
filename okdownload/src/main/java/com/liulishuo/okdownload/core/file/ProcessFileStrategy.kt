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
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.breakpoint.DownloadStore
import java.io.IOException

open class ProcessFileStrategy {
    val fileLock: FileLock = FileLock()

    open fun createProcessStream(
        task: DownloadTask,
        info: BreakpointInfo,
        store: DownloadStore
    ): MultiPointOutputStream = MultiPointOutputStream(task, info, store)

    open fun completeProcessStream(
        processOutputStream: MultiPointOutputStream,
        task: DownloadTask
    ) {
    }

    @Throws(IOException::class)
    open fun discardProcess(task: DownloadTask) {
        // Remove target file.
        // Do nothing, because the filename hasn't found yet.
        val file = task.file ?: return

        if (file.exists() && !file.delete()) {
            throw IOException("Delete file failed!")
        }
    }

    open fun isPreAllocateLength(task: DownloadTask): Boolean {
        // if support seek, enable pre-allocate length.
        val supportSeek = OkDownload.with().outputStreamFactory.supportSeek()
        if (!supportSeek) return false

        return task.setPreAllocateLength ?: true
    }
}
