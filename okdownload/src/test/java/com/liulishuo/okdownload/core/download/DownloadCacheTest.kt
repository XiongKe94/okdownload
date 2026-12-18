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


package com.liulishuo.okdownload.core.download

import com.liulishuo.okdownload.core.exception.FileBusyAfterRunException
import com.liulishuo.okdownload.core.exception.PreAllocateException
import com.liulishuo.okdownload.core.exception.ResumeFailedException
import com.liulishuo.okdownload.core.exception.ServerCanceledException
import com.liulishuo.okdownload.core.file.MultiPointOutputStream
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.IOException

class DownloadCacheTest {
    private lateinit var cache: DownloadCache

    @Mock
    private lateinit var outputStream: MultiPointOutputStream

    @Mock
    private lateinit var realCause: IOException

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        cache = spy(DownloadCache(outputStream))
    }

    @Test
    fun getOutputStream() {
        assertThat(cache.outputStream).isEqualTo(outputStream)
    }

    @Test
    fun setRedirectLocation() {
        val redirectLocation = "redirectLocation"
        cache.redirectLocation = redirectLocation
        assertThat(cache.redirectLocation).isEqualTo(redirectLocation)
    }

    @Test
    fun setPreconditionFailed() {
        assertThat(cache.isInterrupt).isFalse()
        cache.setPreconditionFailed(realCause)
        assertThat(cache.realCause).isEqualTo(realCause)
        assertThat(cache.isInterrupt).isTrue()
    }

    @Test
    fun setUserCanceled() {
        assertThat(cache.isInterrupt).isFalse()
        assertThat(cache.isUserCanceled).isFalse()
        cache.setUserCanceled()
        assertThat(cache.isUserCanceled).isTrue()
        assertThat(cache.isInterrupt).isTrue()
    }

    @Test
    fun setFileBusyAfterRun() {
        assertThat(cache.isInterrupt).isFalse()
        cache.setFileBusyAfterRun()
        assertThat(cache.isInterrupt).isTrue()
    }

    @Test
    fun setServerCanceled() {
        assertThat(cache.isInterrupt).isFalse()
        cache.setServerCanceled(realCause)
        assertThat(cache.isInterrupt).isTrue()
    }

    @Test
    fun setUnknownError() {
        assertThat(cache.isInterrupt).isFalse()
        cache.setUnknownError(realCause)
        assertThat(cache.isInterrupt).isTrue()
    }

    @Test
    fun setPreAllocateFailed() {
        assertThat(cache.isInterrupt).isFalse()
        cache.setPreAllocateFailed(realCause)
        assertThat(cache.isInterrupt).isTrue()
    }

    @Test
    fun catchException_userCanceled() {
        whenever(cache.isUserCanceled).thenReturn(true)
        val ioException: IOException = mock()

        cache.catchException(ioException)

        verify(cache, never()).setUnknownError(ioException)
    }

    @Test
    fun catchException_ResumeFailed() {
        val exception: ResumeFailedException = mock()

        cache.catchException(exception)

        verify(cache).setPreconditionFailed(eq(exception))
    }

    @Test
    fun catchException_ServerCanceled() {
        val exception: ServerCanceledException = mock()

        cache.catchException(exception)

        verify(cache).setServerCanceled(eq(exception))
    }

    @Test
    fun catchException_fileBusy() {
        val exception = FileBusyAfterRunException.SIGNAL

        cache.catchException(exception)

        verify(cache).setFileBusyAfterRun()
    }

    @Test
    fun catchException_preAllocateFailed() {
        val exception: PreAllocateException = mock()

        cache.catchException(exception)

        verify(cache).setPreAllocateFailed(eq(exception))
    }

    @Test
    fun catchException_othersException() {
        val exception: IOException = mock()

        cache.catchException(exception)

        verify(cache).setUnknownError(eq(exception))
    }
}
