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

package com.liulishuo.okdownload.core.breakpoint

import com.liulishuo.okdownload.DownloadTask
import java.io.IOException

interface BreakpointStore {

    operator fun get(id: Int): BreakpointInfo?

    @Throws(IOException::class)
    fun createAndInsert(task: DownloadTask): BreakpointInfo

    fun findOrCreateId(task: DownloadTask): Int

    @Throws(IOException::class)
    fun update(breakpointInfo: BreakpointInfo): Boolean

    fun remove(id: Int)

    fun getResponseFilename(url: String): String?

    fun findAnotherInfoFromCompare(task: DownloadTask, ignored: BreakpointInfo): BreakpointInfo?

    /**
     * Whether only store breakpoint on memory cache.
     *
     * `true` if breakpoint on this store is only store on the memory cache.
     */
    val isOnlyMemoryCache: Boolean

    /**
     * Whether the file relate to the task id `id` is dirty, which means the file isn't
     * complete download yet.
     *
     * @param id the task id.
     * @return `true` the file relate to `id` is dirty
     */
    fun isFileDirty(id: Int): Boolean
}
