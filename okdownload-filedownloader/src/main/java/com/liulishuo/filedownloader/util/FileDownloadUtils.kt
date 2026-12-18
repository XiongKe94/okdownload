/*
 * Copyright (c) 2018 LingoChamp Inc.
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

package com.liulishuo.filedownloader.util

import android.content.Context
import android.content.pm.PackageManager
import android.os.Environment
import android.os.StatFs
import com.liulishuo.filedownloader.DownloadTaskAdapter
import com.liulishuo.filedownloader.model.FileDownloadStatus
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.StatusUtil
import com.liulishuo.okdownload.core.Util
import java.io.File
import java.io.UnsupportedEncodingException
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.util.Locale
import java.util.regex.Pattern

/**
 * The utils for FileDownloader.
 */
object FileDownloadUtils {

    private var customSaveRootPath: String? = null

    private const val TAG = "FileDownloadUtils"
    private const val FILEDOWNLOADER_PREFIX = "FileDownloader"

    // note on https://tools.ietf.org/html/rfc5987
    private val CONTENT_DISPOSITION_WITH_ASTERISK_PATTERN: Pattern =
        Pattern.compile("attachment;\\s*filename\\*\\s*=\\s*\"*([^\"]*)'\\S*'([^\"]*)\"*")

    // note on http://www.ietf.org/rfc/rfc1806.txt
    private val CONTENT_DISPOSITION_WITHOUT_ASTERISK_PATTERN: Pattern =
        Pattern.compile("attachment;\\s*filename\\s*=\\s*\"*([^\"\\n]*)\"*")

    private val LINE_SEPARATOR: Pattern = Pattern.compile("\n")
    private val HEADER_NAME_VALUE_SEPARATOR: Pattern = Pattern.compile(": ")

    /**
     * The path is used as the default directory in the case of the task without set path.
     *
     * Reading it falls back to the external cache directory (or the download cache directory)
     * when no path has been set.
     *
     * @see com.liulishuo.filedownloader.BaseDownloadTask.setPath
     */
    var defaultSaveRootPath: String
        get() {
            val customSaveRootPath = customSaveRootPath
            if (!customSaveRootPath.isNullOrEmpty()) {
                return customSaveRootPath
            }

            val externalCacheDir = FileDownloadHelper.appContext!!.externalCacheDir
            return externalCacheDir?.absolutePath
                ?: Environment.getDownloadCacheDirectory().absolutePath
        }
        set(path) {
            customSaveRootPath = path
        }

    fun getDefaultSaveFilePath(url: String): String =
        generateFilePath(defaultSaveRootPath, generateFileName(url))

    fun generateFileName(url: String): String = md5(url)

    fun generateFilePath(directory: String?, filename: String?): String {
        if (filename == null) {
            throw IllegalStateException("can't generate real path, the file name is null")
        }

        if (directory == null) {
            throw IllegalStateException("can't generate real path, the directory is null")
        }

        return String.format("%s%s%s", directory, File.separator, filename)
    }

    fun md5(string: String): String {
        val hash: ByteArray = try {
            MessageDigest.getInstance("MD5").digest(string.toByteArray(charset("UTF-8")))
        } catch (e: NoSuchAlgorithmException) {
            throw RuntimeException("Huh, MD5 should be supported?", e)
        } catch (e: UnsupportedEncodingException) {
            throw RuntimeException("Huh, UTF-8 should be supported?", e)
        }

        val hex = StringBuilder(hash.size * 2)
        for (b in hash) {
            val value = b.toInt() and 0xFF
            if (value < 0x10) hex.append(0)
            hex.append(Integer.toHexString(value))
        }
        return hex.toString()
    }

    fun findDownloadTaskAdapter(downloadTask: DownloadTask?): DownloadTaskAdapter? {
        if (downloadTask == null) {
            Util.w(TAG, "download task is null when find DownloadTaskAdapter")
            return null
        }
        val o = downloadTask.getTag(DownloadTaskAdapter.KEY_TASK_ADAPTER)
        if (o == null) {
            Util.w(TAG, "no tag with DownloadTaskAdapter.KEY_TASK_ADAPTER")
            return null
        }
        if (o is DownloadTaskAdapter) {
            return o
        }
        Util.w(TAG, "download task's tag is not DownloadTaskAdapter")
        return null
    }

    fun convertDownloadStatus(status: StatusUtil.Status): Byte = when (status) {
        StatusUtil.Status.COMPLETED -> FileDownloadStatus.completed
        StatusUtil.Status.IDLE -> FileDownloadStatus.paused
        StatusUtil.Status.PENDING -> FileDownloadStatus.pending
        StatusUtil.Status.RUNNING -> FileDownloadStatus.progress
        else -> FileDownloadStatus.INVALID_STATUS
    }

    /**
     * Temp file pattern is deprecated in OkDownload.
     */
    @Deprecated("Temp file pattern is deprecated in OkDownload.")
    fun getTempPath(targetPath: String?): String =
        String.format(Locale.ENGLISH, "%s.temp", targetPath)

    @Deprecated("No thread pool is created by FileDownloader any more.")
    fun getThreadPoolName(name: String?): String = "$FILEDOWNLOADER_PREFIX-$name"

    @Deprecated("Useless in OkDownload.")
    @Suppress("UNUSED_PARAMETER")
    @Throws(IllegalAccessException::class)
    fun setMinProgressStep(minProgressStep: Int) {
        // do nothing
    }

    @Deprecated("Useless in OkDownload.")
    @Suppress("UNUSED_PARAMETER")
    @Throws(IllegalAccessException::class)
    fun setMinProgressTime(minProgressTime: Long) {
        // do nothing
    }

    @Deprecated("Useless in OkDownload.")
    val minProgressStep: Int
        get() = 0

    @Deprecated("Useless in OkDownload.")
    val minProgressTime: Long
        get() = 0

    @Deprecated("Useless in OkDownload.")
    @Suppress("UNUSED_PARAMETER")
    fun isFilenameValid(filename: String?): Boolean = true

    @Deprecated("Ids are generated by OkDownload.")
    fun generateId(url: String, path: String): Int =
        DownloadTask.Builder(url, File(path)).build().id

    @Deprecated("Ids are generated by OkDownload.")
    fun generateId(url: String, path: String, pathAsDirectory: Boolean): Int {
        if (pathAsDirectory) {
            return DownloadTask.Builder(url, path, null).build().id
        }

        @Suppress("DEPRECATION")
        return generateId(url, path)
    }

    fun getStack(printLine: Boolean = true): String {
        val stackTrace = Throwable().stackTrace
        return getStack(stackTrace, printLine)
    }

    fun getStack(stackTrace: Array<StackTraceElement>?, printLine: Boolean): String {
        if (stackTrace == null || stackTrace.size < 4) {
            return ""
        }

        val t = StringBuilder()

        for (i in 3 until stackTrace.size) {
            if (!stackTrace[i].className.contains("com.liulishuo.filedownloader")) {
                continue
            }
            t.append('[')
            t.append(stackTrace[i].className.substring("com.liulishuo.filedownloader".length))
            t.append(':')
            t.append(stackTrace[i].methodName)
            if (printLine) {
                t.append('(').append(stackTrace[i].lineNumber).append(")]")
            } else {
                t.append(']')
            }
        }
        return t.toString()
    }

    @Deprecated("There is no downloader process in OkDownload.")
    @Suppress("UNUSED_PARAMETER")
    fun isDownloaderProcess(context: Context?): Boolean = false

    fun convertHeaderString(nameAndValuesString: String): Array<String> {
        // java.lang.String#split semantics, as in the Java original.
        val lineString = LINE_SEPARATOR.split(nameAndValuesString)
        val namesAndValues = arrayOfNulls<String>(lineString.size * 2)

        for (i in lineString.indices) {
            val nameAndValue = HEADER_NAME_VALUE_SEPARATOR.split(lineString[i])
            // see okhttp3.Headers#toString(), #name(int), #value(int)
            namesAndValues[i * 2] = nameAndValue[0]
            namesAndValues[i * 2 + 1] = nameAndValue[1]
        }

        @Suppress("UNCHECKED_CAST")
        return namesAndValues as Array<String>
    }

    fun getFreeSpaceBytes(path: String): Long = StatFs(path).availableBytes

    fun formatString(msg: String, vararg args: Any?): String =
        String.format(Locale.ENGLISH, msg, *args)

    @Deprecated("Useless in OkDownload.")
    @Suppress("UNUSED_PARAMETER")
    fun parseContentRangeFoInstanceLength(contentRange: String?): Long = -1

    /**
     * The same to com.android.providers.downloads.Helpers#parseContentDisposition.
     *
     * Parse the Content-Disposition HTTP Header. The format of the header
     * is defined here: http://www.w3.org/Protocols/rfc2616/rfc2616-sec19.html
     * This header provides a filename for content that is going to be
     * downloaded to the file system. We only support the attachment type.
     */
    fun parseContentDisposition(contentDisposition: String?): String? {
        if (contentDisposition == null) {
            return null
        }

        try {
            var m = CONTENT_DISPOSITION_WITH_ASTERISK_PATTERN.matcher(contentDisposition)
            if (m.find()) {
                val charset = m.group(1)
                val encodeFileName = m.group(2)
                return URLDecoder.decode(encodeFileName, charset)
            }

            m = CONTENT_DISPOSITION_WITHOUT_ASTERISK_PATTERN.matcher(contentDisposition)
            if (m.find()) {
                return m.group(1)
            }
        } catch (ignore: IllegalStateException) {
            // This function is defined as returning null when it can't parse the header
        } catch (ignore: UnsupportedEncodingException) {
            // This function is defined as returning null when it can't parse the header
        }
        return null
    }

    /**
     * @param path            If `pathAsDirectory` is true, the `path` would be the
     *                        absolute directory to settle down the file;
     *                        If `pathAsDirectory` is false, the `path` would be the
     *                        absolute file path.
     * @param pathAsDirectory whether the `path` is a directory.
     * @param filename        the file's name.
     * @return the absolute path of the file. If can't find by params, will return `null`.
     */
    fun getTargetFilePath(path: String?, pathAsDirectory: Boolean, filename: String?): String? {
        if (path == null) {
            return null
        }

        return if (pathAsDirectory) {
            if (filename == null) {
                return null
            }

            generateFilePath(path, filename)
        } else {
            path
        }
    }

    /**
     * The same to [File.getParent], for non-creating a file object.
     *
     * @return this file's parent pathname or `null`.
     */
    fun getParent(path: String): String? {
        val length = path.length
        var firstInPath = 0
        if (File.separatorChar == '\\' && length > 2 && path[1] == ':') {
            firstInPath = 2
        }
        var index = path.lastIndexOf(File.separatorChar)
        if (index == -1 && firstInPath > 0) {
            index = 2
        }
        if (index == -1 || path[length - 1] == File.separatorChar) {
            return null
        }
        return if (path.indexOf(File.separatorChar) == index
            && path[firstInPath] == File.separatorChar
        ) {
            path.substring(0, index + 1)
        } else {
            path.substring(0, index)
        }
    }

    @Deprecated("Useless in OkDownload.")
    val isNetworkNotOnWifiType: Boolean
        get() = false

    fun checkPermission(permission: String): Boolean {
        val perm = FileDownloadHelper.appContext!!.checkCallingOrSelfPermission(permission)
        return perm == PackageManager.PERMISSION_GRANTED
    }

    fun deleteTaskFiles(targetFilepath: String?, tempFilePath: String?) {
        deleteTempFile(tempFilePath)
        deleteTargetFile(targetFilepath)
    }

    fun deleteTempFile(tempFilePath: String?) {
        if (tempFilePath != null) {
            val tempFile = File(tempFilePath)
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    fun deleteTargetFile(targetFilePath: String?) {
        if (targetFilePath != null) {
            val targetFile = File(targetFilePath)
            if (targetFile.exists()) {
                targetFile.delete()
            }
        }
    }
}
