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

import androidx.test.core.app.ApplicationProvider
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.exception.SQLiteException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class BreakpointStoreOnSqliteTest {
    private lateinit var store: BreakpointStoreOnSQLite

    private lateinit var helper: BreakpointSQLiteHelper
    private lateinit var onCache: BreakpointStoreOnCache

    @Before
    fun setup() {
        helper = spy(BreakpointSQLiteHelper(ApplicationProvider.getApplicationContext()))
        onCache = spy(BreakpointStoreOnCache())
        store = spy(BreakpointStoreOnSQLite(helper, onCache))
    }

    @After
    fun tearDown() {
        store.close()
    }

    @Test
    fun get_createAndInsert_onSyncToFilesystemSuccess_update() {
        val id1 = store.findOrCreateId(mockTask())
        val id2 = store.findOrCreateId(mockTask())
        assertThat(id1).isNotEqualTo(id2)
        verify(onCache, times(2)).findOrCreateId(any())

        val task = mock<DownloadTask>()
        whenever(task.id).thenReturn(id2)
        whenever(task.url).thenReturn("url")
        whenever(task.parentFile).thenReturn(File("p-path"))
        doReturn("filename").whenever(task).filename

        store.createAndInsert(task)
        val info2 = onCache[id2]
        assertThat(info2).isNotNull
        verify(helper).insert(info2!!)

        info2.addBlock(BlockInfo(0, 20, 5))
        store.onSyncToFilesystemSuccess(info2, 0, 10)
        verify(onCache).onSyncToFilesystemSuccess(info2, 0, 10)
        verify(helper).updateBlockIncrease(info2, 0, 15)

        info2.etag = "new-etag"
        store.update(info2)
        verify(onCache).update(info2)
        verify(helper).updateInfo(info2)
    }

    @Test
    fun update_updateFilename() {
        val info = mock<BreakpointInfo>()
        whenever(info.isTaskOnlyProvidedParentPath).thenReturn(false)
        whenever(info.url).thenReturn("url")
        whenever(info.filename).thenReturn("filename")

        store.update(info)
        verify(helper, never()).updateFilename(eq("url"), eq("filename"))

        whenever(info.isTaskOnlyProvidedParentPath).thenReturn(true)
        store.update(info)
        verify(helper).updateFilename(eq("url"), eq("filename"))
    }

    @Test
    fun completeDownload() {
        val id = store.findOrCreateId(mock())
        store.onTaskEnd(id, EndCause.COMPLETED, null)
        verify(onCache).onTaskEnd(eq(id), eq(EndCause.COMPLETED), anyOrNull())
        verify(helper).removeInfo(id)
    }

    @Test
    fun discard() {
        val id = store.findOrCreateId(mock())

        store.remove(id)
        verify(onCache).remove(id)
        verify(helper).removeInfo(id)
    }

    @Test
    fun getAfterCompleted() {
        assertThat(store.getAfterCompleted(1)).isNull()
    }

    @Test
    fun markFileDirty() {
        doReturn(false).whenever(onCache).markFileDirty(1)
        assertThat(store.markFileDirty(1)).isFalse()
        verify(helper, never()).markFileDirty(eq(1))

        doReturn(true).whenever(onCache).markFileDirty(1)
        assertThat(store.markFileDirty(1)).isTrue()
        verify(helper).markFileDirty(eq(1))
    }

    @Test
    fun markFileClear() {
        doReturn(false).whenever(onCache).markFileClear(1)
        assertThat(store.markFileClear(1)).isFalse()
        verify(helper, never()).markFileClear(eq(1))

        doReturn(true).whenever(onCache).markFileClear(1)
        assertThat(store.markFileClear(1)).isTrue()
        verify(helper).markFileClear(eq(1))
    }

    @Test
    fun isFileDirty() {
        doReturn(true).whenever(onCache).isFileDirty(1)
        assertThat(store.isFileDirty(1)).isTrue()

        doReturn(false).whenever(onCache).isFileDirty(1)
        assertThat(store.isFileDirty(1)).isFalse()
    }

    private companion object {
        var index = 0

        fun mockTask(): DownloadTask {
            val task = mock<DownloadTask>()
            doReturn(mock<DownloadTask.MockTaskForCompare>()).whenever(task).mock(any())
            whenever(task.url).thenReturn("https://jacksgong.com/" + index++)
            return task
        }
    }

    @Test
    fun cleanupWrites_databaseFailure_onlyLogged() {
        Util.logger = mock()
        val failure = SQLiteException("disk full")
        doThrow(failure).whenever(helper).removeInfo(any())
        doThrow(failure).whenever(helper).markFileClear(any())
        onCache.markFileDirty(1)

        // nobody up the stack handles an IOException on these paths
        store.onTaskEnd(1, EndCause.COMPLETED, null)
        store.remove(1)
        assertThat(store.markFileClear(1)).isTrue()
        assertThat(store.isFileDirty(1)).isFalse()
    }

    @Test
    fun markFileDirty_databaseFailure_thrownAsIOException() {
        val failure = SQLiteException("disk full")
        doThrow(failure).whenever(helper).markFileDirty(any())

        // propagated to MultiPointOutputStream.outputStream which fails the task with it
        assertThatThrownBy { store.markFileDirty(1) }.isSameAs(failure)
    }
}
