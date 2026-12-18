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
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.cause.EndCause
import java.io.IOException

/**
 * A [DownloadStore] that keeps the breakpoint of a running task in memory and only hands it over
 * to the database after [RemitSyncToDBHelper.delayMillis], see [setRemitToDBDelayMillis].
 */
class RemitStoreOnSQLite : RemitSyncExecutor.RemitAgent, DownloadStore {

    private val remitHelper: RemitSyncToDBHelper
    private val onSQLiteWrapper: BreakpointStoreOnSQLite
    private val sqLiteHelper: BreakpointSQLiteHelper
    private val sqliteCache: DownloadStore

    internal constructor(sqlite: BreakpointStoreOnSQLite) {
        remitHelper = RemitSyncToDBHelper(this)
        onSQLiteWrapper = sqlite
        sqliteCache = sqlite.onCache
        sqLiteHelper = sqlite.helper
    }

    internal constructor(
        helper: RemitSyncToDBHelper,
        sqlite: BreakpointStoreOnSQLite,
        sqliteCache: DownloadStore,
        sqLiteHelper: BreakpointSQLiteHelper,
    ) {
        remitHelper = helper
        onSQLiteWrapper = sqlite
        this.sqliteCache = sqliteCache
        this.sqLiteHelper = sqLiteHelper
    }

    override fun get(id: Int): BreakpointInfo? = onSQLiteWrapper[id]

    @Throws(IOException::class)
    override fun createAndInsert(task: DownloadTask): BreakpointInfo {
        if (remitHelper.isNotFreeToDatabase(task.id)) return sqliteCache.createAndInsert(task)

        return onSQLiteWrapper.createAndInsert(task)
    }

    override fun onTaskStart(id: Int) {
        onSQLiteWrapper.onTaskStart(id)
        remitHelper.onTaskStart(id)
    }

    @Throws(IOException::class)
    override fun onSyncToFilesystemSuccess(info: BreakpointInfo, blockIndex: Int, increaseLength: Long) {
        if (remitHelper.isNotFreeToDatabase(info.id)) {
            sqliteCache.onSyncToFilesystemSuccess(info, blockIndex, increaseLength)
            return
        }

        onSQLiteWrapper.onSyncToFilesystemSuccess(info, blockIndex, increaseLength)
    }

    @Throws(IOException::class)
    override fun update(breakpointInfo: BreakpointInfo): Boolean {
        if (remitHelper.isNotFreeToDatabase(breakpointInfo.id)) return sqliteCache.update(breakpointInfo)

        return onSQLiteWrapper.update(breakpointInfo)
    }

    override fun onTaskEnd(id: Int, cause: EndCause, exception: Exception?) {
        sqliteCache.onTaskEnd(id, cause, exception)

        if (cause == EndCause.COMPLETED) {
            remitHelper.discard(id)
        } else {
            remitHelper.endAndEnsureToDB(id)
        }
    }

    override fun getAfterCompleted(id: Int): BreakpointInfo? = null

    @Throws(IOException::class)
    override fun markFileDirty(id: Int): Boolean = onSQLiteWrapper.markFileDirty(id)

    override fun markFileClear(id: Int): Boolean = onSQLiteWrapper.markFileClear(id)

    override fun remove(id: Int) {
        sqliteCache.remove(id)

        remitHelper.discard(id)
    }

    override fun findOrCreateId(task: DownloadTask): Int = onSQLiteWrapper.findOrCreateId(task)

    override fun findAnotherInfoFromCompare(task: DownloadTask, ignored: BreakpointInfo): BreakpointInfo? =
        onSQLiteWrapper.findAnotherInfoFromCompare(task, ignored)

    override val isOnlyMemoryCache: Boolean
        get() = false

    override fun isFileDirty(id: Int): Boolean = onSQLiteWrapper.isFileDirty(id)

    override fun getResponseFilename(url: String): String? = onSQLiteWrapper.getResponseFilename(url)

    // following accept database operation what is controlled by helper.
    @Throws(IOException::class)
    override fun syncCacheToDB(idList: List<Int>) {
        sqLiteHelper.runInTransaction {
            for (id in idList) {
                syncCacheToDB(id)
            }
        }
    }

    @Throws(IOException::class)
    override fun syncCacheToDB(id: Int) {
        // remove + insert atomically, so a crash in between can't lose the stored breakpoint.
        sqLiteHelper.runInTransaction {
            sqLiteHelper.removeInfo(id)

            // Insert whenever there is an info: the executor marks the id as free to the database
            // right after this, and from then on only row updates are issued. Skipping the insert
            // for a not-yet-named or not-yet-written breakpoint left no row to update, so the
            // breakpoint was never persisted (upstream #408 #395 #499).
            val info = sqliteCache[id] ?: return@runInTransaction

            sqLiteHelper.insert(info)
        }
    }

    override fun removeInfo(id: Int) {
        // runs on the remit handler thread: an exception escaping here would crash the app.
        try {
            sqLiteHelper.removeInfo(id)
        } catch (e: IOException) {
            Util.w(TAG, "remove info $id from database failed: $e")
        }
    }

    companion object {
        private const val TAG = "RemitStoreOnSQLite"

        /**
         * Set the delay before the breakpoint of a running task is synced to the database.
         *
         * @throws IllegalStateException if the current breakpoint store isn't a
         * [RemitStoreOnSQLite].
         */
        fun setRemitToDBDelayMillis(delayMillis: Int) {
            val store = OkDownload.with().breakpointStore
            check(store is RemitStoreOnSQLite) {
                "The current store is $store not RemitStoreOnSQLite!"
            }

            store.remitHelper.delayMillis = maxOf(0, delayMillis).toLong()
        }
    }
}
