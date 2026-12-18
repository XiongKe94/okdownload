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

import android.util.SparseArray
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.core.IdentifiedTask
import com.liulishuo.okdownload.core.cause.EndCause
import org.assertj.core.api.Assertions.assertThat
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class) // for SparseArray
@Config(manifest = Config.NONE)
class BreakpointStoreOnCacheTest {

    private lateinit var storeOnCache: BreakpointStoreOnCache
    private val insertedId = 6

    @Mock
    private lateinit var keyToIdMap: KeyToIdMap

    @Mock
    private lateinit var info: BreakpointInfo

    @Mock
    private lateinit var task: DownloadTask

    private lateinit var storedInfos: SparseArray<BreakpointInfo>
    private lateinit var unStoredTasks: SparseArray<IdentifiedTask>
    private lateinit var sortedOccupiedIds: MutableList<Int>

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        storedInfos = SparseArray()
        unStoredTasks = SparseArray()
        sortedOccupiedIds = ArrayList()

        storeOnCache = BreakpointStoreOnCache()
    }

    @Test
    fun createAndInsert() {
        val task: DownloadTask = mock()

        whenever(task.id).thenReturn(insertedId)
        whenever(task.parentFile).thenReturn(File("/p-path/"))
        whenever(task.filename).thenReturn("filename")
        whenever(task.url).thenReturn("url")
        storeOnCache.createAndInsert(task)

        val info = storeOnCache.get(insertedId)
        assertThat(info).isNotNull()
        assertThat(info!!.id).isEqualTo(insertedId)
    }

    @Test
    fun onSyncToFilesystemSuccess() {
        createAndInsert()

        val info = storeOnCache.get(insertedId)!!
        val blockInfo = spy(BlockInfo(0, 0, 0))
        info.addBlock(blockInfo)

        storeOnCache.onSyncToFilesystemSuccess(info, 0, 1)

        assertThat(blockInfo.currentOffset).isEqualTo(1L)
    }

    @Test
    fun onSyncToFilesystemSuccess_infoNotEqual() {
        createAndInsert()

        val info = storeOnCache.get(insertedId)!!
        val blockInfo = spy(BlockInfo(0, 0, 0))
        info.addBlock(blockInfo)

        val thrown = assertThrows(IOException::class.java) {
            storeOnCache.onSyncToFilesystemSuccess(mock(), 0, 1)
        }
        assertThat(thrown.message).contains("Info not on store!")
    }

    @Test
    fun update() {
        createAndInsert()

        val newOne = BreakpointInfo(insertedId, "", File(""), "newOne")

        // replace
        storeOnCache.update(newOne)

        val onStoreInfo = storeOnCache.get(insertedId)!!
        assertThat(onStoreInfo.filename).isEqualTo("newOne")

        val blockInfo: BlockInfo = mock()
        onStoreInfo.addBlock(blockInfo)

        // Not replace.
        storeOnCache.update(onStoreInfo)
        assertThat(storeOnCache.get(insertedId)).isEqualTo(onStoreInfo)
    }

    @Test
    fun unStoredTasks() {
        val unStoredTasks = SparseArray<IdentifiedTask>()
        val storedInfos = SparseArray<BreakpointInfo>()
        storeOnCache = BreakpointStoreOnCache(
            storedInfos,
            ArrayList(),
            HashMap(),
            unStoredTasks,
            ArrayList(),
            keyToIdMap
        )

        val task: DownloadTask = mock()
        whenever(keyToIdMap.get(task)).thenReturn(null)
        whenever(task.id).thenReturn(insertedId)
        whenever(task.url).thenReturn("https://jacksgong.com")
        whenever(task.parentFile).thenReturn(File("parent"))
        unStoredTasks.put(task.id, task)
        doReturn(true).whenever(task).compareIgnoreId(task)

        assertThat(storeOnCache.findOrCreateId(task)).isEqualTo(insertedId)
        storeOnCache.createAndInsert(task)
        assertThat(unStoredTasks.size()).isZero()
        assertThat(storedInfos.valueAt(0).id).isEqualTo(insertedId)
    }

    @Suppress("DEPRECATION")
    @Test
    fun findAnotherInfoFromCompare() {
        val unStoredTasks = SparseArray<IdentifiedTask>()
        val storedInfos = SparseArray<BreakpointInfo>()
        storeOnCache = BreakpointStoreOnCache(
            storedInfos,
            ArrayList(),
            HashMap(),
            unStoredTasks,
            ArrayList(),
            keyToIdMap
        )

        val info1: BreakpointInfo = mock()
        val info2: BreakpointInfo = mock()
        val task: DownloadTask = mock()

        storedInfos.put(insertedId, info1)

        doReturn(true).whenever(info1).isSameFrom(task)
        doReturn(false).whenever(info2).isSameFrom(task)

        var result = storeOnCache.findAnotherInfoFromCompare(task, info1)
        assertThat(result).isNull()
        result = storeOnCache.findAnotherInfoFromCompare(task, info2)
        assertThat(result).isEqualToComparingFieldByField(info1)
    }

    @Test
    fun allocateId() {
        val sortedOccupiedIds: MutableList<Int> = ArrayList()
        storeOnCache = BreakpointStoreOnCache(
            SparseArray(),
            ArrayList(),
            HashMap(),
            SparseArray(),
            sortedOccupiedIds,
            keyToIdMap
        )

        assertThat(storeOnCache.allocateId()).isEqualTo(1)
        //when
        sortedOccupiedIds.add(3)
        sortedOccupiedIds.add(5)
        sortedOccupiedIds.add(6)
        sortedOccupiedIds.add(7)

        assertThat(storeOnCache.allocateId()).isEqualTo(2)
        assertThat(sortedOccupiedIds).containsExactly(1, 2, 3, 5, 6, 7)
        assertThat(sortedOccupiedIds[1]).isEqualTo(2)
        assertThat(storeOnCache.allocateId()).isEqualTo(4)
        assertThat(storeOnCache.allocateId()).isEqualTo(8)

        assertThat(sortedOccupiedIds).containsExactly(1, 2, 3, 4, 5, 6, 7, 8)
        storeOnCache.remove(6)
        assertThat(sortedOccupiedIds).containsExactly(1, 2, 3, 4, 5, 7, 8)
        assertThat(storeOnCache.allocateId()).isEqualTo(6)

        assertThat(sortedOccupiedIds).containsExactly(1, 2, 3, 4, 5, 6, 7, 8)
        storeOnCache.onTaskEnd(1, EndCause.COMPLETED, null)
        assertThat(sortedOccupiedIds).containsExactly(2, 3, 4, 5, 6, 7, 8)
        assertThat(storeOnCache.allocateId()).isEqualTo(1)
    }

    @Test
    fun urlFileNameMap() {
        val urlFilenameMap = HashMap<String, String>()

        val url1 = "url1"
        val url2 = "url2"
        val filename1 = "filename1"
        val filename2 = "filename2"
        // init
        urlFilenameMap[url1] = filename1
        storeOnCache = BreakpointStoreOnCache(
            SparseArray(),
            ArrayList(),
            urlFilenameMap,
            SparseArray(),
            ArrayList(),
            keyToIdMap
        )
        assertThat(storeOnCache.getResponseFilename(url1)).isEqualTo(filename1)
        assertThat(storeOnCache.getResponseFilename(url2)).isNull()

        // update
        val info: BreakpointInfo = mock()
        whenever(info.url).thenReturn(url2)
        whenever(info.isTaskOnlyProvidedParentPath).thenReturn(true)
        doReturn(filename2).whenever(info).filename
        storeOnCache.update(info)
        assertThat(storeOnCache.getResponseFilename(url2)).isEqualTo(filename2)

        // replace
        whenever(info.url).thenReturn(url1)
        storeOnCache.update(info)
        assertThat(storeOnCache.getResponseFilename(url1)).isEqualTo(filename2)
    }

    @Test
    fun onTaskEnd_completed() {
        val cache = spy(
            BreakpointStoreOnCache(
                SparseArray(),
                ArrayList(),
                HashMap(),
                SparseArray(),
                ArrayList(),
                keyToIdMap
            )
        )

        doNothing().whenever(cache).remove(1)
        cache.onTaskEnd(1, EndCause.COMPLETED, null)

        verify(cache).remove(eq(1))
    }

    @Test
    fun onTaskEnd_nonCompleted() {
        val cache = spy(
            BreakpointStoreOnCache(
                SparseArray(),
                ArrayList(),
                HashMap(),
                SparseArray(),
                ArrayList(),
                keyToIdMap
            )
        )

        doNothing().whenever(cache).remove(1)
        cache.onTaskEnd(1, EndCause.CANCELED, null)
        verify(cache, never()).remove(eq(1))
        cache.onTaskEnd(1, EndCause.ERROR, null)
        verify(cache, never()).remove(eq(1))
        cache.onTaskEnd(1, EndCause.FILE_BUSY, null)
        verify(cache, never()).remove(eq(1))
        cache.onTaskEnd(1, EndCause.PRE_ALLOCATE_FAILED, null)
        verify(cache, never()).remove(eq(1))
        cache.onTaskEnd(1, EndCause.SAME_TASK_BUSY, null)
        verify(cache, never()).remove(eq(1))
    }

    @Test
    fun remove() {
        val cache = spy(
            BreakpointStoreOnCache(
                storedInfos,
                ArrayList(),
                HashMap(),
                unStoredTasks,
                sortedOccupiedIds,
                keyToIdMap
            )
        )

        storedInfos.put(1, info)
        sortedOccupiedIds.add(1)

        cache.remove(1)

        assertThat(storedInfos.size()).isZero()
        assertThat(sortedOccupiedIds).isEmpty()

        verify(keyToIdMap).remove(eq(1))
    }

    @Test
    fun findOrCreateId() {
        val cache = spy(
            BreakpointStoreOnCache(
                storedInfos,
                ArrayList(),
                HashMap(),
                unStoredTasks,
                sortedOccupiedIds,
                keyToIdMap
            )
        )

        whenever(keyToIdMap.get(task)).thenReturn(null)
        whenever(cache.allocateId()).thenReturn(1)

        assertThat(cache.findOrCreateId(task)).isEqualTo(1)
        verify(keyToIdMap).add(eq(task), eq(1))

        whenever(keyToIdMap.get(task)).thenReturn(2)
        assertThat(cache.findOrCreateId(task)).isEqualTo(2)
        verify(keyToIdMap, never()).add(eq(task), eq(2))
    }

    @Test
    fun getAfterCompleted() {
        assertThat(storeOnCache.getAfterCompleted(1)).isNull()
    }

    @Test
    fun markFileDirty() {
        val fileDirtyList: MutableList<Int> = ArrayList()
        val cache = spy(
            BreakpointStoreOnCache(
                SparseArray(),
                fileDirtyList,
                HashMap(),
                SparseArray(),
                ArrayList(),
                keyToIdMap
            )
        )

        assertThat(cache.markFileDirty(1)).isTrue()
        assertThat(fileDirtyList).containsExactly(1)

        assertThat(cache.markFileDirty(1)).isFalse()

        assertThat(cache.markFileDirty(2)).isTrue()
        assertThat(fileDirtyList).containsExactly(1, 2)
    }

    @Test
    fun markFileClear() {
        val fileDirtyList: MutableList<Int> = ArrayList()
        fileDirtyList.add(1)
        val cache = spy(
            BreakpointStoreOnCache(
                SparseArray(),
                fileDirtyList,
                HashMap(),
                SparseArray(),
                ArrayList(),
                keyToIdMap
            )
        )

        assertThat(cache.markFileClear(1)).isTrue()
        assertThat(fileDirtyList).isEmpty()

        assertThat(cache.markFileClear(2)).isFalse()
    }

    @Test
    fun isFileDirty() {
        val fileDirtyList: MutableList<Int> = ArrayList()
        fileDirtyList.add(1)
        val cache = spy(
            BreakpointStoreOnCache(
                SparseArray(),
                fileDirtyList,
                HashMap(),
                SparseArray(),
                ArrayList(),
                keyToIdMap
            )
        )

        assertThat(cache.isFileDirty(1)).isTrue()
        assertThat(cache.isFileDirty(2)).isFalse()
    }
}
