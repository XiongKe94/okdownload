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

package com.liulishuo.okdownload.core.breakpoint

import com.liulishuo.okdownload.core.cause.EndCause
import java.io.IOException

interface DownloadStore : BreakpointStore {

    @Throws(IOException::class)
    fun onSyncToFilesystemSuccess(info: BreakpointInfo, blockIndex: Int, increaseLength: Long)

    fun onTaskStart(id: Int)

    fun onTaskEnd(id: Int, cause: EndCause, exception: Exception?)

    /**
     * Get the breakpoint info after the `id` task has been completed, this function is just
     * for ignore real operation and just return `null` directly since on some logic model we
     * already delete info from store after task has been completed to enhance performance.
     */
    fun getAfterCompleted(id: Int): BreakpointInfo?

    /**
     * Mark the file relate to the `id` is dirty state.
     *
     * @param id the task id
     */
    fun markFileDirty(id: Int): Boolean

    /**
     * Mark the file relate to the `id` is clear state.
     *
     * Normally, which means the task is completed download.
     *
     * @param id the task id
     */
    fun markFileClear(id: Int): Boolean
}
