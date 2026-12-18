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

package com.liulishuo.okdownload.core.file

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

interface DownloadOutputStream {
    @Throws(IOException::class)
    fun write(b: ByteArray, off: Int, len: Int)

    @Throws(IOException::class)
    fun close()

    @Throws(IOException::class)
    fun flushAndSync()

    @Throws(IOException::class)
    fun seek(offset: Long)

    @Throws(IOException::class)
    fun setLength(newLength: Long)

    interface Factory {
        @Throws(FileNotFoundException::class)
        fun create(context: Context, file: File, flushBufferSize: Int): DownloadOutputStream

        @Throws(FileNotFoundException::class)
        fun create(context: Context, uri: Uri, flushBufferSize: Int): DownloadOutputStream

        fun supportSeek(): Boolean
    }
}
