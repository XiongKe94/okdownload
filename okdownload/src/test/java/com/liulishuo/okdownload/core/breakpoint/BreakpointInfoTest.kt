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

import com.liulishuo.okdownload.DownloadTask
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.whenever
import java.io.File

class BreakpointInfoTest {

    @Test
    fun getPath() {
        var info = BreakpointInfo(0, "", File(""), null)
        assertThat(info.file).isNull()

        val parentPath = "/sdcard"
        val filename = "abc"
        info = BreakpointInfo(0, "", File(parentPath), filename)
        assertThat(info.file).isEqualTo(File(parentPath, filename))
    }

    @Test
    fun copyNotClone() {
        val info = BreakpointInfo(0, "", File(""), null)
        info.addBlock(BlockInfo(0, 0, 0))
        info.isChunked = true

        val copy = info.copy()

        assertThat(info.getBlock(0)).isNotEqualTo(copy.getBlock(0))
        assertThat(copy.isChunked).isTrue()
    }

    @Test
    fun getTotalOffset() {
        val info = BreakpointInfo(0, "", File(""), null)
        info.addBlock(BlockInfo(0, 10, 10))
        info.addBlock(BlockInfo(10, 18, 18))
        info.addBlock(BlockInfo(28, 66, 66))
        assertThat(info.totalOffset).isEqualTo(94L)
    }

    @Test
    fun getTotalLength_chunked() {
        val info = spy(BreakpointInfo(0, "", File(""), null))
        whenever(info.isChunked).thenReturn(true)
        doReturn(1L).whenever(info).totalOffset
        assertThat(info.totalLength).isEqualTo(1L)
    }

    @Test
    fun getTotalLength() {
        val info = BreakpointInfo(0, "", File(""), null)
        info.addBlock(BlockInfo(0, 10, 0))
        info.addBlock(BlockInfo(10, 18, 2))
        info.addBlock(BlockInfo(28, 66, 20))

        assertThat(info.totalLength).isEqualTo(94L)
    }

    @Test
    fun isSameFrom() {
        var info = BreakpointInfo(1, "url", File("p-path"), "filename")
        val task: DownloadTask = mock()

        // no filename -> false
        whenever(task.url).thenReturn("url")
        whenever(task.parentFile).thenReturn(File("p-path"))
        assertThat(info.isSameFrom(task)).isFalse()

        // same filename -> true
        whenever(task.filename).thenReturn("filename")
        assertThat(info.isSameFrom(task)).isTrue()

        // is directory but provided same filename -> true
        whenever(task.isFilenameFromResponse).thenReturn(true)
        assertThat(info.isSameFrom(task)).isTrue()

        info = BreakpointInfo(1, "url", File("p-path"), null)
        assertThat(info.isSameFrom(task)).isFalse()

        // not directory with filename -> false (don't know whether same yet)
        whenever(task.isFilenameFromResponse).thenReturn(false)
        assertThat(info.isSameFrom(task)).isFalse()

        // is directory and no filename -> true
        whenever(task.filename).thenReturn(null)
        whenever(task.isFilenameFromResponse).thenReturn(true)
        assertThat(info.isSameFrom(task)).isTrue()

        // not same url -> false
        whenever(task.url).thenReturn("not-same-url")
        assertThat(info.isSameFrom(task)).isFalse()
    }

    @Test
    fun copyWithReplaceId() {
        val info = BreakpointInfo(1, "url", File("/p-path/"), "filename")
        val oldBlockInfo = BlockInfo(0, 1, 0)
        info.addBlock(oldBlockInfo)
        info.isChunked = true

        val anotherInfo = info.copyWithReplaceId(2)

        assertThat(anotherInfo).isNotEqualTo(info)
        assertThat(anotherInfo.id).isEqualTo(2)
        assertThat(anotherInfo.url).isEqualTo("url")
        assertThat(anotherInfo.file).isEqualTo(File("/p-path/filename"))
        assertThat(anotherInfo.blockCount).isEqualTo(1)
        assertThat(anotherInfo.isChunked).isTrue()

        val newBlockInfo = anotherInfo.getBlock(0)
        assertThat(newBlockInfo).isNotEqualTo(oldBlockInfo)
        assertThat(newBlockInfo.rangeLeft).isEqualTo(oldBlockInfo.rangeLeft)
        assertThat(newBlockInfo.rangeRight).isEqualTo(oldBlockInfo.rangeRight)
    }

    @Test
    fun copyWithReplaceIdAndUrl() {
        val info = BreakpointInfo(1, "url", File("/p-path/"), "filename")
        val oldBlockInfo = BlockInfo(0, 1, 0)
        info.addBlock(oldBlockInfo)
        info.isChunked = true

        val anotherInfo = info.copyWithReplaceIdAndUrl(2, "anotherUrl")

        assertThat(anotherInfo).isNotEqualTo(info)
        assertThat(anotherInfo.id).isEqualTo(2)
        assertThat(anotherInfo.url).isEqualTo("anotherUrl")
        assertThat(anotherInfo.file).isEqualTo(File("/p-path/filename"))
        assertThat(anotherInfo.blockCount).isEqualTo(1)
        assertThat(anotherInfo.isChunked).isTrue()

        val newBlockInfo = anotherInfo.getBlock(0)
        assertThat(newBlockInfo).isNotEqualTo(oldBlockInfo)
        assertThat(newBlockInfo.rangeLeft).isEqualTo(oldBlockInfo.rangeLeft)
        assertThat(newBlockInfo.rangeRight).isEqualTo(oldBlockInfo.rangeRight)
    }

    @Test
    fun blockInfoList_mutateWhileIterating_noConcurrentModification() {
        // upstream #350 #143: the list is mutated on the download thread while other threads
        // iterate it (copy/toString/totalOffset), simulate it deterministically here.
        val info = BreakpointInfo(1, "url", File("p-path"), "filename")
        val block: BlockInfo = mock()
        whenever(block.copy()).then {
            info.addBlock(BlockInfo(0, 1))
            BlockInfo(0, 1)
        }
        info.addBlock(block)

        val copy = info.copy()

        assertThat(copy.blockCount).isEqualTo(1)
        assertThat(info.blockCount).isEqualTo(2)
    }
}
