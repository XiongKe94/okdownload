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

package com.liulishuo.okdownload.core.download

import android.Manifest
import android.content.Context
import android.net.ConnectivityManager
import androidx.annotation.RestrictTo
import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.Util.ETAG
import com.liulishuo.okdownload.core.breakpoint.BlockInfo
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.breakpoint.DownloadStore
import com.liulishuo.okdownload.core.cause.ResumeFailedCause
import com.liulishuo.okdownload.core.connection.DownloadConnection
import com.liulishuo.okdownload.core.exception.NetworkPolicyException
import com.liulishuo.okdownload.core.exception.ResumeFailedException
import com.liulishuo.okdownload.core.exception.ServerCanceledException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.UnknownHostException
import java.util.regex.Pattern

open class DownloadStrategy {

    open fun resumeAvailableResponseCheck(
        connected: DownloadConnection.Connected,
        blockIndex: Int,
        info: BreakpointInfo
    ): ResumeAvailableResponseCheck = ResumeAvailableResponseCheck(connected, blockIndex, info)

    open fun determineBlockCount(task: DownloadTask, totalLength: Long): Int {
        task.setConnectionCount?.let { return it }

        if (totalLength < ONE_CONNECTION_UPPER_LIMIT) {
            return 1
        }

        if (totalLength < TWO_CONNECTION_UPPER_LIMIT) {
            return 2
        }

        if (totalLength < THREE_CONNECTION_UPPER_LIMIT) {
            return 3
        }

        if (totalLength < FOUR_CONNECTION_UPPER_LIMIT) {
            return 4
        }

        return 5
    }

    open fun reuseIdledSameInfoThresholdBytes(): Long = 10240

    // this case meet only if there are another info task is idle and is the same after
    // this task has filename.
    open fun inspectAnotherSameInfo(
        task: DownloadTask, info: BreakpointInfo,
        instanceLength: Long
    ): Boolean {
        if (!task.isFilenameFromResponse) return false

        val store = OkDownload.with().breakpointStore
        val anotherInfo = store.findAnotherInfoFromCompare(task, info) ?: return false

        store.remove(anotherInfo.id)

        if (anotherInfo.totalOffset <=
            OkDownload.with().downloadStrategy.reuseIdledSameInfoThresholdBytes()
        ) {
            return false
        }

        if (anotherInfo.etag != null && anotherInfo.etag != info.etag) {
            return false
        }

        if (anotherInfo.totalLength != instanceLength) {
            return false
        }

        val anotherFile = anotherInfo.file
        if (anotherFile == null || !anotherFile.exists()) return false

        info.reuseBlocks(anotherInfo)

        Util.d(TAG, "Reuse another same info: $info")
        return true
    }

    open fun isUseMultiBlock(isAcceptRange: Boolean): Boolean {
        // output stream not support seek
        if (!OkDownload.with().outputStreamFactory.supportSeek()) return false

        //  support range
        return isAcceptRange
    }

    open fun inspectFilenameFromResume(filenameOnStore: String, task: DownloadTask) {
        val filename = task.filename
        if (Util.isEmpty(filename)) {
            task.filenameHolder.set(filenameOnStore)
        }
    }

    @Throws(IOException::class)
    open fun validFilenameFromResponse(
        responseFileName: String?,
        task: DownloadTask,
        info: BreakpointInfo
    ) {
        if (Util.isEmpty(task.filename)) {
            val filename = determineFilename(responseFileName, task)

            // Double check avoid changed by other block.
            if (Util.isEmpty(task.filename)) {
                synchronized(task) {
                    if (Util.isEmpty(task.filename)) {
                        task.filenameHolder.set(filename)
                        info.filenameHolder.set(filename)
                    }
                }
            }
        }
    }

    @Throws(IOException::class)
    protected open fun determineFilename(responseFileName: String?, task: DownloadTask): String {
        if (responseFileName.isNullOrEmpty()) {
            val url = task.url
            val m = TMP_FILE_NAME_PATTERN.matcher(url)
            var filename: String? = null
            while (m.find()) {
                filename = m.group(1)
            }

            if (Util.isEmpty(filename)) {
                filename = Util.md5(url)
            }

            if (filename == null) {
                throw IOException("Can't find valid filename.")
            }

            return filename
        }

        return responseFileName
    }

    /**
     * @return `true` success valid filename from store.
     */
    open fun validFilenameFromStore(task: DownloadTask): Boolean {
        val filename = OkDownload.with().breakpointStore.getResponseFilename(task.url)
            ?: return false

        task.filenameHolder.set(filename)
        return true
    }

    /**
     * Valid info for `task` on completed state.
     */
    open fun validInfoOnCompleted(task: DownloadTask, store: DownloadStore) {
        var info = store.getAfterCompleted(task.id)
        if (info == null) {
            info = BreakpointInfo(task.id, task.url, task.parentFile, task.filename)
            val size: Long
            if (Util.isUriContentScheme(task.uri)) {
                size = Util.getSizeFromContentUri(task.uri)
            } else {
                val file = task.file
                if (file == null) {
                    size = 0
                    Util.w(TAG, "file is not ready on valid info for task on complete state $task")
                } else {
                    size = file.length()
                }
            }
            info.addBlock(BlockInfo(0, size, size))
        }
        DownloadTask.TaskHideWrapper.setBreakpointInfo(task, info)
    }

    class FilenameHolder {
        @Volatile
        private var filename: String? = null

        val isFilenameProvidedByConstruct: Boolean

        constructor() {
            isFilenameProvidedByConstruct = false
        }

        constructor(filename: String) {
            this.filename = filename
            isFilenameProvidedByConstruct = true
        }

        @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
        fun set(filename: String) {
            this.filename = filename
        }

        fun get(): String? = filename

        override fun equals(other: Any?): Boolean {
            if (this === other) return true

            if (other is FilenameHolder) {
                val filename = filename
                return if (filename == null) {
                    other.filename == null
                } else {
                    filename == other.filename
                }
            }

            return false
        }

        override fun hashCode(): Int = filename?.hashCode() ?: 0
    }

    open class ResumeAvailableResponseCheck(
        private val connected: DownloadConnection.Connected,
        private val blockIndex: Int,
        private val info: BreakpointInfo
    ) {
        @Throws(IOException::class)
        open fun inspect() {
            val blockInfo = info.getBlock(blockIndex)
            val code = connected.getResponseCode()
            val newEtag = connected.getResponseHeaderField(ETAG)

            // A 200 answers a range request with the whole file. For a block that doesn't start at
            // byte 0 (e.g. a multi-block breakpoint migrated from 1.x) writing it into this block's
            // range would corrupt the file, so restart from the beginning instead.
            if (code == HttpURLConnection.HTTP_OK && blockInfo.rangeLeft > 0L) {
                throw ResumeFailedException(ResumeFailedCause.RESPONSE_RANGE_NOT_SUPPORTED)
            }

            val resumeFailedCause = OkDownload.with().downloadStrategy
                .getPreconditionFailedCause(code, blockInfo.currentOffset != 0L, info, newEtag)
            if (resumeFailedCause != null) {
                // resume failed, relaunch from beginning.
                throw ResumeFailedException(resumeFailedCause)
            }

            val isServerCancelled = OkDownload.with().downloadStrategy
                .isServerCanceled(code, blockInfo.currentOffset != 0L)
            if (isServerCancelled) {
                // server cancelled, end task.
                throw ServerCanceledException(code, blockInfo.currentOffset)
            }
        }
    }

    open fun getPreconditionFailedCause(
        responseCode: Int,
        isAlreadyProceed: Boolean,
        info: BreakpointInfo,
        responseEtag: String?
    ): ResumeFailedCause? {
        val localEtag = info.etag
        if (responseCode == HttpURLConnection.HTTP_PRECON_FAILED) {
            return ResumeFailedCause.RESPONSE_PRECONDITION_FAILED
        }

        // upstream #258: an etag change only matters when there is local data to resume, a
        // fresh download (nothing proceeded yet) just adopts the new etag.
        if (isAlreadyProceed && !Util.isEmpty(localEtag) && !Util.isEmpty(responseEtag) &&
            responseEtag != localEtag
        ) {
            // etag changed.
            // also etag changed is relate to HTTP_PRECON_FAILED
            return ResumeFailedCause.RESPONSE_ETAG_CHANGED
        }

        if (responseCode == HttpURLConnection.HTTP_CREATED && isAlreadyProceed) {
            // The request has been fulfilled and has resulted in one or more new resources
            // being created.
            // mark this case is precondition failed for
            // 1. checkout whether accept partial
            // 2. 201 means new resources so range must be from beginning otherwise it can't
            // match local range.
            return ResumeFailedCause.RESPONSE_CREATED_RANGE_NOT_FROM_0
        }

        if (responseCode == HttpURLConnection.HTTP_RESET && isAlreadyProceed) {
            return ResumeFailedCause.RESPONSE_RESET_RANGE_NOT_FROM_0
        }

        if (responseCode == HttpURLConnection.HTTP_OK && isAlreadyProceed) {
            // upstream #287 #175: the server ignored the Range header, so the breakpoint can't be
            // resumed; restart from the beginning instead of failing as server-canceled forever.
            return ResumeFailedCause.RESPONSE_RANGE_NOT_SUPPORTED
        }

        return null
    }

    open fun isServerCanceled(responseCode: Int, isAlreadyProceed: Boolean): Boolean {
        if (responseCode != HttpURLConnection.HTTP_PARTIAL &&
            responseCode != HttpURLConnection.HTTP_OK
        ) {
            return true
        }

        if (responseCode == HttpURLConnection.HTTP_OK && isAlreadyProceed) {
            return true
        }

        return false
    }

    @VisibleForTesting
    var isHasAccessNetworkStatePermission: Boolean? = null
    private var manager: ConnectivityManager? = null

    @Throws(UnknownHostException::class)
    open fun inspectNetworkAvailable() {
        if (isHasAccessNetworkStatePermission == null) {
            isHasAccessNetworkStatePermission =
                Util.checkPermission(Manifest.permission.ACCESS_NETWORK_STATE)
        }

        // no permission will not check network available case.
        if (!isHasAccessNetworkStatePermission!!) return

        if (manager == null) {
            manager = OkDownload.with().context
                .getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager?
        }

        if (!Util.isNetworkAvailable(manager)) {
            throw UnknownHostException("network is not available!")
        }
    }

    @Throws(IOException::class)
    open fun inspectNetworkOnWifi(task: DownloadTask) {
        if (isHasAccessNetworkStatePermission == null) {
            isHasAccessNetworkStatePermission =
                Util.checkPermission(Manifest.permission.ACCESS_NETWORK_STATE)
        }

        if (!task.isWifiRequired) return

        if (!isHasAccessNetworkStatePermission!!) {
            throw IOException(
                "required for access network state but don't have the " +
                    "permission of Manifest.permission.ACCESS_NETWORK_STATE, please declare this " +
                    "permission first on your AndroidManifest, so we can handle the case of " +
                    "downloading required wifi state."
            )
        }

        if (manager == null) {
            manager = OkDownload.with().context
                .getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager?
        }

        if (Util.isNetworkNotOnWifiType(manager)) {
            throw NetworkPolicyException()
        }
    }

    private companion object {
        private const val TAG = "DownloadStrategy"

        // 1 connection: [0, 1MB)
        private const val ONE_CONNECTION_UPPER_LIMIT = 1024 * 1024L // 1MiB

        // 2 connection: [1MB, 5MB)
        private const val TWO_CONNECTION_UPPER_LIMIT = 5 * 1024 * 1024L // 5MiB

        // 3 connection: [5MB, 50MB)
        private const val THREE_CONNECTION_UPPER_LIMIT = 50 * 1024 * 1024L // 50MiB

        // 4 connection: [50MB, 100MB)
        private const val FOUR_CONNECTION_UPPER_LIMIT = 100 * 1024 * 1024L // 100MiB

        private val TMP_FILE_NAME_PATTERN = Pattern.compile(".*\\\\|/([^\\\\|/|?]*)\\??")
    }
}
