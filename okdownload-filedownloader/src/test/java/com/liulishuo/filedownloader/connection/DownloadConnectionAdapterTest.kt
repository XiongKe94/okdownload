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

package com.liulishuo.filedownloader.connection

import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.core.connection.DownloadConnection
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoMoreInteractions
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class DownloadConnectionAdapterTest {

    private lateinit var connectionFactory: DownloadConnection.Factory

    @Before
    fun setup() {
        connectionFactory = mock()
        val okDownload: OkDownload = mock()
        whenever(okDownload.connectionFactory).thenReturn(connectionFactory)
        OkDownload.singleton = okDownload
    }

    @After
    fun tearDown() {
        OkDownload.singleton = null
    }

    @Test
    fun handleRedirect_multiHop_followsLocationOfLatestResponse() {
        val originalConnection = mockFileDownloadConnection(
            HttpURLConnection.HTTP_MOVED_TEMP, location = URL_A
        )
        val connectionA = mockFileDownloadConnection(
            HttpURLConnection.HTTP_MOVED_TEMP, location = URL_B
        )
        val finalInputStream = ByteArrayInputStream(byteArrayOf(1, 2, 3))
        val connectionB = mockFileDownloadConnection(HttpURLConnection.HTTP_OK)
        whenever(connectionB.getInputStream()).thenReturn(finalInputStream)

        val adapterA = DownloadConnectionAdapter(connectionA, DownloadConnectionAdapter.RedirectHandler())
        val adapterB = DownloadConnectionAdapter(connectionB, DownloadConnectionAdapter.RedirectHandler())
        doReturn(adapterA).whenever(connectionFactory).create(URL_A)
        doReturn(adapterB).whenever(connectionFactory).create(URL_B)

        val adapter = DownloadConnectionAdapter(
            originalConnection, DownloadConnectionAdapter.RedirectHandler()
        )
        val connected = adapter.execute()

        // the factory is asked for A (from the original response) and then B (from A's response)
        inOrder(connectionFactory) {
            verify(connectionFactory).create(URL_A)
            verify(connectionFactory).create(URL_B)
        }
        verifyNoMoreInteractions(connectionFactory)

        assertThat(connected.redirectLocation).isEqualTo(URL_B)
        assertThat(connected.getResponseCode()).isEqualTo(HttpURLConnection.HTTP_OK)
        assertThat(connected.getInputStream()).isSameAs(finalInputStream)

        // each hop's Location is read before its connection is released
        inOrder(originalConnection) {
            verify(originalConnection).getResponseHeaderField("Location")
            verify(originalConnection).ending()
        }
        inOrder(connectionA) {
            verify(connectionA).execute()
            verify(connectionA).getResponseHeaderField("Location")
            verify(connectionA).ending()
        }
        verify(connectionA).setRequestMethod("GET")
        verify(connectionB).setRequestMethod("GET")
        verify(connectionB).execute()
        verify(connectionB, never()).ending()

        // releasing the adapter releases the final connection
        adapter.release()
        verify(connectionB).ending()
    }

    private fun mockFileDownloadConnection(
        responseCode: Int,
        location: String? = null
    ): FileDownloadConnection {
        val connection: FileDownloadConnection = mock()
        whenever(connection.getResponseCode()).thenReturn(responseCode)
        whenever(connection.getResponseHeaderField("Location")).thenReturn(location)
        whenever(connection.requestHeaderFields).thenReturn(emptyMap())
        return connection
    }

    private companion object {
        const val URL_A = "https://a.example.com/file"
        const val URL_B = "https://b.example.com/file"
    }
}
