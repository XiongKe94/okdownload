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

package com.liulishuo.okdownload

import android.content.ContentResolver
import android.net.Uri
import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import java.io.File

object StatusUtil {

    fun isSameTaskPendingOrRunning(task: DownloadTask): Boolean =
        OkDownload.with().downloadDispatcher.findSameTask(task) != null

    fun getStatus(task: DownloadTask): Status {
        val status = isCompletedOrUnknown(task)
        if (status == Status.COMPLETED) return Status.COMPLETED

        val dispatcher = OkDownload.with().downloadDispatcher

        if (dispatcher.isPending(task)) return Status.PENDING
        if (dispatcher.isRunning(task)) return Status.RUNNING

        return status
    }

    fun getStatus(url: String, parentPath: String, filename: String?): Status =
        getStatus(createFinder(url, parentPath, filename))

    fun isCompleted(task: DownloadTask): Boolean = isCompletedOrUnknown(task) == Status.COMPLETED

    fun isCompletedOrUnknown(task: DownloadTask): Status {
        val store = OkDownload.with().breakpointStore
        val info = store[task.id]

        var filename = task.filename
        val parentFile = task.parentFile
        val targetFile = task.file

        if (info != null) {
            val infoFile = info.file
            if (!info.isChunked && info.totalLength <= 0) {
                return Status.UNKNOWN
            } else if (targetFile != null && targetFile == infoFile &&
                isFileExist(task, targetFile) &&
                info.totalOffset == info.totalLength
            ) {
                return Status.COMPLETED
            } else if (filename == null && infoFile != null && isFileExist(task, infoFile)) {
                return Status.IDLE
            } else if (targetFile != null && targetFile == infoFile &&
                isFileExist(task, targetFile)
            ) {
                return Status.IDLE
            }
        } else if (store.isOnlyMemoryCache || store.isFileDirty(task.id)) {
            return Status.UNKNOWN
        } else if (targetFile != null && isFileExist(task, targetFile)) {
            return Status.COMPLETED
        } else {
            filename = store.getResponseFilename(task.url)
            if (filename != null && isFileExist(task, File(parentFile, filename))) {
                return Status.COMPLETED
            }
        }

        return Status.UNKNOWN
    }

    /**
     * upstream #90: a content:// task has no real [File] behind it, so `File.exists()` is always
     * `false` there; ask the content resolver for the size instead.
     */
    private fun isFileExist(task: DownloadTask, file: File): Boolean {
        // the uri can be null for mocked tasks, so check the scheme defensively.
        val uri: Uri? = task.uri
        if (uri?.scheme != ContentResolver.SCHEME_CONTENT) return file.exists()

        return try {
            Util.getSizeFromContentUri(uri) > 0
        } catch (e: Exception) {
            Util.w("StatusUtil", "can't get size from content uri $uri: $e")
            false
        }
    }

    fun isCompleted(url: String, parentPath: String, filename: String?): Boolean =
        isCompleted(createFinder(url, parentPath, filename))

    fun getCurrentInfo(url: String, parentPath: String, filename: String?): BreakpointInfo? =
        getCurrentInfo(createFinder(url, parentPath, filename))

    fun getCurrentInfo(task: DownloadTask): BreakpointInfo? {
        val store = OkDownload.with().breakpointStore
        val id = store.findOrCreateId(task)

        val info = store[id]

        return info?.copy()
    }

    @VisibleForTesting
    fun createFinder(url: String, parentPath: String, filename: String?): DownloadTask =
        DownloadTask.Builder(url, parentPath, filename).build()

    enum class Status {
        PENDING,
        RUNNING,
        COMPLETED,
        IDLE,

        // may completed, but no filename can't ensure.
        UNKNOWN
    }
}
