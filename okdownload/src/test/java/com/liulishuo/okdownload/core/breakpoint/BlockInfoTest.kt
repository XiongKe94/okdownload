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

import com.liulishuo.okdownload.core.Util.CHUNKED_CONTENT_LENGTH
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test

class BlockInfoTest {

    private lateinit var info: BlockInfo

    @Before
    fun setup() {
        info = BlockInfo(0, 1000, 0)
    }

    @Test
    fun increase() {
        info.increaseCurrentOffset(123)
        assertThat(info.currentOffset).isEqualTo(123L)
    }

    @Test
    fun copyNotClone() {
        info.increaseCurrentOffset(1)
        val copy = info.copy()
        copy.increaseCurrentOffset(1)

        assertThat(info.currentOffset).isEqualTo(1L)
        assertThat(copy.currentOffset).isEqualTo(2L)
    }

    @Test
    fun getRangeRight() {
        var info = BlockInfo(0, 3, 1)
        assertThat(info.rangeRight).isEqualTo(2L)

        info = BlockInfo(12, 6, 2)
        assertThat(info.rangeRight).isEqualTo(17L)
    }

    @Test
    fun chunked() {
        val info = BlockInfo(0, CHUNKED_CONTENT_LENGTH, 0)
        assertThat(info.contentLength).isEqualTo(CHUNKED_CONTENT_LENGTH)
        assertThat(info.rangeRight).isEqualTo(CHUNKED_CONTENT_LENGTH)
    }
}
