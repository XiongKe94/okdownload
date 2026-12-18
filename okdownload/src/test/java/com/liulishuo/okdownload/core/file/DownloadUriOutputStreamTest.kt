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

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Build.VERSION_CODES.N
import android.os.ParcelFileDescriptor
import org.assertj.core.api.Assertions.assertThat
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileDescriptor
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.FileChannel

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [N])
class DownloadUriOutputStreamTest {

    @Mock
    private lateinit var channel: FileChannel

    @Mock
    private lateinit var pdf: ParcelFileDescriptor

    @Mock
    private lateinit var out: BufferedOutputStream

    @Mock
    private lateinit var fos: FileOutputStream

    @Mock
    private lateinit var fd: FileDescriptor

    private lateinit var outputStream: DownloadUriOutputStream

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        outputStream = DownloadUriOutputStream(channel, pdf, fos, out)
    }

    @Test(expected = FileNotFoundException::class)
    fun constructor_nullParcelFileDescriptor() {
        val context: Context = mock()
        val resolver: ContentResolver = mock()
        val uri: Uri = mock()

        whenever(context.contentResolver).thenReturn(resolver)
        whenever(resolver.openFileDescriptor(uri, "rw")).thenReturn(null)

        DownloadUriOutputStream(context, uri, 1)
    }

    @Test
    fun constructor() {
        val context: Context = mock()
        val resolver: ContentResolver = mock()
        val pdf: ParcelFileDescriptor = mock()
        val uri: Uri = mock()
        val fd: FileDescriptor = mock()

        whenever(context.contentResolver).thenReturn(resolver)
        whenever(resolver.openFileDescriptor(uri, "rw")).thenReturn(pdf)
        whenever(pdf.fileDescriptor).thenReturn(fd)

        val outputStream = DownloadUriOutputStream(context, uri, 1)
        assertThat(outputStream.pdf).isEqualTo(pdf)
        assertThat(outputStream.out).isNotNull()
        assertThat(outputStream.fos.fd).isEqualTo(fd)
    }

    @Test
    fun write() {
        val bytes = ByteArray(2)
        outputStream.write(bytes, 0, 1)
        verify(out).write(eq(bytes), eq(0), eq(1))
    }

    @Test
    fun close() {
        outputStream.close()
        verify(out).close()
        verify(fos).close()
    }

    @Test
    fun close_releaseFdWhenBufferCloseFailed() {
        val error = IOException("flush on close failed")
        doThrow(error).whenever(out).close()

        val thrown = assertThrows(IOException::class.java) { outputStream.close() }

        assertThat(thrown).isEqualTo(error)
        verify(fos).close()
        verify(pdf).close()
    }

    @Test
    fun flushAndSync() {
        whenever(pdf.fileDescriptor).thenReturn(fd)
        outputStream.flushAndSync()
        verify(out).flush()
        verify(fd).sync()
    }

    @Test
    fun seek() {
        outputStream.seek(1)
        verify(channel).position(eq(1L))
    }

    @Test
    fun setLength() {
        outputStream.setLength(1)
        verify(pdf).fileDescriptor
    }

    @Test
    fun factory() {
        assertThat(DownloadUriOutputStream.Factory().supportSeek()).isTrue()

        val context: Context = mock()
        val resolver: ContentResolver = mock()
        val pdf: ParcelFileDescriptor = mock()
        val fd: FileDescriptor = mock()
        val uri: Uri = mock()

        whenever(context.contentResolver).thenReturn(resolver)
        whenever(resolver.openFileDescriptor(any(), eq("rw"))).thenReturn(pdf)
        whenever(pdf.fileDescriptor).thenReturn(fd)

        val file = File("/test")
        var outputStream = DownloadUriOutputStream.Factory()
            .create(context, file, 1) as DownloadUriOutputStream
        assertThat(outputStream.pdf).isEqualTo(pdf)
        assertThat(outputStream.out).isNotNull()
        assertThat(outputStream.fos.fd).isEqualTo(fd)

        outputStream = DownloadUriOutputStream.Factory()
            .create(context, uri, 1) as DownloadUriOutputStream
        assertThat(outputStream.pdf).isEqualTo(pdf)
        assertThat(outputStream.out).isNotNull()
        assertThat(outputStream.fos.fd).isEqualTo(fd)
    }
}
