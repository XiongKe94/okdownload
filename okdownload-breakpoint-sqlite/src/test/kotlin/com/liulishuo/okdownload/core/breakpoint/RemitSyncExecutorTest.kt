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

package com.liulishuo.okdownload.core.breakpoint

import android.os.Handler
import android.os.Looper
import android.os.Message
import com.liulishuo.okdownload.core.breakpoint.RemitSyncExecutor.Companion.WHAT_REMOVE_FREE_BUNCH_ID
import com.liulishuo.okdownload.core.breakpoint.RemitSyncExecutor.Companion.WHAT_REMOVE_FREE_ID
import com.liulishuo.okdownload.core.breakpoint.RemitSyncExecutor.Companion.WHAT_REMOVE_INFO
import com.liulishuo.okdownload.core.breakpoint.RemitSyncExecutor.Companion.WHAT_SYNC_BUNCH_ID
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.KArgumentCaptor
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class RemitSyncExecutorTest {

    private lateinit var executor: RemitSyncExecutor
    private val freeToDBIdList: MutableSet<Int> = HashSet()

    @Mock
    lateinit var agent: RemitSyncExecutor.RemitAgent

    @Mock
    lateinit var handler: Handler

    private lateinit var messageCaptor: KArgumentCaptor<Message>
    private lateinit var idList: MutableList<Int>

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
        executor = spy(RemitSyncExecutor(agent, handler, freeToDBIdList))
        doReturn(mock<Looper>()).whenever(handler).looper

        messageCaptor = argumentCaptor()
        idList = mutableListOf(1, 2, 3)

        var msg = Message()
        msg.what = WHAT_SYNC_BUNCH_ID
        whenever(handler.obtainMessage(WHAT_SYNC_BUNCH_ID)).thenReturn(msg)
        msg = Message()
        msg.what = WHAT_REMOVE_FREE_BUNCH_ID
        whenever(handler.obtainMessage(WHAT_REMOVE_FREE_BUNCH_ID)).thenReturn(msg)
        msg = Message()
        msg.what = WHAT_REMOVE_FREE_ID
        whenever(handler.obtainMessage(WHAT_REMOVE_FREE_ID)).thenReturn(msg)
        msg = Message()
        msg.what = WHAT_REMOVE_INFO
        whenever(handler.obtainMessage(WHAT_REMOVE_INFO)).thenReturn(msg)
    }

    @Test
    fun shutdown() {
        executor.shutdown()
        verify(handler.looper).quit()
    }

    @Test
    fun isFreeToDatabase() {
        freeToDBIdList.add(1)
        assertThat(executor.isFreeToDatabase(1)).isTrue()
        freeToDBIdList.remove(1)
        assertThat(executor.isFreeToDatabase(1)).isFalse()
    }

    @Test
    fun postSyncInfoDelay() {
        executor.postSyncInfoDelay(1, 10)
        verify(handler).sendEmptyMessageDelayed(eq(1), eq(10L))
    }

    @Test
    fun postSync() {
        executor.postSync(1)
        verify(handler).sendEmptyMessage(eq(1))

        executor.postSync(idList)
        verify(handler).sendMessage(messageCaptor.capture())

        val message = messageCaptor.firstValue
        assertThat(message.obj).isEqualTo(idList)
        assertThat(message.what).isEqualTo(WHAT_SYNC_BUNCH_ID)
    }

    @Test
    fun postRemoveInfo() {
        executor.postRemoveInfo(1)
        verify(handler).sendMessage(messageCaptor.capture())

        val message = messageCaptor.firstValue
        assertThat(message.arg1).isEqualTo(1)
        assertThat(message.what).isEqualTo(WHAT_REMOVE_INFO)
    }

    @Test
    fun postRemoveFreeIds() {
        executor.postRemoveFreeIds(idList)

        verify(handler).sendMessage(messageCaptor.capture())

        val message = messageCaptor.firstValue
        assertThat(message.obj).isEqualTo(idList)
        assertThat(message.what).isEqualTo(WHAT_REMOVE_FREE_BUNCH_ID)
    }

    @Test
    fun postRemoveFreeId() {
        executor.postRemoveFreeId(1)
        verify(handler).sendMessage(messageCaptor.capture())

        val message = messageCaptor.firstValue
        assertThat(message.arg1).isEqualTo(1)
        assertThat(message.what).isEqualTo(WHAT_REMOVE_FREE_ID)
    }

    @Test
    fun removePostWithId() {
        executor.removePostWithId(1)
        verify(handler).removeMessages(eq(1))
    }

    @Test
    fun removePostWithIds() {
        val ids = intArrayOf(1, 2, 3)
        executor.removePostWithIds(ids)
        verify(handler).removeMessages(eq(1))
        verify(handler).removeMessages(eq(2))
        verify(handler).removeMessages(eq(3))
    }

    @Test
    fun handleMessage_removeInfo() {
        val message = Message()
        message.what = WHAT_REMOVE_INFO
        message.arg1 = 1
        freeToDBIdList.add(1)

        executor.handleMessage(message)

        verify(agent).removeInfo(eq(1))
        assertThat(freeToDBIdList).isEmpty()
    }

    @Test
    fun handleMessage_removeFreeBunchId() {
        val message = Message()
        message.what = WHAT_REMOVE_FREE_BUNCH_ID
        message.obj = idList
        freeToDBIdList.addAll(idList)

        executor.handleMessage(message)

        assertThat(freeToDBIdList).isEmpty()
    }

    @Test
    fun handleMessage_removeFreeId() {
        val message = Message()
        message.what = WHAT_REMOVE_FREE_ID
        message.arg1 = 1
        freeToDBIdList.add(1)

        executor.handleMessage(message)

        assertThat(freeToDBIdList).isEmpty()
    }

    @Test
    fun handleMessage_syncBunchId() {
        val message = Message()
        message.what = WHAT_SYNC_BUNCH_ID
        message.obj = idList

        executor.handleMessage(message)

        verify(agent).syncCacheToDB(eq(idList))
        assertThat(freeToDBIdList).containsExactly(1, 2, 3)
    }

    @Test
    fun handleMessage_syncId() {
        val message = Message()
        message.what = 1

        executor.handleMessage(message)

        verify(agent).syncCacheToDB(eq(1))
        assertThat(freeToDBIdList).containsExactly(1)
    }
}
