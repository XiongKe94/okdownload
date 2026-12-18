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
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.core.Util
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.FileChannel

class DownloadUriOutputStream : DownloadOutputStream {

    private val channel: FileChannel

    @VisibleForTesting
    val pdf: ParcelFileDescriptor

    @VisibleForTesting
    val out: BufferedOutputStream

    @VisibleForTesting
    val fos: FileOutputStream

    @Throws(FileNotFoundException::class)
    constructor(context: Context, uri: Uri, bufferSize: Int) {
        val pdf = context.contentResolver.openFileDescriptor(uri, "rw")
            ?: throw FileNotFoundException("result of $uri is null!")
        this.pdf = pdf

        this.fos = FileOutputStream(pdf.fileDescriptor)
        this.channel = fos.channel
        this.out = BufferedOutputStream(fos, bufferSize)
    }

    internal constructor(
        channel: FileChannel, pdf: ParcelFileDescriptor,
        fos: FileOutputStream,
        out: BufferedOutputStream
    ) {
        this.channel = channel
        this.pdf = pdf
        this.fos = fos
        this.out = out
    }

    @Throws(IOException::class)
    override fun write(b: ByteArray, off: Int, len: Int) {
        out.write(b, off, len)
    }

    @Throws(IOException::class)
    override fun close() {
        // upstream #349 #279: release the fd even if flushing the buffer on close fails.
        try {
            out.close()
        } finally {
            try {
                fos.close()
            } finally {
                pdf.close()
            }
        }
    }

    @Throws(IOException::class)
    override fun flushAndSync() {
        out.flush()
        pdf.fileDescriptor.sync()
    }

    @Throws(IOException::class)
    override fun seek(offset: Long) {
        channel.position(offset)
    }

    override fun setLength(newLength: Long) {
        val tag = "DownloadUriOutputStream"
        try {
            Os.posix_fallocate(pdf.fileDescriptor, 0, newLength)
        } catch (e: Throwable) {
            if (e is ErrnoException) {
                if (e.errno == OsConstants.ENOSYS || e.errno == OsConstants.ENOTSUP) {
                    Util.w(tag, "fallocate() not supported; falling back to ftruncate()")
                    try {
                        Os.ftruncate(pdf.fileDescriptor, newLength)
                    } catch (e1: Throwable) {
                        Util.w(
                            tag, "It can't pre-allocate length(" + newLength + ") on the sdk" +
                                " version(" + Build.VERSION.SDK_INT + "), because of " + e1
                        )
                    }
                }
            } else {
                Util.w(
                    tag, "It can't pre-allocate length(" + newLength + ") on the sdk" +
                        " version(" + Build.VERSION.SDK_INT + "), because of " + e
                )
            }
        }
    }

    open class Factory : DownloadOutputStream.Factory {

        @Throws(FileNotFoundException::class)
        override fun create(context: Context, file: File, flushBufferSize: Int): DownloadOutputStream =
            DownloadUriOutputStream(context, Uri.fromFile(file), flushBufferSize)

        @Throws(FileNotFoundException::class)
        override fun create(context: Context, uri: Uri, flushBufferSize: Int): DownloadOutputStream =
            DownloadUriOutputStream(context, uri, flushBufferSize)

        override fun supportSeek(): Boolean = true
    }
}
