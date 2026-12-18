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

import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.ConnectivityManager
import android.net.NetworkInfo
import android.net.Uri
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.TestUtils.mockOkDownload
import com.liulishuo.okdownload.core.breakpoint.BlockInfo
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.breakpoint.DownloadStore
import com.liulishuo.okdownload.core.cause.ResumeFailedCause
import com.liulishuo.okdownload.core.cause.ResumeFailedCause.RESPONSE_CREATED_RANGE_NOT_FROM_0
import com.liulishuo.okdownload.core.cause.ResumeFailedCause.RESPONSE_ETAG_CHANGED
import com.liulishuo.okdownload.core.cause.ResumeFailedCause.RESPONSE_PRECONDITION_FAILED
import com.liulishuo.okdownload.core.cause.ResumeFailedCause.RESPONSE_RANGE_NOT_SUPPORTED
import com.liulishuo.okdownload.core.cause.ResumeFailedCause.RESPONSE_RESET_RANGE_NOT_FROM_0
import com.liulishuo.okdownload.core.connection.DownloadConnection
import com.liulishuo.okdownload.core.exception.NetworkPolicyException
import com.liulishuo.okdownload.core.exception.ResumeFailedException
import com.liulishuo.okdownload.core.exception.ServerCanceledException
import org.assertj.core.api.Assertions.assertThat
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class DownloadStrategyTest {

    // Kotlin `protected` members are not visible from the same package (unlike Java), so
    // determineFilename is widened to public here to be able to call and stub it.
    open class TestDownloadStrategy : DownloadStrategy() {
        public override fun determineFilename(
            responseFileName: String?,
            task: DownloadTask
        ): String = super.determineFilename(responseFileName, task)
    }

    private lateinit var strategy: TestDownloadStrategy

    @Mock
    private lateinit var task: DownloadTask

    @Mock
    private lateinit var connected: DownloadConnection.Connected

    @Mock
    private lateinit var info: BreakpointInfo

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        strategy = spy(TestDownloadStrategy())
    }

    @Test
    fun resumeAvailableResponseCheck_PreconditionFailed() {
        mockOkDownload()
        doReturn(Mockito.spy(DownloadStrategy::class.java))
            .whenever(OkDownload.with()).downloadStrategy

        val responseCheck = resumeAvailableResponseCheck()

        whenever(info.getBlock(0)).thenReturn(mock<BlockInfo>())
        whenever(connected.getResponseCode()).thenReturn(HttpURLConnection.HTTP_PRECON_FAILED)
        expectResumeFailed(RESPONSE_PRECONDITION_FAILED) { responseCheck.inspect() }
    }

    @Test
    fun resumeAvailableResponseCheck_EtagChangedFromNone() {
        val responseCheck = resumeAvailableResponseCheck()

        whenever(connected.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK)
        whenever(connected.getResponseHeaderField("Etag")).thenReturn("new-etag")
        whenever(info.getBlock(0)).thenReturn(mock<BlockInfo>())

        responseCheck.inspect()
    }

    @Test
    fun resumeAvailableResponseCheck_EtagChanged() {
        mockOkDownload()
        doReturn(Mockito.spy(DownloadStrategy::class.java))
            .whenever(OkDownload.with()).downloadStrategy

        val responseCheck = resumeAvailableResponseCheck()

        // upstream #258: etag change only counts when resuming (currentOffset > 0).
        val blockInfo: BlockInfo = mock()
        whenever(blockInfo.currentOffset).thenReturn(100L)
        whenever(info.getBlock(0)).thenReturn(blockInfo)
        whenever(connected.getResponseCode()).thenReturn(HttpURLConnection.HTTP_PARTIAL)
        whenever(connected.getResponseHeaderField("Etag")).thenReturn("new-etag")
        whenever(info.etag).thenReturn("old-etag")

        expectResumeFailed(RESPONSE_ETAG_CHANGED) { responseCheck.inspect() }
    }

    @Test
    fun resumeAvailableResponseCheck_CreatedWithoutFrom0() {
        mockOkDownload()
        doReturn(Mockito.spy(DownloadStrategy::class.java))
            .whenever(OkDownload.with()).downloadStrategy

        val responseCheck = resumeAvailableResponseCheck()

        whenever(connected.getResponseCode()).thenReturn(HttpURLConnection.HTTP_CREATED)
        val blockInfo: BlockInfo = mock()
        whenever(blockInfo.currentOffset).thenReturn(100L)
        whenever(info.getBlock(0)).thenReturn(blockInfo)
        expectResumeFailed(RESPONSE_CREATED_RANGE_NOT_FROM_0) { responseCheck.inspect() }
    }

    @Test
    fun resumeAvailableResponseCheck_ResetWithoutFrom0() {
        mockOkDownload()
        doReturn(Mockito.spy(DownloadStrategy::class.java))
            .whenever(OkDownload.with()).downloadStrategy

        val responseCheck = resumeAvailableResponseCheck()

        whenever(connected.getResponseCode()).thenReturn(HttpURLConnection.HTTP_RESET)
        val blockInfo: BlockInfo = mock()
        whenever(blockInfo.currentOffset).thenReturn(100L)
        whenever(info.getBlock(0)).thenReturn(blockInfo)
        expectResumeFailed(RESPONSE_RESET_RANGE_NOT_FROM_0) { responseCheck.inspect() }
    }

    @Test
    fun resumeAvailableResponseCheck_notPartialAndOk() {
        mockOkDownload()
        doReturn(Mockito.spy(DownloadStrategy::class.java))
            .whenever(OkDownload.with()).downloadStrategy

        val responseCheck = resumeAvailableResponseCheck()
        whenever(connected.getResponseCode()).thenReturn(501)
        whenever(info.getBlock(0)).thenReturn(mock<BlockInfo>())

        expectServerCancelled(501, 0) { responseCheck.inspect() }
    }

    @Test
    fun resumeAvailableResponseCheck_okNotFrom0() {
        mockOkDownload()
        doReturn(Mockito.spy(DownloadStrategy::class.java))
            .whenever(OkDownload.with()).downloadStrategy

        val responseCheck = resumeAvailableResponseCheck()

        whenever(connected.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK)
        val blockInfo: BlockInfo = mock()
        whenever(blockInfo.currentOffset).thenReturn(100L)
        whenever(info.getBlock(0)).thenReturn(blockInfo)
        // upstream #287: 200 on a resumed block means the server ignored Range, so it's a resume
        // failure (relaunch from beginning) rather than a server-canceled error.
        expectResumeFailed(RESPONSE_RANGE_NOT_SUPPORTED) { responseCheck.inspect() }
    }

    @Test
    fun resumeAvailableResponseCheck_okOnBlockNotStartingAt0() {
        mockOkDownload()
        doReturn(Mockito.spy(DownloadStrategy::class.java))
            .whenever(OkDownload.with()).downloadStrategy

        val responseCheck = resumeAvailableResponseCheck()

        whenever(connected.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK)
        // second block of a multi-block breakpoint, nothing downloaded on it yet
        whenever(info.getBlock(0)).thenReturn(BlockInfo(100L, 100L, 0L))
        expectResumeFailed(RESPONSE_RANGE_NOT_SUPPORTED) { responseCheck.inspect() }
    }

    @Test
    fun getPreconditionFailedCause_okWithProceed() {
        assertThat(strategy.getPreconditionFailedCause(HttpURLConnection.HTTP_OK, true, info, null))
            .isEqualTo(RESPONSE_RANGE_NOT_SUPPORTED)
        assertThat(strategy.getPreconditionFailedCause(HttpURLConnection.HTTP_OK, false, info, null))
            .isNull()
        assertThat(
            strategy.getPreconditionFailedCause(HttpURLConnection.HTTP_PARTIAL, true, info, null)
        ).isNull()
    }

    @Test
    fun getPreconditionFailedCause_etagChangedOnlyWhenProceed() {
        whenever(info.etag).thenReturn("old-etag")

        // upstream #258: nothing downloaded yet, a new etag is not a resume failure.
        assertThat(
            strategy.getPreconditionFailedCause(
                HttpURLConnection.HTTP_PARTIAL, false, info, "new-etag"
            )
        ).isNull()
        assertThat(
            strategy.getPreconditionFailedCause(
                HttpURLConnection.HTTP_PARTIAL, true, info, "new-etag"
            )
        ).isEqualTo(RESPONSE_ETAG_CHANGED)
        assertThat(
            strategy.getPreconditionFailedCause(
                HttpURLConnection.HTTP_PARTIAL, true, info, "old-etag"
            )
        ).isNull()
    }

    private fun expectServerCancelled(responseCode: Int, currentOffset: Long, block: () -> Unit) {
        val thrown = assertThrows(ServerCanceledException::class.java) { block() }
        assertThat(thrown.message).contains(
            "Response code can't handled on internal " + responseCode +
                " with current offset " + currentOffset
        )
    }

    private fun expectResumeFailed(cause: ResumeFailedCause, block: () -> Unit) {
        val thrown = assertThrows(ResumeFailedException::class.java) { block() }
        assertThat(thrown.message).contains("Resume failed because of $cause")
    }

    private fun resumeAvailableResponseCheck(): DownloadStrategy.ResumeAvailableResponseCheck =
        strategy.resumeAvailableResponseCheck(connected, 0, info)

    @Test
    fun determineBlockCount() {
        whenever(task.setConnectionCount).thenReturn(null)

        // less than 1M
        assertThat(strategy.determineBlockCount(task, 500L)).isEqualTo(1)
        assertThat(strategy.determineBlockCount(task, 900L * 1024))
            .isEqualTo(1)

        // less than 5M
        assertThat(strategy.determineBlockCount(task, 2L * 1024 * 1024))
            .isEqualTo(2)
        assertThat(strategy.determineBlockCount(task, (4.9 * 1024 * 1024).toLong())).isEqualTo(2)

        // less than 50M
        assertThat(strategy.determineBlockCount(task, 18L * 1024 * 1024))
            .isEqualTo(3)
        assertThat(strategy.determineBlockCount(task, 49L * 1024 * 1024))
            .isEqualTo(3)

        // less than 100M
        assertThat(strategy.determineBlockCount(task, 66L * 1024 * 1024))
            .isEqualTo(4)
        assertThat(strategy.determineBlockCount(task, 99L * 1024 * 1024))
            .isEqualTo(4)

        // more than 100M
        assertThat(strategy.determineBlockCount(task, 1000L * 1024 * 1024))
            .isEqualTo(5)
        assertThat(strategy.determineBlockCount(task, 5323L * 1024 * 1024))
            .isEqualTo(5)

        // task has connection count
        whenever(task.setConnectionCount).thenReturn(100)
        assertThat(strategy.determineBlockCount(task, 500L)).isEqualTo(100)
    }

    @Test
    fun isUseMultiBlock() {
        mockOkDownload()

        whenever(OkDownload.with().outputStreamFactory.supportSeek()).thenReturn(false)
        assertThat(strategy.isUseMultiBlock(false)).isFalse()

        assertThat(strategy.isUseMultiBlock(true)).isFalse()

        whenever(OkDownload.with().outputStreamFactory.supportSeek()).thenReturn(true)
        assertThat(strategy.isUseMultiBlock(true)).isTrue()
    }

    @Test
    fun validFilenameResume() {
        val taskFilename = "task-filename"
        whenever(task.filename).thenReturn(taskFilename)
        val filenameHolder: DownloadStrategy.FilenameHolder = mock()
        whenever(task.filenameHolder).thenReturn(filenameHolder)

        val storeFilename = "store-filename"

        strategy.inspectFilenameFromResume(storeFilename, task)
        verify(filenameHolder, never()).set(any())

        whenever(task.filename).thenReturn(null)
        strategy.inspectFilenameFromResume(storeFilename, task)
        verify(filenameHolder).set(storeFilename)
    }

    @Test
    fun validFilenameFromStore() {
        val holder = DownloadStrategy.FilenameHolder()
        whenever(task.url).thenReturn("url")
        whenever(task.filenameHolder).thenReturn(holder)
        val store = OkDownload.with().breakpointStore
        doReturn(null).whenever(store).getResponseFilename("url")

        assertThat(strategy.validFilenameFromStore(task)).isFalse()
        assertThat(holder.get()).isNull()

        doReturn("filename").whenever(store).getResponseFilename("url")
        assertThat(strategy.validFilenameFromStore(task)).isTrue()
        assertThat(holder.get()).isEqualTo("filename")
    }

    @Test
    fun validInfoOnCompleted_storeValid() {
        val store: DownloadStore = mock()
        val task = DownloadTask.Builder("https://jacksgong.com", "path", "name")
            .build()
        whenever(store.getAfterCompleted(task.id)).thenReturn(info)

        strategy.validInfoOnCompleted(task, store)

        assertThat(task.info).isEqualTo(info)
    }

    @Test
    fun validInfoOnCompleted_InfoNotOnStore_UriScheme() {
        val contentUri: Uri = mock()
        whenever(contentUri.scheme).thenReturn(ContentResolver.SCHEME_CONTENT)
        whenever(contentUri.path).thenReturn("content://1")
        val resolver: ContentResolver = mock()
        val okDownload = OkDownload.with()
        val context: Context = mock()
        whenever(okDownload.context).thenReturn(context)
        whenever(context.contentResolver).thenReturn(resolver)
        val cursor: Cursor = mock()
        whenever(resolver.query(contentUri, null, null, null, null)).thenReturn(cursor)
        whenever(cursor.getLong(any())).thenReturn(1L)

        val task = DownloadTask.Builder("https://jacksgong.com", contentUri)
            .build()

        strategy.validInfoOnCompleted(task, mock())

        val info = task.info!!
        assertThat(info.id).isEqualTo(task.id)
        assertThat(info.totalLength).isEqualTo(1L)
        assertThat(info.totalOffset).isEqualTo(1L)
    }

    @Test
    fun validInfoOnCompleted_InfoNotOnStore_FileScheme() {
        mockOkDownload()

        val task = spy(
            DownloadTask.Builder("https://jacksgong.com", "path", "name")
                .build()
        )

        // null file
        doReturn(null).whenever(task).file
        strategy.validInfoOnCompleted(task, mock())
        var info = task.info!!
        assertThat(info.id).isEqualTo(task.id)
        assertThat(info.totalLength).isEqualTo(0L)
        assertThat(info.totalOffset).isEqualTo(0L)

        // valid file
        val file: File = mock()
        doReturn(file).whenever(task).file
        doReturn(1L).whenever(file).length()
        strategy.validInfoOnCompleted(task, mock())
        info = task.info!!
        assertThat(info.id).isEqualTo(task.id)
        assertThat(info.totalLength).isEqualTo(1L)
        assertThat(info.totalOffset).isEqualTo(1L)
    }

    @Test
    fun validFilenameFromResponse() {
        val taskFilename = "task-filename"
        whenever(task.filename).thenReturn(taskFilename)
        val filenameHolder: DownloadStrategy.FilenameHolder = mock()
        whenever(task.filenameHolder).thenReturn(filenameHolder)

        val responseFilename = "response-filename"
        val info: BreakpointInfo = mock()
        val infoFilenameHolder: DownloadStrategy.FilenameHolder = mock()
        whenever(info.filenameHolder).thenReturn(infoFilenameHolder)

        val determineFilename = "determine-filename"
        doReturn(determineFilename).whenever(strategy).determineFilename(responseFilename, task)

        strategy.validFilenameFromResponse(responseFilename, task, info)
        verify(filenameHolder, never()).set(any())

        whenever(task.filename).thenReturn(null)
        strategy.validFilenameFromResponse(responseFilename, task, info)
        verify(filenameHolder).set(determineFilename)
        verify(infoFilenameHolder).set(determineFilename)
    }

    @Test
    fun determineFilename_tmpFilenameValid() {
        val validResponseFilename = "file name"
        var result = strategy.determineFilename(validResponseFilename, task)
        assertThat(result).isEqualTo(validResponseFilename)

        whenever(task.url).thenReturn("https://jacksgong.com/okdownload.3_1.apk?abc&ddd")
        result = strategy.determineFilename(null, task)
        assertThat(result).isEqualTo("okdownload.3_1.apk")

        whenever(task.url).thenReturn("https://jacksgong.com/dreamtobe.cn")
        result = strategy.determineFilename(null, task)
        assertThat(result).isEqualTo("dreamtobe.cn")

        whenever(task.url).thenReturn("https://jacksgong.com/?abc")
        result = strategy.determineFilename(null, task)
        assertThat(result).isNotEmpty()

        whenever(task.url)
            .thenReturn("https://jacksgong.com/android-studio-ide-171.4408382-mac.dmg")
        result = strategy.determineFilename(null, task)
        assertThat(result).isEqualTo("android-studio-ide-171.4408382-mac.dmg")
    }

    @Suppress("DEPRECATION")
    @Test
    fun inspectNetworkOnWifi() {
        val task: DownloadTask = mock()
        whenever(task.isWifiRequired).thenReturn(true)

        val context: Context = mock()
        val okDownload = OkDownload.with()
        doReturn(context).whenever(okDownload).context
        doReturn(PackageManager.PERMISSION_DENIED).whenever(context)
            .checkCallingOrSelfPermission(any())
        val thrown = assertThrows(IOException::class.java) { strategy.inspectNetworkOnWifi(task) }
        assertThat(thrown.message).contains(
            "required for access network state but don't have the " +
                "permission of Manifest.permission.ACCESS_NETWORK_STATE, please declare this " +
                "permission first on your AndroidManifest, so we can handle the case of " +
                "downloading required wifi state."
        )

        // With the former ExpectedException rule the rest of this test never ran, it is
        // asserted step by step now.
        strategy.isHasAccessNetworkStatePermission = true
        val manager: ConnectivityManager = mock()
        doReturn(manager).whenever(context).getSystemService(eq(Context.CONNECTIVITY_SERVICE))
        doReturn(null).whenever(manager).activeNetworkInfo

        val policyThrown = assertThrows(NetworkPolicyException::class.java) {
            strategy.inspectNetworkOnWifi(task)
        }
        assertThat(policyThrown.message)
            .contains("Only allows downloading this task on the wifi network type!")

        val info: NetworkInfo = mock()
        doReturn(info).whenever(manager).activeNetworkInfo
        doReturn(ConnectivityManager.TYPE_WIFI).whenever(info).type
        strategy.inspectNetworkOnWifi(task)
    }

    @Suppress("DEPRECATION")
    @Test
    fun inspectNetworkAvailable_noPermission() {
        val context: Context = mock()
        val okDownload = OkDownload.with()
        doReturn(context).whenever(okDownload).context

        val manager: ConnectivityManager = mock()
        doReturn(manager).whenever(context).getSystemService(eq(Context.CONNECTIVITY_SERVICE))
        val info: NetworkInfo = mock()
        doReturn(info).whenever(manager).activeNetworkInfo
        doReturn(true).whenever(info).isConnected

        strategy.isHasAccessNetworkStatePermission = false

        strategy.inspectNetworkAvailable()
    }

    @Suppress("DEPRECATION")
    @Test
    fun inspectNetworkAvailable_withPermission() {
        val context: Context = mock()
        val okDownload = OkDownload.with()
        doReturn(context).whenever(okDownload).context

        val manager: ConnectivityManager = mock()
        doReturn(manager).whenever(context).getSystemService(eq(Context.CONNECTIVITY_SERVICE))
        val info: NetworkInfo = mock()
        doReturn(info).whenever(manager).activeNetworkInfo
        doReturn(true).whenever(info).isConnected

        strategy.isHasAccessNetworkStatePermission = true
        // no throw
        strategy.inspectNetworkAvailable()

        doReturn(null).whenever(context).getSystemService(eq(Context.CONNECTIVITY_SERVICE))
        // no throw
        strategy.inspectNetworkAvailable()

        doReturn(manager).whenever(context).getSystemService(eq(Context.CONNECTIVITY_SERVICE))
        doReturn(null).whenever(manager).activeNetworkInfo
        var thrown = assertThrows(UnknownHostException::class.java) {
            strategy.inspectNetworkAvailable()
        }
        assertThat(thrown.message).contains("network is not available!")

        // With the former ExpectedException rule this part never ran. The active network info is
        // restored first so that the exception is thrown because the network is not connected
        // (the intent of this step) and not because there is still no active network info.
        doReturn(info).whenever(manager).activeNetworkInfo
        doReturn(false).whenever(info).isConnected
        thrown = assertThrows(UnknownHostException::class.java) {
            strategy.inspectNetworkAvailable()
        }
        assertThat(thrown.message).contains("network is not available!")
    }
}
