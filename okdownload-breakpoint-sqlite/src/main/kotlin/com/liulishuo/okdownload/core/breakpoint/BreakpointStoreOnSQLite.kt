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

import android.content.Context
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.cause.EndCause
import java.io.IOException

/**
 * The [DownloadStore] backed by a Room database. OkDownload core instantiates it reflectively
 * through the `(Context)` constructor and then calls [createRemitSelf].
 */
open class BreakpointStoreOnSQLite internal constructor(
    internal val helper: BreakpointSQLiteHelper,
    internal val onCache: BreakpointStoreOnCache,
) : DownloadStore {

    constructor(context: Context) : this(BreakpointSQLiteHelper(context.applicationContext))

    private constructor(helper: BreakpointSQLiteHelper) : this(
        helper,
        BreakpointStoreOnCache(
            helper.loadToCache(),
            helper.loadDirtyFileList().toMutableList(),
            helper.loadResponseFilenameToMap(),
        ),
    )

    override fun get(id: Int): BreakpointInfo? = onCache[id]

    @Throws(IOException::class)
    override fun createAndInsert(task: DownloadTask): BreakpointInfo {
        val info = onCache.createAndInsert(task)
        helper.insert(info)
        return info
    }

    override fun onTaskStart(id: Int) {
        onCache.onTaskStart(id)
    }

    @Throws(IOException::class)
    override fun onSyncToFilesystemSuccess(info: BreakpointInfo, blockIndex: Int, increaseLength: Long) {
        onCache.onSyncToFilesystemSuccess(info, blockIndex, increaseLength)
        val newCurrentOffset = info.getBlock(blockIndex).currentOffset
        helper.updateBlockIncrease(info, blockIndex, newCurrentOffset)
    }

    @Throws(IOException::class)
    override fun update(breakpointInfo: BreakpointInfo): Boolean {
        val result = onCache.update(breakpointInfo)
        helper.updateInfo(breakpointInfo)
        val filename = breakpointInfo.filename
        Util.d(TAG, "update $breakpointInfo")
        if (breakpointInfo.isTaskOnlyProvidedParentPath && filename != null) {
            helper.updateFilename(breakpointInfo.url, filename)
        }
        return result
    }

    override fun onTaskEnd(id: Int, cause: EndCause, exception: Exception?) {
        onCache.onTaskEnd(id, cause, exception)
        if (cause == EndCause.COMPLETED) {
            removeInfoQuietly(id)
        }
    }

    override fun getAfterCompleted(id: Int): BreakpointInfo? = null

    /**
     * @throws com.liulishuo.okdownload.core.exception.SQLiteException if the dirty mark can't be
     * persisted; it's thrown on the download chain where an [IOException] fails the task.
     */
    @Throws(IOException::class)
    override fun markFileDirty(id: Int): Boolean {
        if (onCache.markFileDirty(id)) {
            helper.markFileDirty(id)
            return true
        }
        return false
    }

    override fun markFileClear(id: Int): Boolean {
        if (onCache.markFileClear(id)) {
            // best effort: called once the task has completed, nobody up the stack handles an
            // IOException here. A stale dirty mark only makes the next run download again.
            try {
                helper.markFileClear(id)
            } catch (e: IOException) {
                Util.w(TAG, "mark file clear $id to database failed: $e")
            }
            return true
        }
        return false
    }

    override fun remove(id: Int) {
        onCache.remove(id)
        removeInfoQuietly(id)
    }

    // Cleanup paths (task end, remove) aren't allowed to throw IOException, so a database failure
    // is only logged; the stale row is overwritten by the next insert of the same id.
    private fun removeInfoQuietly(id: Int) {
        try {
            helper.removeInfo(id)
        } catch (e: IOException) {
            Util.w(TAG, "remove info $id from database failed: $e")
        }
    }

    override fun findOrCreateId(task: DownloadTask): Int = onCache.findOrCreateId(task)

    override fun findAnotherInfoFromCompare(task: DownloadTask, ignored: BreakpointInfo): BreakpointInfo? =
        onCache.findAnotherInfoFromCompare(task, ignored)

    override val isOnlyMemoryCache: Boolean
        get() = false

    override fun isFileDirty(id: Int): Boolean = onCache.isFileDirty(id)

    override fun getResponseFilename(url: String): String? = onCache.getResponseFilename(url)

    /** Closes the underlying database. */
    fun close() {
        helper.close()
    }

    /** Wraps this store with a [RemitStoreOnSQLite], which defers writes to the database. */
    open fun createRemitSelf(): DownloadStore = RemitStoreOnSQLite(this)

    private companion object {
        const val TAG = "BreakpointStoreOnSQLite"
    }
}
