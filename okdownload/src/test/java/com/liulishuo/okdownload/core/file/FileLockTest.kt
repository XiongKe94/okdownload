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

import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.concurrent.atomic.AtomicInteger

class FileLockTest {

    private lateinit var fileLock: FileLock
    private val fileLockCountMap: MutableMap<String?, AtomicInteger> = HashMap()
    private val waitThreadForFileLockMap: MutableMap<String?, Thread> = HashMap()

    private val filePath1 = "filepath1"
    private val filePath2 = "filepath2"

    @Mock
    private lateinit var lockedThread: Thread

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        fileLock = spy(FileLock(fileLockCountMap, waitThreadForFileLockMap))
        doNothing().whenever(fileLock).park()
        doNothing().whenever(fileLock).unpark(any())
    }

    @Test
    fun increaseLock() {
        fileLock.increaseLock(filePath1)
        assertThat(fileLockCountMap[filePath1]!!.get()).isOne()

        fileLock.increaseLock(filePath1)
        assertThat(fileLockCountMap[filePath1]!!.get()).isEqualTo(2)

        fileLock.increaseLock(filePath2)
        assertThat(fileLockCountMap[filePath2]!!.get()).isOne()

        fileLock.increaseLock(filePath2)
        assertThat(fileLockCountMap[filePath2]!!.get()).isEqualTo(2)
    }

    @Test
    fun decreaseLock() {
        waitThreadForFileLockMap[filePath1] = lockedThread

        fileLock.decreaseLock(filePath1)
        assertThat(fileLockCountMap[filePath1]).isNull()

        fileLockCountMap[filePath1] = AtomicInteger(2)
        fileLock.decreaseLock(filePath1) //1
        assertThat(fileLockCountMap[filePath1]!!.get()).isOne()
        fileLock.decreaseLock(filePath1) //null
        assertThat(fileLockCountMap[filePath1]).isNull()
        verify(fileLock).unpark(eq(lockedThread))
        assertThat(waitThreadForFileLockMap.isEmpty()).isTrue()

        fileLock.decreaseLock(filePath2)
        assertThat(fileLockCountMap[filePath2]).isNull()
    }

    @Test
    fun waitForRelease() {
        fileLock.waitForRelease(filePath1)
        verify(fileLock, never()).park() // no lock
        assertThat(waitThreadForFileLockMap.isEmpty()).isTrue()

        fileLockCountMap[filePath1] = AtomicInteger(1)
        doReturn(false, true).whenever(fileLock).isNotLocked(any())

        fileLock.waitForRelease(filePath1)

        assertThat(waitThreadForFileLockMap[filePath1]).isEqualTo(Thread.currentThread())
        verify(fileLock).park()
    }
}
