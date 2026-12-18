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

package com.liulishuo.okdownload.sample.util

import android.content.Context
import android.util.Log
import java.io.File
import java.security.MessageDigest

object DemoUtil {
    const val URL = "https://cdn.llscdn.com/yy/files/tkzpx40x-lls-LLS-5.7-785-20171108-111118.apk"

    fun parentFile(context: Context): File = context.externalCacheDir ?: context.cacheDir

    /** Safe progress ratio in `[0, 1]`. */
    fun progress(offset: Long, total: Long): Float =
        if (total <= 0L) 0f else (offset.toFloat() / total).coerceIn(0f, 1f)

    /** Deletes every file under [dir] and the directory itself. */
    fun deleteDir(dir: File, tag: String) {
        dir.listFiles()?.forEach { child ->
            if (!child.delete()) Log.w(tag, "delete $child failed!")
        }
        if (dir.exists() && !dir.delete()) Log.w(tag, "delete $dir failed!")
    }

    /** Upper-case hex MD5 of the file, or `null` when the file can't be read. */
    fun fileToMd5(file: File): String? = runCatching {
        val digest = MessageDigest.getInstance("MD5")
        file.inputStream().use { input ->
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02X".format(it) }
    }.getOrNull()
}
