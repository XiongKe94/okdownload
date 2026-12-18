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

import android.net.Uri
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class OkDownloadProviderTest {

    private lateinit var provider: OkDownloadProvider

    @Mock
    lateinit var uri: Uri

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
        provider = OkDownloadProvider()
    }

    @Test
    fun onCreate() {
        assertThat(provider.onCreate()).isTrue()
    }

    @Test
    fun query() {
        assertThat(provider.query(uri, null, null, null, null)).isNull()
    }

    @Test
    fun getType() {
        assertThat(provider.getType(uri)).isNull()
    }

    @Test
    fun insert() {
        assertThat(provider.insert(uri, null)).isNull()
    }

    @Test
    fun delete() {
        assertThat(provider.delete(uri, null, null)).isZero()
    }

    @Test
    fun update() {
        assertThat(provider.update(uri, null, null, null)).isZero()
    }
}
