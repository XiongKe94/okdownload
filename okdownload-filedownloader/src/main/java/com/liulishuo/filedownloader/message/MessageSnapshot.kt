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

package com.liulishuo.filedownloader.message

import android.os.Parcel
import com.liulishuo.filedownloader.model.FileDownloadStatus
import java.util.Locale

/**
 * The message snapshot.
 */
abstract class MessageSnapshot internal constructor(final override val id: Int) : IMessageSnapshot {

    protected var largeFile: Boolean = false

    internal constructor(parcel: Parcel) : this(parcel.readInt())

    override val throwable: Throwable?
        get() = throw NoFieldException("getThrowable", this)

    override val retryingTimes: Int
        get() = throw NoFieldException("getRetryingTimes", this)

    override val isResuming: Boolean
        get() = throw NoFieldException("isResuming", this)

    override val etag: String?
        get() = throw NoFieldException("getEtag", this)

    override val largeSofarBytes: Long
        get() = throw NoFieldException("getLargeSofarBytes", this)

    override val largeTotalBytes: Long
        get() = throw NoFieldException("getLargeTotalBytes", this)

    override val smallSofarBytes: Int
        get() = throw NoFieldException("getSmallSofarBytes", this)

    override val smallTotalBytes: Int
        get() = throw NoFieldException("getSmallTotalBytes", this)

    override val isReusedDownloadedFile: Boolean
        get() = throw NoFieldException("isReusedDownloadedFile", this)

    override val fileName: String?
        get() = throw NoFieldException("getFileName", this)

    override val isLargeFile: Boolean
        get() = largeFile

    fun interface IWarnMessageSnapshot {
        fun turnToPending(): MessageSnapshot
    }

    class NoFieldException internal constructor(methodName: String, snapshot: MessageSnapshot) :
        IllegalStateException(
            String.format(
                Locale.ENGLISH,
                "There isn't a field for '%s' in this message %d %d %s",
                methodName, snapshot.id, snapshot.status, snapshot.javaClass.name
            )
        )

    // Started Snapshot
    class StartedMessageSnapshot : MessageSnapshot {

        internal constructor(id: Int) : super(id)

        internal constructor(parcel: Parcel) : super(parcel)

        override val status: Byte
            get() = FileDownloadStatus.started
    }
}
