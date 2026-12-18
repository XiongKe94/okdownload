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


package com.liulishuo.okdownload

import com.liulishuo.okdownload.core.connection.DownloadConnection
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.net.HttpURLConnection
import java.net.ProtocolException
import javax.net.ssl.HttpsURLConnection

class RedirectUtilTest {

    @Test
    fun isRedirect() {
        assertTrue(RedirectUtil.isRedirect(HttpURLConnection.HTTP_MOVED_PERM))
        assertTrue(RedirectUtil.isRedirect(HttpURLConnection.HTTP_MOVED_TEMP))
        assertTrue(RedirectUtil.isRedirect(HttpURLConnection.HTTP_SEE_OTHER))
        assertTrue(RedirectUtil.isRedirect(HttpURLConnection.HTTP_MULT_CHOICE))
        assertTrue(RedirectUtil.isRedirect(RedirectUtil.HTTP_TEMPORARY_REDIRECT))
        assertTrue(RedirectUtil.isRedirect(RedirectUtil.HTTP_PERMANENT_REDIRECT))
        assertFalse(RedirectUtil.isRedirect(HttpsURLConnection.HTTP_ACCEPTED))
    }

    @Test
    fun getRedirectedUrl_thrownProtocolException() {
        val connected: DownloadConnection.Connected = mock()
        whenever(connected.getResponseHeaderField("Location")).thenReturn(null)
        assertThatThrownBy { RedirectUtil.getRedirectedUrl(connected, 302) }
            .isInstanceOf(ProtocolException::class.java)
            .hasMessageContaining("Response code is 302 but can't find Location field")
    }

    @Test
    fun getRedirectUrl() {
        val redirectUrl = "http://redirect"
        val connected: DownloadConnection.Connected = mock()
        whenever(connected.getResponseHeaderField("Location")).thenReturn(redirectUrl)
        assertEquals(RedirectUtil.getRedirectedUrl(connected, 302), redirectUrl)
    }
}
