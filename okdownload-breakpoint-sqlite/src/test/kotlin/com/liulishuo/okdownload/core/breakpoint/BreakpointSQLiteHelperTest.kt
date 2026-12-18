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

import android.database.sqlite.SQLiteFullException
import androidx.test.core.app.ApplicationProvider
import com.liulishuo.okdownload.core.exception.SQLiteException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class BreakpointSQLiteHelperTest {

    private lateinit var helper: BreakpointSQLiteHelper
    private lateinit var insertedInfo1: BreakpointInfo
    private lateinit var insertedInfo2: BreakpointInfo

    @Before
    fun setup() {
        helper = BreakpointSQLiteHelper(
            BreakpointDatabase.createInMemory(ApplicationProvider.getApplicationContext())
        )

        insertedInfo1 = BreakpointInfo(1, "url1", File("p-path1"), null).apply {
            addBlock(BlockInfo(0, 10))
        }
        helper.insert(insertedInfo1)

        insertedInfo2 = BreakpointInfo(2, "url2", File("p-path2"), "filename2").apply {
            addBlock(BlockInfo(0, 20))
            addBlock(BlockInfo(20, 20, 10))
            isChunked = true
            etag = "etag2"
        }
        helper.insert(insertedInfo2)
    }

    @After
    fun tearDown() {
        helper.close()
    }

    @Test
    fun loadToCacheAndInsert() {
        val infos = helper.loadToCache()
        assertThat(infos.size()).isEqualTo(2)

        val info1 = infos[insertedInfo1.id]
        assertThat(info1.blockCount).isEqualTo(1)
        assertThat(info1.url).isEqualTo("url1")
        assertThat(info1.parentFile.absolutePath).isEqualTo(File("p-path1").absolutePath)
        assertThat(info1.filename).isNull()
        assertThat(info1.isTaskOnlyProvidedParentPath).isTrue()

        val info2 = infos[insertedInfo2.id]
        assertThat(info2.blockCount).isEqualTo(2)
        assertThat(info2.url).isEqualTo("url2")
        assertThat(info2.filename).isEqualTo("filename2")
        assertThat(info2.etag).isEqualTo("etag2")
        assertThat(info2.isChunked).isTrue()
        assertThat(info2.getBlock(1).startOffset).isEqualTo(20)
        assertThat(info2.getBlock(1).currentOffset).isEqualTo(10)
    }

    @Test
    fun insert_keepsOffsetsLargerThanInt() {
        val big = 5L * 1024 * 1024 * 1024 // 5 GiB
        val info = BreakpointInfo(3, "url3", File("p-path3"), "big").apply {
            addBlock(BlockInfo(big, big, big - 1))
        }
        helper.insert(info)

        val block = helper.loadToCache()[3].getBlock(0)
        assertThat(block.startOffset).isEqualTo(big)
        assertThat(block.contentLength).isEqualTo(big)
        assertThat(block.currentOffset).isEqualTo(big - 1)
    }

    @Test
    fun insert_duplicateId_throwsIOException() {
        assertThatThrownBy { helper.insert(insertedInfo1) }
            .isInstanceOf(SQLiteException::class.java)
        // the failed transaction must not drop the stored blocks
        assertThat(helper.loadToCache()[insertedInfo1.id].blockCount).isEqualTo(1)
    }

    @Test
    fun markFileDirty_markFileClear() {
        helper.markFileDirty(1)
        helper.markFileDirty(2)
        helper.markFileDirty(2)
        assertThat(helper.loadDirtyFileList()).containsExactlyInAnyOrder(1, 2)

        helper.markFileClear(1)
        assertThat(helper.loadDirtyFileList()).containsExactly(2)
    }

    @Test
    fun loadResponseFilenameToMap_updateFilename() {
        helper.updateFilename("url1", "filename1")
        helper.updateFilename("url2", "filename2")
        helper.updateFilename("url2", "filename2-new")

        assertThat(helper.loadResponseFilenameToMap())
            .containsEntry("url1", "filename1")
            .containsEntry("url2", "filename2-new")
            .hasSize(2)
    }

    @Test
    fun updateBlockIncrease() {
        assertThat(insertedInfo2.getBlock(1).currentOffset).isEqualTo(10)
        helper.updateBlockIncrease(insertedInfo2, 1, 15)

        assertThat(helper.loadToCache()[insertedInfo2.id].getBlock(1).currentOffset).isEqualTo(15)
    }

    @Test
    fun updateInfo() {
        var info1 = helper.loadToCache()[insertedInfo1.id]
        assertThat(info1.etag).isNull()
        info1.etag = "new-etag"
        info1.addBlock(BlockInfo(10, 10))
        helper.updateInfo(info1)

        info1 = helper.loadToCache()[info1.id]
        assertThat(info1.etag).isEqualTo("new-etag")
        assertThat(info1.blockCount).isEqualTo(2)
    }

    @Test
    fun updateInfo_notExist_ignored() {
        helper.updateInfo(BreakpointInfo(10, "url10", File("p"), null))
        assertThat(helper.loadToCache()[10]).isNull()
    }

    @Test
    fun removeInfo() {
        helper.removeInfo(insertedInfo2.id)

        val infos = helper.loadToCache()
        assertThat(infos.size()).isEqualTo(1)
        assertThat(infos[infos.keyAt(0)].id).isEqualTo(insertedInfo1.id)
    }

    @Test
    fun removeBlock() {
        helper.removeBlock(insertedInfo2.id)
        assertThat(helper.loadToCache()[insertedInfo2.id].blockCount).isZero()
    }

    @Test
    fun runInTransaction_rollbackOnFailure() {
        assertThatThrownBy {
            helper.runInTransaction {
                helper.removeInfo(insertedInfo1.id)
                throw IOException("boom")
            }
        }.isInstanceOf(IOException::class.java).hasMessage("boom")

        assertThat(helper.loadToCache()[insertedInfo1.id]).isNotNull()
    }

    @Test
    fun writes_wrapRoomSQLException() {
        // H2: Room throws the unchecked android.database.SQLException (e.g. disk full); callers
        // only handle IOException, so every write path must convert it to SQLiteException.
        val dao = mock<BreakpointDao>()
        val full = SQLiteFullException("database or disk is full")
        whenever(dao.insertDirty(any())).thenThrow(full)
        whenever(dao.deleteDirty(any())).thenThrow(full)
        whenever(dao.upsertResponseFilename(any())).thenThrow(full)
        whenever(dao.insert(any(), any())).thenThrow(full)
        whenever(dao.updateBlockOffset(any(), any(), any())).thenThrow(full)
        whenever(dao.exists(any())).thenReturn(true)
        whenever(dao.replaceIfExists(any(), any())).thenThrow(full)
        whenever(dao.remove(any())).thenThrow(full)
        whenever(dao.deleteBlocks(any())).thenThrow(full)
        val database = mock<BreakpointDatabase>()
        whenever(database.breakpointDao()).thenReturn(dao)
        val failingHelper = BreakpointSQLiteHelper(database)

        val writes: List<() -> Unit> = listOf(
            { failingHelper.markFileDirty(1) },
            { failingHelper.markFileClear(1) },
            { failingHelper.updateFilename("url", "filename") },
            { failingHelper.insert(insertedInfo1) },
            { failingHelper.updateBlockIncrease(insertedInfo1, 0, 1) },
            { failingHelper.updateInfo(insertedInfo1) },
            { failingHelper.removeInfo(1) },
            { failingHelper.removeBlock(1) },
        )
        for (write in writes) {
            assertThatThrownBy { write() }
                .isInstanceOf(SQLiteException::class.java)
                .hasCause(full)
        }
    }
}
