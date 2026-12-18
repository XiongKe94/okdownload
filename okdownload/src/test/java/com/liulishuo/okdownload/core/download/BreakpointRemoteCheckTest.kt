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

import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.TestUtils.mockOkDownload
import com.liulishuo.okdownload.core.Util.RANGE_NOT_SATISFIABLE
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.ResumeFailedCause
import com.liulishuo.okdownload.core.exception.FileBusyAfterRunException
import com.liulishuo.okdownload.core.exception.ServerCanceledException
import org.assertj.core.api.Assertions.assertThat
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.net.HttpURLConnection

class BreakpointRemoteCheckTest {

    private lateinit var check: BreakpointRemoteCheck

    @Mock
    private lateinit var task: DownloadTask

    @Mock
    private lateinit var info: BreakpointInfo

    @Mock
    private lateinit var connectTrial: ConnectTrial

    private val responseFilename = "response.filename"
    private val responseEtag = "response.etag"

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        check = spy(BreakpointRemoteCheck(task, info))
        whenever(check.createConnectTrial()).thenReturn(connectTrial)

        whenever(connectTrial.responseFilename).thenReturn(responseFilename)
        whenever(connectTrial.responseEtag).thenReturn(responseEtag)
    }

    @Test
    fun check_assembleBasicData() {
        mockOkDownload()

        check.check()

        val strategy = OkDownload.with().downloadStrategy
        verify(strategy).validFilenameFromResponse(eq(responseFilename), eq(task), eq(info))
        val isChunked = connectTrial.isChunked
        verify(info).isChunked = eq(isChunked)
        verify(info).etag = eq(responseEtag)
    }

    @Test(expected = FileBusyAfterRunException::class)
    fun check_fileConflictAfterRun() {
        mockOkDownload()

        whenever(OkDownload.with().downloadDispatcher.isFileConflictAfterRun(eq(task)))
            .thenReturn(true)
        check.check()
    }

    @Test
    fun check_collectResult() {
        mockOkDownload()

        whenever(connectTrial.instanceLength).thenReturn(1L)
        whenever(connectTrial.isAcceptRange).thenReturn(true)

        check.check()

        assertThat(check.isResumable).isTrue()
        assertThat(check.cause).isNull()
        assertThat(check.instanceLength).isEqualTo(1L)
        assertThat(check.isAcceptRange).isTrue()

        val cause: ResumeFailedCause = mock()
        whenever(
            OkDownload.with().downloadStrategy
                .getPreconditionFailedCause(any(), any(), eq(info), eq(responseEtag))
        ).thenReturn(cause)
        check.check()

        assertThat(check.isResumable).isFalse()
        assertThat(check.cause).isEqualTo(cause)
    }

    @Test(expected = ServerCanceledException::class)
    fun check_serverCanceled() {
        mockOkDownload()

        whenever(OkDownload.with().downloadStrategy.isServerCanceled(0, false))
            .thenReturn(true)
        check.check()
    }

    @Test
    fun check_trialSpecialPass() {
        mockOkDownload()

        whenever(OkDownload.with().downloadStrategy.isServerCanceled(0, false))
            .thenReturn(true)

        doReturn(true).whenever(check).isTrialSpecialPass(any(), any(), any())

        check.check()
        // no exception
    }

    @Test
    fun check_okWithBreakpoint_notResumableAndNoThrow() {
        mockOkDownload()
        // upstream #287: real strategy, trial answers 200 (Range ignored) with a breakpoint.
        mockRealPreconditionStrategy()
        whenever(info.totalOffset).thenReturn(100L)
        whenever(connectTrial.responseCode).thenReturn(HttpURLConnection.HTTP_OK)

        check.check()

        assertThat(check.isResumable).isFalse()
        assertThat(check.cause).isEqualTo(ResumeFailedCause.RESPONSE_RANGE_NOT_SUPPORTED)
    }

    @Test
    fun check_preconditionFailedWithBreakpoint_notResumableAndNoThrow() {
        mockOkDownload()
        // upstream #175 #422: If-Match failed on the trial, restart instead of throwing.
        mockRealPreconditionStrategy()
        whenever(info.totalOffset).thenReturn(100L)
        whenever(connectTrial.responseCode).thenReturn(HttpURLConnection.HTTP_PRECON_FAILED)

        check.check()

        assertThat(check.isResumable).isFalse()
        assertThat(check.cause).isEqualTo(ResumeFailedCause.RESPONSE_PRECONDITION_FAILED)
    }

    @Test
    fun check_notFoundWithBreakpoint_stillServerCanceled() {
        mockOkDownload()
        mockRealPreconditionStrategy()
        whenever(info.totalOffset).thenReturn(100L)
        whenever(connectTrial.responseCode).thenReturn(HttpURLConnection.HTTP_NOT_FOUND)

        assertThrows(ServerCanceledException::class.java) { check.check() }
    }

    private fun mockRealPreconditionStrategy() {
        val strategy = spy(DownloadStrategy())
        doNothing().whenever(strategy).validFilenameFromResponse(any(), any(), any())
        doReturn(strategy).whenever(OkDownload.with()).downloadStrategy
    }

    @Test
    fun isRestartFromBeginningPass() {
        val cause = ResumeFailedCause.RESPONSE_PRECONDITION_FAILED
        assertThat(check.isRestartFromBeginningPass(HttpURLConnection.HTTP_OK, cause)).isTrue()
        assertThat(check.isRestartFromBeginningPass(HttpURLConnection.HTTP_PRECON_FAILED, cause))
            .isTrue()
        assertThat(check.isRestartFromBeginningPass(HttpURLConnection.HTTP_OK, null)).isFalse()
        assertThat(check.isRestartFromBeginningPass(HttpURLConnection.HTTP_NOT_FOUND, cause))
            .isFalse()
        assertThat(check.isRestartFromBeginningPass(500, cause)).isFalse()
    }

    @Test
    fun isTrialSpecialPass() {
        assertThat(check.isTrialSpecialPass(RANGE_NOT_SATISFIABLE, 0, true)).isTrue()
        assertThat(check.isTrialSpecialPass(RANGE_NOT_SATISFIABLE, -1, true)).isFalse()
        assertThat(check.isTrialSpecialPass(RANGE_NOT_SATISFIABLE, 0, false)).isFalse()
        assertThat(check.isTrialSpecialPass(RANGE_NOT_SATISFIABLE, -1, false)).isFalse()
        assertThat(check.isTrialSpecialPass(HttpURLConnection.HTTP_PARTIAL, 0, true)).isFalse()
    }

    @Test(expected = IllegalStateException::class)
    fun getCauseOrThrown() {
        val failedCause: ResumeFailedCause = mock()
        check.cause = failedCause
        assertThat(check.getCauseOrThrow()).isEqualTo(failedCause)

        check.cause = null
        check.getCauseOrThrow()
    }
}
