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

import androidx.annotation.RestrictTo
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.download.DownloadStrategy
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

class BreakpointInfo {
    val id: Int
    val url: String
    var etag: String? = null

    val parentFile: File
    private var targetFile: File? = null
    val filenameHolder: DownloadStrategy.FilenameHolder

    // upstream #350 #143: mutated on the download thread while listeners read it on other threads.
    private val blockInfoList: MutableList<BlockInfo>

    @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    val isTaskOnlyProvidedParentPath: Boolean

    var isChunked: Boolean = false
        get() = field

    constructor(id: Int, url: String, parentFile: File, filename: String?) {
        this.id = id
        this.url = url
        this.parentFile = parentFile
        this.blockInfoList = CopyOnWriteArrayList()

        if (Util.isEmpty(filename)) {
            filenameHolder = DownloadStrategy.FilenameHolder()
            isTaskOnlyProvidedParentPath = true
        } else {
            filenameHolder = DownloadStrategy.FilenameHolder(filename!!)
            isTaskOnlyProvidedParentPath = false
            targetFile = File(parentFile, filename)
        }
    }

    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    constructor(
        id: Int, url: String, parentFile: File,
        filename: String?, taskOnlyProvidedParentPath: Boolean
    ) {
        this.id = id
        this.url = url
        this.parentFile = parentFile
        this.blockInfoList = CopyOnWriteArrayList()

        filenameHolder = if (Util.isEmpty(filename)) {
            DownloadStrategy.FilenameHolder()
        } else {
            DownloadStrategy.FilenameHolder(filename!!)
        }

        this.isTaskOnlyProvidedParentPath = taskOnlyProvidedParentPath
    }

    fun addBlock(blockInfo: BlockInfo) {
        blockInfoList.add(blockInfo)
    }

    fun isLastBlock(blockIndex: Int): Boolean = blockIndex == blockInfoList.size - 1

    val isSingleBlock: Boolean get() = blockInfoList.size == 1

    fun getBlock(blockIndex: Int): BlockInfo = blockInfoList[blockIndex]

    fun resetInfo() {
        blockInfoList.clear()
        etag = null
    }

    fun resetBlockInfos() {
        blockInfoList.clear()
    }

    val blockCount: Int get() = blockInfoList.size

    val totalOffset: Long
        get() {
            var offset = 0L
            val blocks = blockInfoList.toTypedArray()
            for (block in blocks) {
                offset += block.currentOffset
            }
            return offset
        }

    val totalLength: Long
        get() {
            if (isChunked) return totalOffset

            var length = 0L
            val blocks = blockInfoList.toTypedArray()
            for (block in blocks) {
                length += block.contentLength
            }

            return length
        }

    val filename: String? get() = filenameHolder.get()

    val file: File?
        get() {
            val filename = filenameHolder.get() ?: return null
            if (targetFile == null) targetFile = File(parentFile, filename)

            return targetFile
        }

    fun copy(): BreakpointInfo {
        val info = BreakpointInfo(
            id, url, parentFile, filenameHolder.get(),
            isTaskOnlyProvidedParentPath
        )
        info.isChunked = isChunked
        for (blockInfo in blockInfoList) {
            info.blockInfoList.add(blockInfo.copy())
        }
        return info
    }

    fun copyWithReplaceId(replaceId: Int): BreakpointInfo {
        val info = BreakpointInfo(
            replaceId, url, parentFile,
            filenameHolder.get(), isTaskOnlyProvidedParentPath
        )
        info.isChunked = isChunked
        for (blockInfo in blockInfoList) {
            info.blockInfoList.add(blockInfo.copy())
        }
        return info
    }

    fun reuseBlocks(info: BreakpointInfo) {
        blockInfoList.clear()
        blockInfoList.addAll(info.blockInfoList)
    }

    /**
     * You can use this method to replace url for using breakpoint info from another task.
     */
    fun copyWithReplaceIdAndUrl(replaceId: Int, newUrl: String): BreakpointInfo {
        val info = BreakpointInfo(
            replaceId, newUrl, parentFile,
            filenameHolder.get(), isTaskOnlyProvidedParentPath
        )
        info.isChunked = isChunked
        for (blockInfo in blockInfoList) {
            info.blockInfoList.add(blockInfo.copy())
        }
        return info
    }

    fun isSameFrom(task: DownloadTask): Boolean {
        if (parentFile != task.parentFile) {
            return false
        }

        if (url != task.url) return false

        val otherFilename = task.filename
        if (otherFilename != null && otherFilename == filenameHolder.get()) return true

        if (isTaskOnlyProvidedParentPath) {
            // filename is provided by response.
            if (!task.isFilenameFromResponse) return false

            return otherFilename == null || otherFilename == filenameHolder.get()
        }

        return false
    }

    override fun toString(): String =
        "id[$id] url[$url] etag[$etag] taskOnlyProvidedParentPath[$isTaskOnlyProvidedParentPath]" +
            " parent path[$parentFile] filename[${filenameHolder.get()}]" +
            " block(s):$blockInfoList"
}
