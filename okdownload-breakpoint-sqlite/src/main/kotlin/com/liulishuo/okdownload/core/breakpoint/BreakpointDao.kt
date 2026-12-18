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

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
internal abstract class BreakpointDao {

    @Query("SELECT * FROM breakpoint")
    abstract fun loadBreakpoints(): List<BreakpointEntity>

    @Query("SELECT * FROM block ORDER BY breakpoint_id, block_index")
    abstract fun loadBlocks(): List<BlockEntity>

    @Query("SELECT * FROM okdownloadResponseFilename")
    abstract fun loadResponseFilenames(): List<ResponseFilenameEntity>

    @Query("SELECT id FROM taskFileDirty")
    abstract fun loadDirtyIds(): List<Int>

    @Query("SELECT EXISTS(SELECT 1 FROM breakpoint WHERE id = :id)")
    abstract fun exists(id: Int): Boolean

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract fun insertBreakpoint(breakpoint: BreakpointEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract fun insertBlocks(blocks: List<BlockEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun upsertResponseFilename(entity: ResponseFilenameEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract fun insertDirty(entity: TaskFileDirtyEntity)

    @Query("DELETE FROM taskFileDirty WHERE id = :id")
    abstract fun deleteDirty(id: Int)

    @Query(
        "UPDATE block SET current_offset = :currentOffset " +
            "WHERE breakpoint_id = :breakpointId AND block_index = :blockIndex"
    )
    abstract fun updateBlockOffset(breakpointId: Int, blockIndex: Int, currentOffset: Long)

    @Query("DELETE FROM breakpoint WHERE id = :id")
    abstract fun deleteBreakpoint(id: Int)

    @Query("DELETE FROM block WHERE breakpoint_id = :breakpointId")
    abstract fun deleteBlocks(breakpointId: Int)

    /** Inserts the breakpoint with all of its blocks atomically. */
    @Transaction
    open fun insert(breakpoint: BreakpointEntity, blocks: List<BlockEntity>) {
        deleteBlocks(breakpoint.id)
        insertBreakpoint(breakpoint)
        if (blocks.isNotEmpty()) insertBlocks(blocks)
    }

    @Transaction
    open fun remove(id: Int) {
        deleteBlocks(id)
        deleteBreakpoint(id)
    }

    /** Replaces an existing breakpoint and its blocks; does nothing if it was never stored. */
    @Transaction
    open fun replaceIfExists(breakpoint: BreakpointEntity, blocks: List<BlockEntity>): Boolean {
        if (!exists(breakpoint.id)) return false
        remove(breakpoint.id)
        insert(breakpoint, blocks)
        return true
    }
}
