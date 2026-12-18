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

package com.liulishuo.filedownloader.exception

import java.io.IOException
import java.util.Locale

/**
 * Throw this exception, when the downloading file is too large to store, in other words,
 * the free space is less than the length of the downloading file.
 *
 * When the resource is non-Chunked(normally), we will check the space and handle this problem
 * before fetch data from the input stream:
 * When the resource is chunked, we will handle this problem when the free space is not enough to
 * store the following chunk:
 */
class FileDownloadOutOfSpaceException : IOException {

    /**
     * The free space in bytes.
     */
    val freeSpaceBytes: Long

    /**
     * The required space in bytes use to store the datum will be fetched.
     */
    val requiredSpaceBytes: Long

    /**
     * In normal Case: The value of breakpoint, which has already downloaded by past, if the
     * value is more than 0, it must be resuming from breakpoint.
     * For Chunked Resource(Streaming media):
     * The value would be the filled size.
     */
    val breakpointBytes: Long

    constructor(
        freeSpaceBytes: Long,
        requiredSpaceBytes: Long,
        breakpointBytes: Long,
        cause: Throwable?
    ) : super(buildMessage(freeSpaceBytes, requiredSpaceBytes, breakpointBytes), cause) {
        this.freeSpaceBytes = freeSpaceBytes
        this.requiredSpaceBytes = requiredSpaceBytes
        this.breakpointBytes = breakpointBytes
    }

    constructor(
        freeSpaceBytes: Long,
        requiredSpaceBytes: Long,
        breakpointBytes: Long
    ) : super(buildMessage(freeSpaceBytes, requiredSpaceBytes, breakpointBytes)) {
        this.freeSpaceBytes = freeSpaceBytes
        this.requiredSpaceBytes = requiredSpaceBytes
        this.breakpointBytes = breakpointBytes
    }

    private companion object {
        fun buildMessage(
            freeSpaceBytes: Long,
            requiredSpaceBytes: Long,
            breakpointBytes: Long
        ): String = String.format(
            Locale.ENGLISH,
            "The file is too large to store, breakpoint in bytes:  %d, required space in bytes: "
                + "%d, but free space in bytes: %d",
            breakpointBytes, requiredSpaceBytes, freeSpaceBytes
        )
    }
}
