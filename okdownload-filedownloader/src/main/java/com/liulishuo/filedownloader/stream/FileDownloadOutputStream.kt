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

import java.io.IOException

/**
 * The output stream used to write the file for download.
 */
interface FileDownloadOutputStream {

    /**
     * Writes `len` bytes from the specified byte array
     * starting at offset `off` to this file.
     *
     * @param b   the data.
     * @param off the start offset in the data.
     * @param len the number of bytes to write.
     * @throws IOException if an I/O error occurs.
     */
    @Throws(IOException::class)
    fun write(b: ByteArray, off: Int, len: Int)

    /**
     * Flush all buffer to system and force all system buffers to synchronize with the underlying
     * device.
     *
     * This method must ensure all data whatever on buffers of VM or buffers of system for this
     * output stream must persist on the physical media, otherwise the breakpoint will not be
     * integrity.
     *
     * @throws java.io.SyncFailedException Thrown when the buffers cannot be flushed,
     *                             or because the system cannot guarantee that all the
     *                             buffers have been synchronized with physical media.
     * @see java.io.OutputStream.flush
     * @see java.io.FileDescriptor.sync
     */
    @Throws(IOException::class)
    fun flushAndSync()

    /**
     * Closes this output stream and releases any system resources associated with this stream. The
     * general contract of `close` is that it closes the output stream. A closed stream
     * cannot perform output operations and cannot be reopened.
     *
     * The `close` method of `OutputStream` does nothing.
     *
     * @throws IOException if an I/O error occurs.
     */
    @Throws(IOException::class)
    fun close()

    /**
     * Sets the file-pointer offset, measured from the beginning of this file, at which the next
     * read or write occurs.  The offset may be set beyond the end of the file. Setting the offset
     * beyond the end of the file does not change the file length.  The file length will change only
     * by writing after the offset has been set beyond the end of the file.
     *
     * @param offset the offset position, measured in bytes from the
     *               beginning of the file, at which to set the file
     *               pointer.
     * @throws IOException            if `offset` is less than
     *                                `0` or if an I/O error occurs.
     * @throws IllegalAccessException if in this output stream doesn't support this function.
     *                                You can return `false` in
     *                                FileDownloadHelper.OutputStreamCreator#supportSeek()
     *                                let the internal mechanism can predict this situation, and
     *                                handle it smoothly.
     * @see java.io.RandomAccessFile.seek
     * @see java.nio.channels.FileChannel.position
     */
    @Throws(IOException::class, IllegalAccessException::class)
    fun seek(offset: Long)

    /**
     * Sets the length of this file.
     *
     * If the present length of the file as returned by the `length` method is
     * greater than the `newLength` argument then the file will be truncated.  In this
     * case, if the file offset as returned by the `getFilePointer` method is greater
     * than `newLength` then after this method returns the offset will be equal to
     * `newLength`.
     *
     * If the present length of the file as returned by the `length` method is
     * smaller than the `newLength` argument then the file will be extended.  In this
     * case, the contents of the extended portion of the file are not defined.
     *
     * @param newLength The desired length of the file
     * @throws IOException            If an I/O error occurs
     * @throws IllegalAccessException If in this output stream doesn't support this function.
     * @see java.io.RandomAccessFile.setLength
     */
    @Throws(IOException::class, IllegalAccessException::class)
    fun setLength(newLength: Long)
}
