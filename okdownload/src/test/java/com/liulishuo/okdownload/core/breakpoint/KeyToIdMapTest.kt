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

import android.net.Uri
import android.util.SparseArray
import com.liulishuo.okdownload.DownloadTask
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class KeyToIdMapTest {

    private lateinit var map: KeyToIdMap

    private lateinit var keyToIdMap: HashMap<String, Int>
    private lateinit var idToKeyMap: SparseArray<String>

    private lateinit var task: DownloadTask

    @Before
    fun setup() {
        keyToIdMap = HashMap()
        idToKeyMap = SparseArray()

        map = KeyToIdMap(keyToIdMap, idToKeyMap)

        task = mock()
        whenever(task.url).thenReturn("url")
        whenever(task.uri).thenReturn(Uri.fromFile(File("./file")))
        whenever(task.filename).thenReturn(null)
    }

    @Test
    fun get() {
        assertThat(map.get(task)).isNull()

        keyToIdMap[map.generateKey(task)] = 1
        assertThat(map.get(task)).isEqualTo(1)
    }

    @Test
    fun remove() {
        idToKeyMap.put(1, map.generateKey(task))
        keyToIdMap[map.generateKey(task)] = 1
        map.remove(1)

        assertThat(keyToIdMap).isEmpty()
        assertThat(idToKeyMap.size()).isZero()
    }

    @Test
    fun add() {
        val key = map.generateKey(task)

        map.add(task, 1)

        assertThat(keyToIdMap).containsKeys(key)
        assertThat(keyToIdMap).containsValues(1)
        assertThat(idToKeyMap.size()).isOne()
        assertThat(idToKeyMap.get(1)).isEqualTo(key)
    }
}
