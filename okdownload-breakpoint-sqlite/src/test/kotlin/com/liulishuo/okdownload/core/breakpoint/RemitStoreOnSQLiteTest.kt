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
import android.util.SparseArray
import androidx.test.core.app.ApplicationProvider
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.exception.SQLiteException
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doNothing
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
class RemitStoreOnSQLiteTest {

    private lateinit var store: RemitStoreOnSQLite

    @Mock
    private lateinit var helper: BreakpointSQLiteHelper

    @Mock
    private lateinit var remitHelper: RemitSyncToDBHelper

    @Mock
    private lateinit var storeOnSQLite: BreakpointStoreOnSQLite

    private lateinit var onCache: BreakpointStoreOnCache

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
        // run transaction bodies inline on the mocked helper
        doAnswer { invocation ->
            invocation.getArgument<BreakpointSQLiteHelper.TransactionBody>(0).run()
            null
        }.whenever(helper).runInTransaction(any())

        onCache = spy(BreakpointStoreOnCache())
        store = spy(RemitStoreOnSQLite(remitHelper, storeOnSQLite, onCache, helper))
    }

    @After
    fun tearDown() {
        OkDownload.singleton = null
    }

    @Test
    fun createAndInsert_notFreeToDatabase() {
        val task = mock<DownloadTask>()
        whenever(task.id).thenReturn(1)
        // BreakpointInfo requires a non-null url and parent file now
        whenever(task.url).thenReturn("url")
        whenever(task.parentFile).thenReturn(File("p-path"))
        whenever(remitHelper.isNotFreeToDatabase(1)).thenReturn(true)
        store.createAndInsert(task)

        verify(onCache).createAndInsert(eq(task))
        verify(helper, never()).insert(any())
    }

    @Test
    fun createAndInsert_freeToDatabase() {
        val task = mock<DownloadTask>()
        whenever(task.id).thenReturn(1)
        whenever(remitHelper.isNotFreeToDatabase(1)).thenReturn(false)
        store.createAndInsert(task)

        verify(onCache, never()).createAndInsert(eq(task))
        verify(storeOnSQLite).createAndInsert(eq(task))
    }

    @Test
    fun onTaskStart() {
        store.onTaskStart(1)
        verify(remitHelper).onTaskStart(eq(1))
    }

    @Test
    fun onSyncToFilesystemSuccess_notFreeToDatabase() {
        val info = mock<BreakpointInfo>()
        whenever(info.id).thenReturn(1)
        whenever(info.getBlock(0)).thenReturn(mock())
        whenever(remitHelper.isNotFreeToDatabase(1)).thenReturn(true)

        doNothing().whenever(onCache).onSyncToFilesystemSuccess(info, 0, 10)

        store.onSyncToFilesystemSuccess(info, 0, 10)
        verify(onCache).onSyncToFilesystemSuccess(eq(info), eq(0), eq(10L))
        verify(helper, never()).updateBlockIncrease(eq(info), eq(0), any())
    }

    @Test
    fun onSyncToFilesystemSuccess_freeToDatabase() {
        val info = mock<BreakpointInfo>()
        whenever(info.id).thenReturn(1)
        whenever(info.getBlock(0)).thenReturn(mock())
        whenever(remitHelper.isNotFreeToDatabase(1)).thenReturn(false)

        doNothing().whenever(storeOnSQLite).onSyncToFilesystemSuccess(info, 0, 10)

        store.onSyncToFilesystemSuccess(info, 0, 10)
        verify(onCache, never()).onSyncToFilesystemSuccess(eq(info), eq(0), eq(10L))
        verify(storeOnSQLite).onSyncToFilesystemSuccess(eq(info), eq(0), eq(10L))
    }

    @Test
    fun update_notFreeToDatabase() {
        val info = mock<BreakpointInfo>()
        whenever(info.id).thenReturn(1)
        whenever(remitHelper.isNotFreeToDatabase(1)).thenReturn(true)

        store.update(info)

        verify(onCache).update(eq(info))
        verify(helper, never()).updateInfo(eq(info))
    }

    @Test
    fun update_freeToDatabase() {
        val info = mock<BreakpointInfo>()
        whenever(info.id).thenReturn(1)
        whenever(remitHelper.isNotFreeToDatabase(1)).thenReturn(false)

        store.update(info)

        verify(onCache, never()).update(eq(info))
        verify(storeOnSQLite).update(eq(info))
    }

    @Test
    fun onTaskEnd() {
        store.onTaskEnd(1, EndCause.COMPLETED, null)

        verify(onCache).onTaskEnd(eq(1), eq(EndCause.COMPLETED), anyOrNull())
        verify(remitHelper).discard(eq(1))
    }

    @Test
    fun onTaskEnd_notCompleted() {
        store.onTaskEnd(1, EndCause.CANCELED, null)

        verify(onCache).onTaskEnd(eq(1), eq(EndCause.CANCELED), anyOrNull())
        verify(remitHelper).endAndEnsureToDB(eq(1))
    }

    @Test
    fun remove() {
        store.remove(1)

        verify(onCache).remove(eq(1))
        verify(remitHelper).discard(eq(1))
    }

    @Test
    fun syncCacheToDB() {
        Util.logger = mock()

        store.syncCacheToDB(1)
        verify(helper).runInTransaction(any())
        verify(helper).removeInfo(eq(1))
        verify(helper, never()).insert(any())

        // upstream #408: also an info without filename / offset yet must be inserted, otherwise
        // the following row updates (once the id is free to the database) hit no row.
        val info = mock<BreakpointInfo>()
        whenever(onCache[1]).thenReturn(info)
        store.syncCacheToDB(1)
        verify(helper).insert(eq(info))
    }

    @Test
    fun syncCacheToDB_thenUpdates_persistBreakpoint() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val realHelper = BreakpointSQLiteHelper(BreakpointDatabase.createInMemory(ctx))
        try {
            // a fresh task: no filename from response and nothing downloaded yet
            val info = BreakpointInfo(1, "url", File("p-path"), null)
            val cache = BreakpointStoreOnCache(
                SparseArray<BreakpointInfo>().apply { put(1, info) }, ArrayList(), HashMap()
            )
            val sqlite = BreakpointStoreOnSQLite(realHelper, cache)
            val remitStore = RemitStoreOnSQLite(mock(), sqlite, cache, realHelper)
            remitStore.syncCacheToDB(1)

            // after the sync the id is free to the database, so updates go to the stored row
            info.addBlock(BlockInfo(0, 100))
            sqlite.update(info)
            info.getBlock(0).increaseCurrentOffset(10)
            realHelper.updateBlockIncrease(info, 0, info.getBlock(0).currentOffset)

            val stored = realHelper.loadToCache()[1]
            assertThat(stored).isNotNull()
            assertThat(stored.blockCount).isEqualTo(1)
            assertThat(stored.getBlock(0).currentOffset).isEqualTo(10)
        } finally {
            realHelper.close()
        }
    }

    @Test
    fun removeInfo_databaseFailure_notThrown() {
        Util.logger = mock()
        doThrow(SQLiteException("full")).whenever(helper).removeInfo(1)

        // runs on the remit handler thread, must not crash it
        store.removeInfo(1)
    }

    @Test
    fun setRemitToDBDelayMillis_storeIsNotRemitStoreOnSQLite_throw() {
        val okDownload = mock<OkDownload>()
        OkDownload.singleton = null
        OkDownload.setSingletonInstance(okDownload)
        doReturn(mock<BreakpointStoreOnCache>()).whenever(okDownload).breakpointStore

        assertThrows(IllegalStateException::class.java) {
            RemitStoreOnSQLite.setRemitToDBDelayMillis(1)
        }
    }

    @Test
    fun setRemitToDBDelayMillis() {
        // a real helper (on a mocked executor) so the delay assigned by the store is observable
        val realRemitHelper = RemitSyncToDBHelper(mock<RemitSyncExecutor>())
        val remitStore = RemitStoreOnSQLite(realRemitHelper, storeOnSQLite, onCache, helper)
        val okDownload = mock<OkDownload>()
        OkDownload.singleton = null
        OkDownload.setSingletonInstance(okDownload)
        doReturn(remitStore).whenever(okDownload).breakpointStore

        RemitStoreOnSQLite.setRemitToDBDelayMillis(-1)
        assertThat(realRemitHelper.delayMillis).isEqualTo(0)

        RemitStoreOnSQLite.setRemitToDBDelayMillis(1)
        assertThat(realRemitHelper.delayMillis).isEqualTo(1)
    }

    @Test
    fun setRemitToDBDelayMillis_realOkDownloadWithSQLiteStore() {
        // upstream #500: OkDownload.breakpointStore used to be the raw BreakpointStoreOnSQLite, so
        // this always threw on a real OkDownload instance.
        val sqliteStore = BreakpointStoreOnSQLite(ApplicationProvider.getApplicationContext<Context>())
        try {
            val okDownload = OkDownload.Builder(ApplicationProvider.getApplicationContext())
                .downloadStore(sqliteStore)
                .build()
            OkDownload.singleton = null
            OkDownload.setSingletonInstance(okDownload)

            assertThat(okDownload.breakpointStore).isInstanceOf(RemitStoreOnSQLite::class.java)
            RemitStoreOnSQLite.setRemitToDBDelayMillis(100)
        } finally {
            sqliteStore.close()
        }
    }

    @Test
    fun syncCacheToDB_list() {
        val ids = listOf(1, 2)

        store.syncCacheToDB(ids)

        // one outer transaction plus one (nested) per id
        verify(helper, times(3)).runInTransaction(any())
        verify(store).syncCacheToDB(eq(1))
        verify(store).syncCacheToDB(eq(2))
    }

    @Test
    fun removeInfo() {
        store.removeInfo(1)
        verify(helper).removeInfo(eq(1))
    }

    @Test
    fun getAfterCompleted() {
        assertThat(store.getAfterCompleted(1)).isNull()
    }

    @Test
    fun markFileDirty() {
        doReturn(true).whenever(storeOnSQLite).markFileDirty(1)
        assertThat(store.markFileDirty(1)).isTrue()

        doReturn(false).whenever(storeOnSQLite).markFileDirty(1)
        assertThat(store.markFileDirty(1)).isFalse()
    }

    @Test
    fun markFileClear() {
        doReturn(true).whenever(storeOnSQLite).markFileClear(1)
        assertThat(store.markFileClear(1)).isTrue()

        doReturn(false).whenever(storeOnSQLite).markFileClear(1)
        assertThat(store.markFileClear(1)).isFalse()
    }

    @Test
    fun isFileDirty() {
        doReturn(true).whenever(storeOnSQLite).isFileDirty(1)
        assertThat(store.isFileDirty(1)).isTrue()

        doReturn(false).whenever(storeOnSQLite).isFileDirty(1)
        assertThat(store.isFileDirty(1)).isFalse()
    }
}
