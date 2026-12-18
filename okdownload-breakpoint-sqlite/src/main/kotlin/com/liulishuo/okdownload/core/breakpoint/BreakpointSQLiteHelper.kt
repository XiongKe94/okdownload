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
import android.database.SQLException
import android.util.SparseArray
import com.liulishuo.okdownload.core.exception.SQLiteException
import java.io.IOException

/**
 * Persists [BreakpointInfo]s for [BreakpointStoreOnSQLite] through Room.
 *
 * The public surface is the same as the former `SQLiteOpenHelper` based implementation, so the
 * stores on top of it did not need to change.
 */
open class BreakpointSQLiteHelper internal constructor(
    private val database: BreakpointDatabase
) {

    constructor(context: Context) : this(BreakpointDatabase.create(context.applicationContext))

    private val dao: BreakpointDao = database.breakpointDao()

    @Throws(IOException::class)
    open fun markFileDirty(id: Int): Unit = sqlite("mark file dirty $id") {
        dao.insertDirty(TaskFileDirtyEntity(id))
    }

    @Throws(IOException::class)
    open fun markFileClear(id: Int): Unit = sqlite("mark file clear $id") {
        dao.deleteDirty(id)
    }

    open fun loadDirtyFileList(): List<Int> = dao.loadDirtyIds()

    open fun loadToCache(): SparseArray<BreakpointInfo> {
        val blocksByHost = dao.loadBlocks().groupBy { it.breakpointId }
        val result = SparseArray<BreakpointInfo>()
        for (breakpoint in dao.loadBreakpoints()) {
            result.put(breakpoint.id, breakpoint.toInfo(blocksByHost[breakpoint.id].orEmpty()))
        }
        return result
    }

    open fun loadResponseFilenameToMap(): HashMap<String, String> =
        dao.loadResponseFilenames().associateTo(HashMap()) { it.url to it.filename }

    @Throws(IOException::class)
    open fun updateFilename(url: String, filename: String): Unit = sqlite("update filename $url") {
        dao.upsertResponseFilename(ResponseFilenameEntity(url, filename))
    }

    @Throws(IOException::class)
    open fun insert(info: BreakpointInfo): Unit = sqlite("insert info $info") {
        dao.insert(BreakpointEntity.from(info), info.toBlockEntities())
    }

    @Throws(IOException::class)
    open fun updateBlockIncrease(info: BreakpointInfo, blockIndex: Int, newCurrentOffset: Long): Unit =
        sqlite("update block $blockIndex of ${info.id} to $newCurrentOffset") {
            dao.updateBlockOffset(info.id, blockIndex, newCurrentOffset)
        }

    @Throws(IOException::class)
    open fun updateInfo(info: BreakpointInfo): Unit = sqlite("update info $info") {
        // Only breakpoints that were stored before are updated.
        if (!dao.exists(info.id)) return@sqlite
        dao.replaceIfExists(BreakpointEntity.from(info), info.toBlockEntities())
    }

    @Throws(IOException::class)
    open fun removeInfo(id: Int): Unit = sqlite("remove info $id") {
        dao.remove(id)
    }

    @Throws(IOException::class)
    open fun removeBlock(breakpointId: Int): Unit = sqlite("remove block of $breakpointId") {
        dao.deleteBlocks(breakpointId)
    }

    /** Runs [body] in a single database transaction; any exception rolls it back and is rethrown. */
    @Throws(IOException::class)
    open fun runInTransaction(body: TransactionBody): Unit = sqlite("transaction") {
        database.runInTransaction { body.run() }
    }

    open fun close() {
        database.close()
    }

    fun interface TransactionBody {
        @Throws(IOException::class)
        fun run()
    }

    /**
     * Room reports write failures (disk full, I/O error, locked database, ...) as the unchecked
     * [SQLException]; rethrow them as the checked [SQLiteException] (an [IOException]) so the
     * download chain ends the task with an error instead of crashing the thread it runs on.
     */
    @Throws(IOException::class)
    private inline fun <T> sqlite(action: String, block: () -> T): T {
        try {
            return block()
        } catch (e: SQLException) {
            throw SQLiteException("$action failed! ${e.message}", e)
        }
    }

    private fun BreakpointInfo.toBlockEntities(): List<BlockEntity> =
        (0 until blockCount).map { BlockEntity.from(id, it, getBlock(it)) }
}
