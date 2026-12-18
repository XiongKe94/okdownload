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
import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.core.IdentifiedTask
import com.liulishuo.okdownload.core.cause.EndCause
import java.io.IOException

class BreakpointStoreOnCache : DownloadStore {
    private val storedInfos: SparseArray<BreakpointInfo>
    private val responseFilenameMap: HashMap<String, String>

    private val keyToIdMap: KeyToIdMap

    private val unStoredTasks: SparseArray<IdentifiedTask>
    private val sortedOccupiedIds: MutableList<Int>
    private val fileDirtyList: MutableList<Int>

    constructor() : this(SparseArray<BreakpointInfo>(), ArrayList<Int>(), HashMap<String, String>())

    @VisibleForTesting
    constructor(
        storedInfos: SparseArray<BreakpointInfo>,
        fileDirtyList: MutableList<Int>,
        responseFilenameMap: HashMap<String, String>,
        unStoredTasks: SparseArray<IdentifiedTask>,
        sortedOccupiedIds: MutableList<Int>,
        keyToIdMap: KeyToIdMap
    ) {
        this.unStoredTasks = unStoredTasks
        this.fileDirtyList = fileDirtyList
        this.storedInfos = storedInfos
        this.responseFilenameMap = responseFilenameMap
        this.sortedOccupiedIds = sortedOccupiedIds
        this.keyToIdMap = keyToIdMap
    }

    constructor(
        storedInfos: SparseArray<BreakpointInfo>,
        fileDirtyList: MutableList<Int>,
        responseFilenameMap: HashMap<String, String>
    ) {
        this.unStoredTasks = SparseArray()
        this.storedInfos = storedInfos
        this.fileDirtyList = fileDirtyList
        this.responseFilenameMap = responseFilenameMap
        this.keyToIdMap = KeyToIdMap()

        val count = storedInfos.size()

        sortedOccupiedIds = ArrayList(count)
        for (i in 0 until count) {
            sortedOccupiedIds.add(storedInfos.valueAt(i).id)
        }
        sortedOccupiedIds.sort()
    }

    override fun get(id: Int): BreakpointInfo? = storedInfos.get(id)

    override fun createAndInsert(task: DownloadTask): BreakpointInfo {
        val id = task.id

        val newInfo = BreakpointInfo(id, task.url, task.parentFile, task.filename)
        synchronized(this) {
            storedInfos.put(id, newInfo)
            unStoredTasks.remove(id)
        }
        return newInfo
    }

    override fun onTaskStart(id: Int) {}

    @Throws(IOException::class)
    override fun onSyncToFilesystemSuccess(
        info: BreakpointInfo, blockIndex: Int,
        increaseLength: Long
    ) {
        val onCacheOne = storedInfos.get(info.id)
        if (info !== onCacheOne) throw IOException("Info not on store!")

        onCacheOne.getBlock(blockIndex).increaseCurrentOffset(increaseLength)
    }

    override fun update(breakpointInfo: BreakpointInfo): Boolean {
        val filename = breakpointInfo.filename
        if (breakpointInfo.isTaskOnlyProvidedParentPath && filename != null) {
            responseFilenameMap[breakpointInfo.url] = filename
        }

        val onCacheOne = storedInfos.get(breakpointInfo.id)
        if (onCacheOne != null) {
            if (onCacheOne === breakpointInfo) return true

            // replace
            synchronized(this) {
                storedInfos.put(breakpointInfo.id, breakpointInfo.copy())
            }
            return true
        }

        return false
    }

    override fun onTaskEnd(id: Int, cause: EndCause, exception: Exception?) {
        if (cause == EndCause.COMPLETED) {
            remove(id)
        }
    }

    override fun getAfterCompleted(id: Int): BreakpointInfo? = null

    override fun markFileDirty(id: Int): Boolean {
        if (!fileDirtyList.contains(id)) {
            synchronized(fileDirtyList) {
                if (!fileDirtyList.contains(id)) {
                    fileDirtyList.add(id)
                    return true
                }
            }
        }
        return false
    }

    override fun markFileClear(id: Int): Boolean {
        synchronized(fileDirtyList) {
            return fileDirtyList.remove(id)
        }
    }

    @Synchronized
    override fun remove(id: Int) {
        storedInfos.remove(id)
        if (unStoredTasks.get(id) == null) sortedOccupiedIds.remove(id)
        keyToIdMap.remove(id)
    }

    @Synchronized
    override fun findOrCreateId(task: DownloadTask): Int {
        val candidate = keyToIdMap.get(task)
        if (candidate != null) return candidate

        val size = storedInfos.size()
        for (i in 0 until size) {
            val info = storedInfos.valueAt(i)
            if (info != null && info.isSameFrom(task)) {
                return info.id
            }
        }

        val unStoredSize = unStoredTasks.size()
        for (i in 0 until unStoredSize) {
            val another = unStoredTasks.valueAt(i) ?: continue
            if (another.compareIgnoreId(task)) return another.id
        }

        val id = allocateId()
        unStoredTasks.put(id, task.mock(id))
        keyToIdMap.add(task, id)
        return id
    }

    // info maybe turn to equal to another one after get filename from response.
    override fun findAnotherInfoFromCompare(
        task: DownloadTask,
        ignored: BreakpointInfo
    ): BreakpointInfo? {
        val clonedMap: SparseArray<BreakpointInfo>
        synchronized(this) {
            clonedMap = storedInfos.clone()
        }
        val size = clonedMap.size()
        for (i in 0 until size) {
            val info = clonedMap.valueAt(i)
            if (info === ignored) continue

            if (info.isSameFrom(task)) {
                return info
            }
        }

        return null
    }

    override val isOnlyMemoryCache: Boolean
        get() = true

    override fun isFileDirty(id: Int): Boolean = fileDirtyList.contains(id)

    override fun getResponseFilename(url: String): String? = responseFilenameMap[url]

    @VisibleForTesting
    @Synchronized
    fun allocateId(): Int {
        var newId = 0

        var index = 0

        var preId = 0
        var curId: Int

        for (i in sortedOccupiedIds.indices) {
            val curIdObj: Int? = sortedOccupiedIds[i]
            if (curIdObj == null) {
                index = i
                newId = preId + 1
                break
            }

            curId = curIdObj
            if (preId == 0) {
                if (curId != FIRST_ID) {
                    newId = FIRST_ID
                    index = 0
                    break
                }
                preId = curId
                continue
            }

            if (curId != preId + 1) {
                newId = preId + 1
                index = i
                break
            }

            preId = curId
        }

        if (newId == 0) {
            if (sortedOccupiedIds.isEmpty()) {
                newId = FIRST_ID
            } else {
                newId = sortedOccupiedIds[sortedOccupiedIds.size - 1] + 1
                index = sortedOccupiedIds.size
            }
        }

        sortedOccupiedIds.add(index, newId)

        return newId
    }

    companion object {
        const val FIRST_ID = 1
    }
}
