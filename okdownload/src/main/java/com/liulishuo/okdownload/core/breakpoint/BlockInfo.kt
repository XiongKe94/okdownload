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

package com.liulishuo.okdownload.core.breakpoint

import androidx.annotation.IntRange
import com.liulishuo.okdownload.core.Util.CHUNKED_CONTENT_LENGTH
import java.util.concurrent.atomic.AtomicLong

class BlockInfo(
    @param:IntRange(from = 0) val startOffset: Long,
    @param:IntRange(from = 0) val contentLength: Long,
    @IntRange(from = 0) currentOffset: Long = 0
) {
    private val currentOffsetAtomic: AtomicLong

    init {
        if (startOffset < 0 || (contentLength < 0 && contentLength != CHUNKED_CONTENT_LENGTH) ||
            currentOffset < 0
        ) {
            throw IllegalArgumentException()
        }
        currentOffsetAtomic = AtomicLong(currentOffset)
    }

    val currentOffset: Long get() = currentOffsetAtomic.get()

    val rangeLeft: Long get() = startOffset + currentOffsetAtomic.get()

    // upstream #339 #345: a chunked block has no right bound.
    val rangeRight: Long
        get() = if (contentLength == CHUNKED_CONTENT_LENGTH) {
            CHUNKED_CONTENT_LENGTH
        } else {
            startOffset + contentLength - 1
        }

    fun increaseCurrentOffset(@IntRange(from = 1) increaseLength: Long) {
        currentOffsetAtomic.addAndGet(increaseLength)
    }

    fun resetBlock() {
        currentOffsetAtomic.set(0)
    }

    fun copy(): BlockInfo = BlockInfo(startOffset, contentLength, currentOffsetAtomic.get())

    override fun toString(): String =
        "[$startOffset, $rangeRight)-current:$currentOffsetAtomic"
}
