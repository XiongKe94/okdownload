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

package com.liulishuo.filedownloader.stream

import android.content.Context
import android.net.Uri
import com.liulishuo.filedownloader.util.FileDownloadHelper
import com.liulishuo.okdownload.core.file.DownloadOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

class DownloadOutputStreamAdapter(
    private val fileDownloadOutputStream: FileDownloadOutputStream
) : DownloadOutputStream {

    @Throws(IOException::class)
    override fun write(b: ByteArray, off: Int, len: Int) {
        fileDownloadOutputStream.write(b, off, len)
    }

    @Throws(IOException::class)
    override fun close() {
        fileDownloadOutputStream.close()
    }

    @Throws(IOException::class)
    override fun flushAndSync() {
        fileDownloadOutputStream.flushAndSync()
    }

    @Throws(IOException::class)
    override fun seek(offset: Long) {
        try {
            fileDownloadOutputStream.seek(offset)
        } catch (e: IllegalAccessException) {
            throw IOException("illegal access", e)
        }
    }

    @Throws(IOException::class)
    override fun setLength(newLength: Long) {
        try {
            fileDownloadOutputStream.setLength(newLength)
        } catch (e: IllegalAccessException) {
            throw IOException("illegal access", e)
        }
    }

    class Factory(
        private val creator: FileDownloadHelper.OutputStreamCreator
    ) : DownloadOutputStream.Factory {

        @Throws(FileNotFoundException::class)
        override fun create(context: Context, file: File, flushBufferSize: Int): DownloadOutputStream {
            try {
                return DownloadOutputStreamAdapter(creator.create(file))
            } catch (e: IOException) {
                throw FileNotFoundException(
                    "create filedownloader output stream error: " + e.message
                )
            }
        }

        @Throws(FileNotFoundException::class)
        override fun create(context: Context, uri: Uri, flushBufferSize: Int): DownloadOutputStream {
            if ("file" == uri.scheme) {
                val filePath = uri.path ?: throw FileNotFoundException("file path is null")
                return create(context, File(filePath), flushBufferSize)
            }
            throw FileNotFoundException("filedownloader supports file schema only")
        }

        override fun supportSeek(): Boolean = true
    }
}
