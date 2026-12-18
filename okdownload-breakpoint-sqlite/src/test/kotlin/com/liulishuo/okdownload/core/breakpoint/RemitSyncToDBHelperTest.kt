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

import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.eq
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class RemitSyncToDBHelperTest {

    private lateinit var helper: RemitSyncToDBHelper

    @Mock
    private lateinit var executor: RemitSyncExecutor

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        helper = spy(RemitSyncToDBHelper(executor))
    }

    @Test
    fun shutdown() {
        helper.shutdown()
        verify(executor).shutdown()
    }

    @Test
    fun isNotFreeToDatabase() {
        whenever(executor.isFreeToDatabase(1)).thenReturn(true)
        assertThat(helper.isNotFreeToDatabase(1)).isFalse()

        whenever(executor.isFreeToDatabase(1)).thenReturn(false)
        assertThat(helper.isNotFreeToDatabase(1)).isTrue()
    }

    @Test
    fun onTaskStart() {
        val delayMillis = helper.delayMillis
        helper.onTaskStart(1)

        verify(executor).removePostWithId(eq(1))
        verify(executor).postSyncInfoDelay(eq(1), eq(delayMillis))
    }

    @Test
    fun endAndEnsureToDB() {
        whenever(executor.isFreeToDatabase(1)).thenReturn(true)
        helper.endAndEnsureToDB(1)

        verify(executor).removePostWithId(eq(1))
        verify(executor).postRemoveFreeId(eq(1))
        verify(executor, never()).postSync(eq(1))

        whenever(executor.isFreeToDatabase(2)).thenReturn(false)
        helper.endAndEnsureToDB(2)
        verify(executor).postSync(eq(2))
        verify(executor).postRemoveFreeId(eq(2))
    }

    @Test
    fun discard() {
        helper.discard(1)
        verify(executor).removePostWithId(eq(1))
        verify(executor).postRemoveInfo(eq(1))
    }
}
