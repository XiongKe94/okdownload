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

package com.liulishuo.okdownload.core

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import android.util.Log
import com.liulishuo.okdownload.BuildConfig
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.core.breakpoint.BlockInfo
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.breakpoint.BreakpointStoreOnCache
import com.liulishuo.okdownload.core.breakpoint.DownloadStore
import com.liulishuo.okdownload.core.connection.DownloadConnection
import com.liulishuo.okdownload.core.connection.DownloadUrlConnection
import java.io.File
import java.io.IOException
import java.io.UnsupportedEncodingException
import java.lang.reflect.InvocationTargetException
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.util.Locale
import java.util.concurrent.ThreadFactory
import java.util.regex.Pattern
import kotlin.math.ln
import kotlin.math.pow

object Util {

    // request method
    const val METHOD_HEAD = "HEAD"

    // request header fields.
    const val RANGE = "Range"
    const val IF_MATCH = "If-Match"
    const val USER_AGENT = "User-Agent"

    // response header fields.
    const val CONTENT_LENGTH = "Content-Length"
    const val CONTENT_RANGE = "Content-Range"
    const val ETAG = "Etag"
    const val TRANSFER_ENCODING = "Transfer-Encoding"
    const val ACCEPT_RANGES = "Accept-Ranges"
    const val CONTENT_DISPOSITION = "Content-Disposition"

    // response header value.
    const val VALUE_CHUNKED = "chunked"
    const val CHUNKED_CONTENT_LENGTH = -1L

    // response special code.
    const val RANGE_NOT_SATISFIABLE = 416

    interface Logger {
        fun e(tag: String, msg: String, e: Exception?)

        fun w(tag: String, msg: String)

        fun d(tag: String, msg: String)

        fun i(tag: String, msg: String)
    }

    open class EmptyLogger : Logger {
        override fun e(tag: String, msg: String, e: Exception?) {}

        override fun w(tag: String, msg: String) {}

        override fun d(tag: String, msg: String) {}

        override fun i(tag: String, msg: String) {}
    }

    /**
     * The logger which using on okdownload.
     * default one is [EmptyLogger].
     *
     * If the logger is `null` we will using [Log] as default.
     */
    var logger: Logger? = EmptyLogger()

    /**
     * Enable logger used for okdownload, and print each log with [Log].
     */
    fun enableConsoleLog() {
        logger = null
    }

    fun e(tag: String, msg: String, e: Exception?) {
        val l = logger
        if (l != null) {
            l.e(tag, msg, e)
            return
        }

        Log.e(tag, msg, e)
    }

    fun w(tag: String, msg: String) {
        val l = logger
        if (l != null) {
            l.w(tag, msg)
            return
        }

        Log.w(tag, msg)
    }

    fun d(tag: String, msg: String) {
        val l = logger
        if (l != null) {
            l.d(tag, msg)
            return
        }

        Log.d(tag, msg)
    }

    fun i(tag: String, msg: String) {
        val l = logger
        if (l != null) {
            l.i(tag, msg)
            return
        }

        Log.i(tag, msg)
    }

    // For avoid mock whole android framework methods on unit-test.
    fun isEmpty(str: CharSequence?): Boolean = str == null || str.isEmpty()

    fun threadFactory(name: String, daemon: Boolean): ThreadFactory = ThreadFactory { runnable ->
        val result = Thread(runnable, name)
        result.isDaemon = daemon
        result
    }

    fun md5(string: String): String? {
        var hash: ByteArray? = null
        try {
            hash = MessageDigest.getInstance("MD5").digest(string.toByteArray(charset("UTF-8")))
        } catch (ignored: NoSuchAlgorithmException) {
        } catch (ignored: UnsupportedEncodingException) {
        }

        if (hash != null) {
            val hex = StringBuilder(hash.size * 2)
            for (b in hash) {
                val v = b.toInt() and 0xFF
                if (v < 0x10) hex.append('0')
                hex.append(Integer.toHexString(v))
            }
            return hex.toString()
        }

        return null
    }

    fun isCorrectFull(fetchedLength: Long, contentLength: Long): Boolean =
        fetchedLength == contentLength

    fun resetBlockIfDirty(info: BlockInfo) {
        var isDirty = false

        if (info.currentOffset < 0) {
            isDirty = true
        } else if (info.currentOffset > info.contentLength) {
            isDirty = true
        }

        if (isDirty) {
            w("resetBlockIfDirty", "block is dirty so have to reset: $info")
            info.resetBlock()
        }
    }

    fun getFreeSpaceBytes(statFs: StatFs): Long {
        // NEED CHECK PERMISSION?
        return statFs.availableBytes
    }

    /**
     * @param si whether using SI unit refer to International System of Units.
     */
    fun humanReadableBytes(bytes: Long, si: Boolean): String {
        val unit = if (si) 1000 else 1024
        if (bytes < unit) return "$bytes B"
        val exp = (ln(bytes.toDouble()) / ln(unit.toDouble())).toInt()
        val pre = (if (si) "kMGTPE" else "KMGTPE")[exp - 1] + if (si) "" else "i"
        return String.format(Locale.ENGLISH, "%.1f %sB", bytes / unit.toDouble().pow(exp), pre)
    }

    fun createDefaultDatabase(context: Context): DownloadStore {
        // You can import through com.liulishuo.okdownload:sqlite:{version}
        val storeOnSqliteClassName =
            "com.liulishuo.okdownload.core.breakpoint.BreakpointStoreOnSQLite"

        try {
            val constructor = Class.forName(storeOnSqliteClassName)
                .getDeclaredConstructor(Context::class.java)
            return constructor.newInstance(context) as DownloadStore
        } catch (ignored: ClassNotFoundException) {
        } catch (ignored: InstantiationException) {
        } catch (ignored: IllegalAccessException) {
        } catch (ignored: NoSuchMethodException) {
        } catch (ignored: InvocationTargetException) {
        }

        return BreakpointStoreOnCache()
    }

    fun createRemitDatabase(originStore: DownloadStore): DownloadStore {
        var finalStore = originStore
        try {
            val createRemitSelf = originStore.javaClass.getMethod("createRemitSelf")
            finalStore = createRemitSelf.invoke(originStore) as DownloadStore
        } catch (ignored: IllegalAccessException) {
        } catch (ignored: NoSuchMethodException) {
        } catch (ignored: InvocationTargetException) {
        }

        d("Util", "Get final download store is $finalStore")
        return finalStore
    }

    fun createDefaultConnectionFactory(): DownloadConnection.Factory {
        val okhttpConnectionClassName =
            "com.liulishuo.okdownload.core.connection.DownloadOkHttp3Connection\$Factory"
        try {
            val constructor = Class.forName(okhttpConnectionClassName).getDeclaredConstructor()
            return constructor.newInstance() as DownloadConnection.Factory
        } catch (ignored: ClassNotFoundException) {
        } catch (ignored: InstantiationException) {
        } catch (ignored: IllegalAccessException) {
        } catch (ignored: NoSuchMethodException) {
        } catch (ignored: InvocationTargetException) {
        }

        return DownloadUrlConnection.Factory()
    }

    @Suppress("UNUSED_PARAMETER")
    fun assembleBlock(
        task: DownloadTask, info: BreakpointInfo,
        instanceLength: Long,
        isAcceptRange: Boolean
    ) {
        val blockCount = 1

        info.resetBlockInfos()
        val eachLength = instanceLength / blockCount
        var startOffset = 0L
        var contentLength = 0L
        for (i in 0 until blockCount) {
            startOffset += contentLength
            // first block
            val remainLength = instanceLength % blockCount
            contentLength = eachLength + remainLength

            val blockInfo = BlockInfo(startOffset, contentLength)
            info.addBlock(blockInfo)
        }
    }

    fun parseContentLength(contentLength: String?): Long {
        if (contentLength == null) return CHUNKED_CONTENT_LENGTH

        try {
            return contentLength.toLong()
        } catch (ignored: NumberFormatException) {
            d("Util", "parseContentLength failed parse for '$contentLength'")
        }

        return CHUNKED_CONTENT_LENGTH
    }

    @Suppress("DEPRECATION")
    fun isNetworkNotOnWifiType(manager: ConnectivityManager?): Boolean {
        if (manager == null) {
            w("Util", "failed to get connectivity manager!")
            return true
        }

        // MissingPermission, because we check permission accessable when invoked
        @SuppressLint("MissingPermission") val info = manager.activeNetworkInfo

        return info == null || info.type != ConnectivityManager.TYPE_WIFI
    }

    fun checkPermission(permission: String): Boolean {
        val perm = OkDownload.with().context.checkCallingOrSelfPermission(permission)
        return perm == PackageManager.PERMISSION_GRANTED
    }

    fun parseContentLengthFromContentRange(contentRange: String?): Long {
        if (contentRange.isNullOrEmpty()) return CHUNKED_CONTENT_LENGTH
        val pattern = "bytes (\\d+)-(\\d+)/\\d+"
        try {
            val r = Pattern.compile(pattern)
            val m = r.matcher(contentRange)
            if (m.find()) {
                val rangeStart = m.group(1)!!.toLong()
                val rangeEnd = m.group(2)!!.toLong()
                return rangeEnd - rangeStart + 1
            }
        } catch (e: Exception) {
            w("Util", "parse content-length from content-range failed $e")
        }
        return CHUNKED_CONTENT_LENGTH
    }

    fun isUriContentScheme(uri: Uri): Boolean = uri.scheme!! == ContentResolver.SCHEME_CONTENT

    fun isUriFileScheme(uri: Uri): Boolean = uri.scheme!! == ContentResolver.SCHEME_FILE

    @SuppressLint("Range")
    fun getFilenameFromContentUri(contentUri: Uri): String? {
        val resolver = OkDownload.with().context.contentResolver
        val cursor = resolver.query(contentUri, null, null, null, null)
        if (cursor != null) {
            try {
                cursor.moveToFirst()
                return cursor.getString(cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME))
            } finally {
                cursor.close()
            }
        }

        return null
    }

    fun getParentFile(file: File): File = file.parentFile ?: File("/")

    @SuppressLint("Range")
    fun getSizeFromContentUri(contentUri: Uri): Long {
        val resolver = OkDownload.with().context.contentResolver
        val cursor = resolver.query(contentUri, null, null, null, null)
        if (cursor != null) {
            try {
                cursor.moveToFirst()
                return cursor.getLong(cursor.getColumnIndex(OpenableColumns.SIZE))
            } finally {
                cursor.close()
            }
        }
        return 0
    }

    @Suppress("DEPRECATION")
    fun isNetworkAvailable(manager: ConnectivityManager?): Boolean {
        if (manager == null) {
            w("Util", "failed to get connectivity manager!")
            return true
        }

        // MissingPermission, because we check permission accessable when invoked
        @SuppressLint("MissingPermission") val info = manager.activeNetworkInfo
        return info != null && info.isConnected
    }

    @Throws(IOException::class)
    fun inspectUserHeader(headerField: Map<String, List<String>>) {
        if (headerField.containsKey(IF_MATCH) || headerField.containsKey(RANGE)) {
            throw IOException("$IF_MATCH and $RANGE only can be handle by internal!")
        }
    }

    @Throws(IOException::class)
    fun addUserRequestHeaderField(
        userHeaderField: Map<String, List<String>>,
        connection: DownloadConnection
    ) {
        inspectUserHeader(userHeaderField)
        addRequestHeaderFields(userHeaderField, connection)
    }

    fun addRequestHeaderFields(
        headerFields: Map<String, List<String>>,
        connection: DownloadConnection
    ) {
        for ((key, values) in headerFields) {
            for (value in values) {
                connection.addHeader(key, value)
            }
        }
    }

    fun addDefaultUserAgent(connection: DownloadConnection) {
        val userAgent = "OkDownload/" + BuildConfig.VERSION_NAME
        connection.addHeader(USER_AGENT, userAgent)
    }
}
