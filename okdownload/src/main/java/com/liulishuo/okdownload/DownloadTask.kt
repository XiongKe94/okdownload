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

import android.net.Uri
import android.util.SparseArray
import androidx.annotation.IntRange
import androidx.annotation.RestrictTo
import com.liulishuo.okdownload.core.IdentifiedTask
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.download.DownloadStrategy
import java.io.File
import java.util.concurrent.atomic.AtomicLong

/**
 * A DownloadTask is just for download one file from one url, you can customize its profile through
 * [Builder] and store temporary data through [tag] or
 * [addTag], also you can get state or its breakpoint data from
 * [OkDownload.breakpointStore] with [id], and it's very welcome to use
 * [StatusUtil] to help you more convenient to get its status stored on database with task's
 * [id].
 */
class DownloadTask(
    url: String,
    uri: Uri,
    /**
     * The priority of the task, more larger means less time waiting to download.
     */
    val priority: Int,
    /**
     * The bytes of buffer once read from response input-stream.
     */
    val readBufferSize: Int,
    /**
     * The bytes of the buffer size on BufferedOutputStream.
     */
    val flushBufferSize: Int,
    /**
     * The bytes of the buffer size before sync to the disk.
     */
    val syncBufferSize: Int,
    /**
     * The interval milliseconds of the sync buffer.
     */
    val syncBufferIntervalMills: Int,
    /**
     * Whether all callbacks callback to the UI thread automatically.
     */
    val isAutoCallbackToUIThread: Boolean,
    /**
     * The minimum interval milliseconds of progress callbacks.
     */
    val minIntervalMillisCallbackProcess: Int,
    /**
     * You custom request header map files for this task. `null` if you isn't add any
     * header fields for this task.
     *
     * @see Builder.addHeader
     * @see Builder.setHeaderMapFields
     */
    val headerMapFields: Map<String, List<String>>?,
    filename: String?,
    /**
     * Whether pass this task with completed callback directly if this task has already completed.
     */
    val isPassIfAlreadyCompleted: Boolean,
    /**
     * Whether wifi required for proceed this task, `true` if this task only can download on the
     * Wifi network type.
     */
    val isWifiRequired: Boolean,
    filenameFromResponse: Boolean?,
    /**
     * The connection count you have been set through [Builder.setConnectionCount].
     */
    val setConnectionCount: Int?,
    /**
     * Whether need to pre-allocate length for the file to it's instant-length from trial
     * connection you set through [Builder.setPreAllocateLength].
     */
    val setPreAllocateLength: Boolean?
) : IdentifiedTask(), Comparable<DownloadTask> {

    /**
     * This id can be used on [com.liulishuo.okdownload.core.breakpoint.BreakpointStore]
     */
    override val id: Int

    /**
     * The url for this task.
     */
    override val url: String = url

    /**
     * The uri to store download data.
     */
    val uri: Uri = uri

    private var breakpointInfo: BreakpointInfo? = null

    /**
     * The listener is used for listen the whole lifecycle of the task.
     */
    @Volatile
    lateinit var listener: DownloadListener
        private set

    /** The [listener], or `null` while the task has not been enqueued/executed yet. */
    val listenerOrNull: DownloadListener?
        get() = if (::listener.isInitialized) listener else null

    @Volatile
    private var keyTagMap: SparseArray<Any?>? = null

    /**
     * The tag save on this task object reference.
     */
    var tag: Any? = null

    private val lastCallbackProcessTimestamp: AtomicLong = AtomicLong()

    /**
     * Whether the filename is from response rather than provided by user directly.
     *
     * `true` is the filename will assigned from response header.
     */
    val isFilenameFromResponse: Boolean

    val filenameHolder: DownloadStrategy.FilenameHolder

    override val providedPathFile: File

    private val directoryFile: File

    private var targetFile: File? = null

    var redirectLocation: String? = null

    init {
        var filename = filename
        var filenameFromResponse = filenameFromResponse
        val directoryFile: File

        if (Util.isUriFileScheme(uri)) {
            val file = File(uri.path!!)
            if (filenameFromResponse != null) {
                if (filenameFromResponse) {
                    // filename must from response.
                    if (file.exists() && file.isFile) {
                        // it have already provided file for it.
                        throw IllegalArgumentException(
                            "If you want filename from " +
                                "response please make sure you provide path is directory " +
                                file.path
                        )
                    }

                    if (!Util.isEmpty(filename)) {
                        Util.w(
                            "DownloadTask", "Discard filename[" + filename +
                                "] because you set filenameFromResponse=true"
                        )
                        filename = null
                    }

                    directoryFile = file
                } else {
                    // filename must not from response.
                    if (file.exists() && file.isDirectory && Util.isEmpty(filename)) {
                        // is directory but filename isn't provided.
                        // not valid filename found.
                        throw IllegalArgumentException(
                            "If you don't want filename from" +
                                " response please make sure you have already provided valid " +
                                "filename or not directory path " + file.path
                        )
                    }

                    if (Util.isEmpty(filename)) {
                        filename = file.name
                        directoryFile = Util.getParentFile(file)
                    } else {
                        directoryFile = file
                    }
                }
            } else if (file.exists() && file.isDirectory) {
                filenameFromResponse = true
                directoryFile = file
            } else {
                // not exist or is file.
                filenameFromResponse = false

                if (file.exists()) {
                    // is file
                    if (!Util.isEmpty(filename) && file.name != filename) {
                        throw IllegalArgumentException("Uri already provided filename!")
                    }
                    filename = file.name
                    directoryFile = Util.getParentFile(file)
                } else {
                    // not exist
                    if (Util.isEmpty(filename)) {
                        // filename is not provided, so we use the filename on path
                        filename = file.name
                        directoryFile = Util.getParentFile(file)
                    } else {
                        // filename is provided, so the path on file is directory
                        directoryFile = file
                    }
                }
            }

            this.isFilenameFromResponse = filenameFromResponse
        } else {
            this.isFilenameFromResponse = false
            directoryFile = File(uri.path!!)
        }
        this.directoryFile = directoryFile

        if (Util.isEmpty(filename)) {
            filenameHolder = DownloadStrategy.FilenameHolder()
            providedPathFile = directoryFile
        } else {
            filenameHolder = DownloadStrategy.FilenameHolder(filename!!)
            val targetFile = File(directoryFile, filename)
            this.targetFile = targetFile
            providedPathFile = targetFile
        }

        this.id = OkDownload.with().breakpointStore.findOrCreateId(this)
    }

    /**
     * The filename of the file to store download data.
     *
     * `null` if you not provided it and okdownload isn't get response yet.
     */
    override val filename: String?
        get() = filenameHolder.get()

    /**
     * The parent path of the file store downloaded data.
     *
     * If the scheme of Uri isn't 'file' this value would be just a signal, not means real
     * parent-file.
     */
    override val parentFile: File
        get() = directoryFile

    /**
     * The file which is used for storing downloaded data.
     *
     * If the scheme of Uri isn't 'file' this value would be just a signal, not means real file.
     *
     * `null` is there isn't filename found yet for the file of this task.
     */
    val file: File?
        get() {
            val filename = filenameHolder.get() ?: return null
            if (targetFile == null) targetFile = File(directoryFile, filename)

            return targetFile
        }

    /**
     * The connection count is effect on this task.
     */
    val connectionCount: Int
        get() = breakpointInfo?.blockCount ?: 0

    /**
     * Get the tag with its `key`, which you set through [addTag].
     *
     * @param key the key is identify the tag.
     * @return the tag with the `key`.
     */
    fun getTag(key: Int): Any? = keyTagMap?.get(key)

    /**
     * The breakpoint info of this task.
     *
     * `null` Only if there isn't any info for this task yet, otherwise you can get
     * the info for the task.
     */
    val info: BreakpointInfo?
        get() {
            if (breakpointInfo == null) breakpointInfo = OkDownload.with().breakpointStore[id]
            return breakpointInfo
        }

    /**
     * Add the `tag` identify with the `key` you can use it through [getTag]
     *
     * @param key   the identify of the tag.
     * @param value the value of the tag.
     */
    @Synchronized
    fun addTag(key: Int, value: Any?): DownloadTask {
        if (keyTagMap == null) {
            synchronized(this) {
                if (keyTagMap == null) keyTagMap = SparseArray()
            }
        }

        keyTagMap!!.put(key, value)
        return this
    }

    /**
     * Remove the tag with the `key` what you set through [addTag].
     *
     * @param key the key of the tag.
     */
    @Synchronized
    fun removeTag(key: Int) {
        keyTagMap?.remove(key)
    }

    /**
     * Remove the tag you set through [tag].
     */
    @Synchronized
    fun removeTag() {
        tag = null
    }

    /**
     * Replace the origin listener on this task reference.
     *
     * @param listener the new listener for this task reference.
     */
    fun replaceListener(listener: DownloadListener) {
        this.listener = listener
    }

    /**
     * Enqueue the task with the `listener` to the downloader dispatcher, what means it will
     * be run when resource is available and on the dispatcher thread pool.
     *
     * If there are more than one task need to enqueue please using
     * [DownloadTask.enqueue] with an array instead, because the performance is
     * optimized to handle bunch of tasks enqueue.
     *
     * @param listener the listener is used for listen the whole lifecycle of the task.
     */
    fun enqueue(listener: DownloadListener) {
        this.listener = listener
        OkDownload.with().downloadDispatcher.enqueue(this)
    }

    /**
     * Execute the task with the `listener` on the invoke thread.
     *
     * @param listener the listener is used for listen the whole lifecycle of the task.
     */
    fun execute(listener: DownloadListener) {
        this.listener = listener
        OkDownload.with().downloadDispatcher.execute(this)
    }

    /**
     * Cancel the current task, if there is another same id task, it would be canceled too.
     *
     * If the task is canceled all resourced about this task will be recycled.
     *
     * If there are more than one task need to cancel, please using [DownloadTask.cancel] with
     * an array instead, because the performance is optimized to handle bunch of tasks cancel.
     */
    fun cancel() {
        OkDownload.with().downloadDispatcher.cancel(this)
    }

    fun toBuilder(anotherUrl: String, anotherUri: Uri): Builder {
        val builder = Builder(anotherUrl, anotherUri)
            .setPriority(priority)
            .setReadBufferSize(readBufferSize)
            .setFlushBufferSize(flushBufferSize)
            .setSyncBufferSize(syncBufferSize)
            .setSyncBufferIntervalMillis(syncBufferIntervalMills)
            .setAutoCallbackToUIThread(isAutoCallbackToUIThread)
            .setMinIntervalMillisCallbackProcess(minIntervalMillisCallbackProcess)
            .setHeaderMapFields(headerMapFields)
            .setPassIfAlreadyCompleted(isPassIfAlreadyCompleted)

        // check whether the filename is special set from method.
        if (Util.isUriFileScheme(anotherUri) && // only if another uri is file-scheme
            !File(anotherUri.path!!).isFile && // another uri is not file already
            Util.isUriFileScheme(uri) && // only if uri is file-scheme
            // only if filename is provided and not provided through uri
            filenameHolder.get() != null &&
            File(uri.path!!).name != filenameHolder.get()
        ) {
            builder.setFilename(filenameHolder.get())
        }

        return builder
    }

    fun toBuilder(): Builder = toBuilder(url, uri)

    /**
     * Copy tags from another task.
     *
     * @param oldTask the task will provide its tags
     */
    fun setTags(oldTask: DownloadTask) {
        tag = oldTask.tag
        keyTagMap = oldTask.keyTagMap
    }

    override fun compareTo(other: DownloadTask): Int = other.priority - priority

    /**
     * The builder of download task.
     */
    class Builder {
        val url: String
        val uri: Uri

        @Volatile
        private var headerMapFields: Map<String, List<String>>? = null

        // More larger more high.
        private var priority = 0
        private var readBufferSize = DEFAULT_READ_BUFFER_SIZE
        private var flushBufferSize = DEFAULT_FLUSH_BUFFER_SIZE
        private var syncBufferSize = DEFAULT_SYNC_BUFFER_SIZE
        private var syncBufferIntervalMillis = DEFAULT_SYNC_BUFFER_INTERVAL_MILLIS
        private var autoCallbackToUIThread = DEFAULT_AUTO_CALLBACK_TO_UI_THREAD
        private var minIntervalMillisCallbackProcess = DEFAULT_MIN_INTERVAL_MILLIS_CALLBACK_PROCESS
        private var filename: String? = null

        /**
         * if this task has already completed judged by
         * [StatusUtil.isCompleted], callback completed directly instead
         * of start download.
         */
        private var passIfAlreadyCompleted = DEFAULT_PASS_IF_ALREADY_COMPLETED
        private var isWifiRequired = DEFAULT_IS_WIFI_REQUIRED
        private var isFilenameFromResponse: Boolean? = null
        private var connectionCount: Int? = null
        private var isPreAllocateLength: Boolean? = null

        /**
         * Create the task builder through `url` and the file's parent path and the filename.
         *
         * @param url        the url for the task.
         * @param parentPath the parent path of the file for store download data.
         * @param filename   the filename of the file for store download data.
         */
        constructor(url: String, parentPath: String, filename: String?) :
            this(url, Uri.fromFile(File(parentPath))) {
            if (Util.isEmpty(filename)) {
                this.isFilenameFromResponse = true
            } else {
                this.filename = filename
            }
        }

        /**
         * Create the task builder through `url` and the store path `file`.
         *
         * @param url  the url for the task.
         * @param file the file is used for store download data of the task.
         */
        constructor(url: String, file: File) {
            this.url = url
            this.uri = Uri.fromFile(file)
        }

        /**
         * Create the task builder through `url` and the store path `uri`.
         *
         * @param url the url for the task.
         * @param uri the uri indicate the file path of the task.
         */
        constructor(url: String, uri: Uri) {
            this.url = url
            this.uri = uri
            if (Util.isUriContentScheme(uri)) {
                this.filename = Util.getFilenameFromContentUri(uri)
            }
        }

        /**
         * Set whether need to pre allocate length for the file after get the resource-length from
         * trial-connection.
         *
         * @param preAllocateLength whether need to pre allocate length for the file before
         *                          download.
         */
        fun setPreAllocateLength(preAllocateLength: Boolean): Builder {
            isPreAllocateLength = preAllocateLength
            return this
        }

        /**
         * Set the count of connection establish for this task, if this task has already split block
         * on the past and waiting for resuming, this set connection count will not effect really.
         *
         * @param connectionCount the count of connection establish for this task.
         */
        fun setConnectionCount(@IntRange(from = 1) connectionCount: Int): Builder {
            this.connectionCount = connectionCount
            return this
        }

        /**
         * Set whether the provided Uri or path is just directory, and filename must be from
         * response header or url path.
         *
         * If you provided [filename] the filename will be invalid for this supposed.
         * If you provided content scheme Uri, this value is unaccepted.
         *
         * @param filenameFromResponse whether the provided Uri or path is just directory, and
         *                             filename must be from response header or url path.
         *                             if `null` this value will be discard.
         */
        fun setFilenameFromResponse(filenameFromResponse: Boolean?): Builder {
            if (!Util.isUriFileScheme(uri)) {
                throw IllegalArgumentException(
                    "Uri isn't file scheme we can't let filename from response"
                )
            }

            isFilenameFromResponse = filenameFromResponse

            return this
        }

        /**
         * Set whether callback to UI thread automatically.
         * default is [DEFAULT_AUTO_CALLBACK_TO_UI_THREAD]
         *
         * @param autoCallbackToUIThread whether callback to ui thread automatically.
         */
        fun setAutoCallbackToUIThread(autoCallbackToUIThread: Boolean): Builder {
            this.autoCallbackToUIThread = autoCallbackToUIThread
            return this
        }

        /**
         * Set the minimum internal milliseconds of progress callbacks.
         * default is [DEFAULT_MIN_INTERVAL_MILLIS_CALLBACK_PROCESS]
         *
         * @param minIntervalMillisCallbackProcess the minimum interval milliseconds of  progress
         *                                         callbacks.
         */
        fun setMinIntervalMillisCallbackProcess(minIntervalMillisCallbackProcess: Int): Builder {
            this.minIntervalMillisCallbackProcess = minIntervalMillisCallbackProcess
            return this
        }

        /**
         * Set the request headers for this task.
         *
         * @param headerMapFields the header map fields.
         */
        fun setHeaderMapFields(headerMapFields: Map<String, List<String>>?): Builder {
            this.headerMapFields = headerMapFields
            return this
        }

        /**
         * Add the request header for this task.
         *
         * @param key   the key of the field.
         * @param value the value of the field.
         */
        @Synchronized
        fun addHeader(key: String, value: String) {
            if (headerMapFields == null) headerMapFields = HashMap()
            val headerMapFields = headerMapFields as MutableMap<String, List<String>>
            var valueList = headerMapFields[key] as MutableList<String>?
            if (valueList == null) {
                valueList = ArrayList()
                headerMapFields[key] = valueList
            }
            valueList.add(value)
        }

        /**
         * Set the priority of the task, more larger more higher, more higher means less time to
         * wait to download.
         * default is 0.
         *
         * @param priority the priority of the task.
         */
        fun setPriority(priority: Int): Builder {
            this.priority = priority
            return this
        }

        /**
         * Set the how may bytes of buffer once read from response input-stream.
         * default is [DEFAULT_READ_BUFFER_SIZE]
         *
         * @param readBufferSize the bytes of buffer once read from response input-stream.
         */
        fun setReadBufferSize(readBufferSize: Int): Builder {
            if (readBufferSize < 0) throw IllegalArgumentException("Value must be positive!")

            this.readBufferSize = readBufferSize
            return this
        }

        /**
         * Set the hwo many bytes of the buffer size on the BufferedOutputStream.
         * default is [DEFAULT_FLUSH_BUFFER_SIZE]
         *
         * @param flushBufferSize the bytes of buffer size before BufferedOutputStream#flush().
         */
        fun setFlushBufferSize(flushBufferSize: Int): Builder {
            if (flushBufferSize < 0) throw IllegalArgumentException("Value must be positive!")

            this.flushBufferSize = flushBufferSize
            return this
        }

        /**
         * Set the how many bytes of the buffer size before sync to the disk.
         * default is [DEFAULT_SYNC_BUFFER_SIZE]
         *
         * @param syncBufferSize the bytes of buffer size before sync.
         */
        fun setSyncBufferSize(syncBufferSize: Int): Builder {
            if (syncBufferSize < 0) throw IllegalArgumentException("Value must be positive!")

            this.syncBufferSize = syncBufferSize
            return this
        }

        /**
         * Set the interval milliseconds for sync download-data buffer from the memory to the disk.
         * default is [DEFAULT_SYNC_BUFFER_INTERVAL_MILLIS]
         *
         * @param syncBufferIntervalMillis the interval milliseconds for sync buffer to the disk.
         */
        fun setSyncBufferIntervalMillis(syncBufferIntervalMillis: Int): Builder {
            if (syncBufferIntervalMillis < 0) {
                throw IllegalArgumentException("Value must be positive!")
            }

            this.syncBufferIntervalMillis = syncBufferIntervalMillis
            return this
        }

        /**
         * Set the filename of the file for this task.
         *
         * If you only provided the store directory path, and doesn't provide any filename, the
         * filename will get through response header, and if there isn't filename found on the
         * response header, the file name will be found through the url path.
         *
         * @param filename the filename of the file for this task.
         */
        fun setFilename(filename: String?): Builder {
            this.filename = filename
            return this
        }

        /**
         * Set whether the task is completed directly without any further action when check the task
         * has been downloaded.
         * default is [DEFAULT_PASS_IF_ALREADY_COMPLETED]
         *
         * @param passIfAlreadyCompleted whether pass this task with completed callback directly if
         *                               this task has already completed.
         */
        fun setPassIfAlreadyCompleted(passIfAlreadyCompleted: Boolean): Builder {
            this.passIfAlreadyCompleted = passIfAlreadyCompleted
            return this
        }

        /**
         * Set the task proceed only on the Wifi network state.
         * default is [DEFAULT_IS_WIFI_REQUIRED]
         *
         * @param wifiRequired whether wifi required for proceed this task.
         */
        fun setWifiRequired(wifiRequired: Boolean): Builder {
            this.isWifiRequired = wifiRequired
            return this
        }

        /**
         * Build the task through the builder.
         *
         * @return a new task is built from this builder.
         */
        fun build(): DownloadTask = DownloadTask(
            url, uri, priority, readBufferSize, flushBufferSize,
            syncBufferSize, syncBufferIntervalMillis,
            autoCallbackToUIThread, minIntervalMillisCallbackProcess,
            headerMapFields, filename, passIfAlreadyCompleted, isWifiRequired,
            isFilenameFromResponse, connectionCount, isPreAllocateLength
        )

        companion object {
            const val DEFAULT_READ_BUFFER_SIZE = 4096 /* byte **/
            const val DEFAULT_FLUSH_BUFFER_SIZE = 16384 /* byte **/

            /**
             * Make sure sync to physical filesystem.
             */
            const val DEFAULT_SYNC_BUFFER_SIZE = 65536 /* byte **/
            const val DEFAULT_SYNC_BUFFER_INTERVAL_MILLIS = 2000 /* millis **/
            const val DEFAULT_AUTO_CALLBACK_TO_UI_THREAD = true
            const val DEFAULT_MIN_INTERVAL_MILLIS_CALLBACK_PROCESS = 3000 /* millis **/
            const val DEFAULT_PASS_IF_ALREADY_COMPLETED = true
            const val DEFAULT_IS_WIFI_REQUIRED = false
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true

        if (other is DownloadTask) {
            if (other.id == id) return true
            return compareIgnoreId(other)
        }

        return false
    }

    override fun hashCode(): Int = (url + providedPathFile.toString() + filenameHolder.get()).hashCode()

    override fun toString(): String =
        super.toString() + "@" + id + "@" + url + "@" + directoryFile.toString() +
            "/" + filenameHolder.get()

    fun mock(id: Int): MockTaskForCompare = MockTaskForCompare(id, this)

    @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    @set:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    var lastCallbackProcessTs: Long
        get() = lastCallbackProcessTimestamp.get()
        set(value) {
            lastCallbackProcessTimestamp.set(value)
        }

    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    fun setBreakpointInfo(info: BreakpointInfo) {
        breakpointInfo = info
    }

    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    object TaskHideWrapper {
        fun getLastCallbackProcessTs(task: DownloadTask): Long = task.lastCallbackProcessTs

        fun setLastCallbackProcessTs(task: DownloadTask, lastCallbackProcessTimestamp: Long) {
            task.lastCallbackProcessTs = lastCallbackProcessTimestamp
        }

        fun setBreakpointInfo(task: DownloadTask, info: BreakpointInfo) {
            task.setBreakpointInfo(info)
        }
    }

    class MockTaskForCompare : IdentifiedTask {
        override val id: Int
        override val url: String
        override val providedPathFile: File
        override val filename: String?
        override val parentFile: File

        constructor(id: Int) {
            this.id = id
            this.url = EMPTY_URL
            this.providedPathFile = EMPTY_FILE
            this.filename = null
            this.parentFile = EMPTY_FILE
        }

        constructor(id: Int, task: DownloadTask) {
            this.id = id
            this.url = task.url
            this.parentFile = task.parentFile
            this.providedPathFile = task.providedPathFile
            this.filename = task.filename
        }
    }

    companion object {
        /**
         * Enqueue a bunch of `tasks` with the listener to the downloader dispatcher.
         *
         * This operation is specially optimize for handle tasks instead of single task.
         *
         * @param tasks    the tasks will be executed when resources is available on the dispatcher
         *                 thread-pool.
         * @param listener the listener is used for listen each `tasks` lifecycle.
         */
        fun enqueue(tasks: Array<DownloadTask>, listener: DownloadListener) {
            for (task in tasks) {
                task.listener = listener
            }
            OkDownload.with().downloadDispatcher.enqueue(tasks)
        }

        /**
         * Cancel a bunch of `tasks` or with the same ids tasks.
         *
         * This operation is specially optimize for handle tasks instead of single task.
         *
         * @param tasks will be canceled with high effective.
         */
        fun cancel(tasks: Array<DownloadTask>) {
            OkDownload.with().downloadDispatcher.cancel(tasks)
        }

        /**
         * Create a Identified task only for compare with their id, and only the id is the same.
         *
         * @param id the id is set for this mock task.
         */
        fun mockTaskForCompare(id: Int): MockTaskForCompare = MockTaskForCompare(id)
    }
}
