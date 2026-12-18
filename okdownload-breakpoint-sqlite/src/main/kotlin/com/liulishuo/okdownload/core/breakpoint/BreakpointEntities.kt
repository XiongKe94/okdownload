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

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.liulishuo.okdownload.core.breakpoint.BreakpointSQLiteKey.BLOCK_INDEX
import com.liulishuo.okdownload.core.breakpoint.BreakpointSQLiteKey.CHUNKED
import com.liulishuo.okdownload.core.breakpoint.BreakpointSQLiteKey.CONTENT_LENGTH
import com.liulishuo.okdownload.core.breakpoint.BreakpointSQLiteKey.CURRENT_OFFSET
import com.liulishuo.okdownload.core.breakpoint.BreakpointSQLiteKey.ETAG
import com.liulishuo.okdownload.core.breakpoint.BreakpointSQLiteKey.FILENAME
import com.liulishuo.okdownload.core.breakpoint.BreakpointSQLiteKey.HOST_ID
import com.liulishuo.okdownload.core.breakpoint.BreakpointSQLiteKey.ID
import com.liulishuo.okdownload.core.breakpoint.BreakpointSQLiteKey.PARENT_PATH
import com.liulishuo.okdownload.core.breakpoint.BreakpointSQLiteKey.START_OFFSET
import com.liulishuo.okdownload.core.breakpoint.BreakpointSQLiteKey.TASK_ONLY_PARENT_PATH
import com.liulishuo.okdownload.core.breakpoint.BreakpointSQLiteKey.URL
import java.io.File

/** Table and column names are kept identical to the pre-Room `SQLiteOpenHelper` schema. */
internal object BreakpointTables {
    const val BREAKPOINT = "breakpoint"
    const val BLOCK = "block"
    const val RESPONSE_FILENAME = "okdownloadResponseFilename"
    const val TASK_FILE_DIRTY = "taskFileDirty"
}

@Entity(tableName = BreakpointTables.BREAKPOINT)
internal data class BreakpointEntity(
    @PrimaryKey @ColumnInfo(name = ID) val id: Int,
    @ColumnInfo(name = URL) val url: String,
    @ColumnInfo(name = ETAG) val etag: String?,
    @ColumnInfo(name = PARENT_PATH) val parentPath: String,
    @ColumnInfo(name = FILENAME) val filename: String?,
    @ColumnInfo(name = TASK_ONLY_PARENT_PATH) val taskOnlyProvidedParentPath: Boolean,
    @ColumnInfo(name = CHUNKED) val chunked: Boolean,
) {
    fun toInfo(blocks: List<BlockEntity>): BreakpointInfo =
        BreakpointInfo(id, url, File(parentPath), filename, taskOnlyProvidedParentPath).also { info ->
            info.etag = etag
            info.isChunked = chunked
            blocks.forEach { info.addBlock(it.toInfo()) }
        }

    companion object {
        fun from(info: BreakpointInfo) = BreakpointEntity(
            id = info.id,
            url = info.url,
            etag = info.etag,
            parentPath = info.parentFile.absolutePath,
            filename = info.filename,
            taskOnlyProvidedParentPath = info.isTaskOnlyProvidedParentPath,
            chunked = info.isChunked,
        )
    }
}

@Entity(
    tableName = BreakpointTables.BLOCK,
    foreignKeys = [
        ForeignKey(
            entity = BreakpointEntity::class,
            parentColumns = [ID],
            childColumns = [HOST_ID],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index(value = [HOST_ID, BLOCK_INDEX], unique = true)],
)
internal data class BlockEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = ID) val id: Long = 0,
    @ColumnInfo(name = HOST_ID) val breakpointId: Int,
    @ColumnInfo(name = BLOCK_INDEX) val blockIndex: Int,
    @ColumnInfo(name = START_OFFSET) val startOffset: Long,
    @ColumnInfo(name = CONTENT_LENGTH) val contentLength: Long,
    @ColumnInfo(name = CURRENT_OFFSET) val currentOffset: Long,
) {
    fun toInfo() = BlockInfo(startOffset, contentLength, currentOffset)

    companion object {
        fun from(breakpointId: Int, index: Int, info: BlockInfo) = BlockEntity(
            breakpointId = breakpointId,
            blockIndex = index,
            startOffset = info.startOffset,
            contentLength = info.contentLength,
            currentOffset = info.currentOffset,
        )
    }
}

@Entity(tableName = BreakpointTables.RESPONSE_FILENAME)
internal data class ResponseFilenameEntity(
    @PrimaryKey @ColumnInfo(name = URL) val url: String,
    @ColumnInfo(name = FILENAME) val filename: String,
)

@Entity(tableName = BreakpointTables.TASK_FILE_DIRTY)
internal data class TaskFileDirtyEntity(
    @PrimaryKey @ColumnInfo(name = ID) val id: Int,
)
