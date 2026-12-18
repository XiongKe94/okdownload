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


package com.liulishuo.okdownload.core

import com.liulishuo.okdownload.DownloadTask
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.spy
import org.mockito.kotlin.whenever
import java.io.File

class IdentifiedTaskTest {
    private lateinit var task: TestIdentifiedTask
    private lateinit var another: TestIdentifiedTask
    private val url = "https://jacksgong.com"
    private val providedFile = File("/provided-path/filename")
    private val parentFile = File("/provided-path")
    private val filename = "filename"

    // Kotlin `protected` members are not visible from the same package (unlike Java), so
    // providedPathFile is widened to public here to be able to stub it.
    open inner class TestIdentifiedTask : IdentifiedTask() {
        override val id: Int get() = 0
        override val url: String get() = this@IdentifiedTaskTest.url
        public override val providedPathFile: File get() = providedFile
        override val parentFile: File get() = this@IdentifiedTaskTest.parentFile
        override val filename: String? get() = this@IdentifiedTaskTest.filename
    }

    @Before
    fun setUp() {
        task = spy(TestIdentifiedTask())
        another = spy(TestIdentifiedTask())
    }

    @Test
    fun compareIgnoreId_url() {
        whenever(another.url).thenReturn("another-url")
        assertThat(task.compareIgnoreId(another)).isFalse()

        whenever(another.url).thenReturn(url)
        assertThat(task.compareIgnoreId(another)).isTrue()
    }

    @Test
    fun compareIgnoreId_providedPathFile() {
        whenever(another.providedPathFile).thenReturn(File("/another-provided-path"))
        whenever(another.parentFile).thenReturn(File("/another-provided-path"))
        assertThat(task.compareIgnoreId(another)).isFalse()

        whenever(another.providedPathFile).thenReturn(providedFile)
        assertThat(task.compareIgnoreId(another)).isTrue()
    }

    @Test
    fun compareIgnoreId_parentPath() {
        whenever(another.providedPathFile).thenReturn(File("/another-parent-path"))

        whenever(another.parentFile).thenReturn(File("/another-parent-path"))
        assertThat(task.compareIgnoreId(another)).isFalse()

        whenever(another.parentFile).thenReturn(parentFile)
        assertThat(task.compareIgnoreId(another)).isTrue()
    }

    @Test
    fun compareIgnoreId_filename() {
        whenever(another.providedPathFile).thenReturn(File("/another-parent-path"))

        whenever(another.filename).thenReturn(null)
        assertThat(task.compareIgnoreId(another)).isFalse()

        whenever(another.filename).thenReturn("another-filename")
        assertThat(task.compareIgnoreId(another)).isFalse()

        whenever(another.filename).thenReturn(filename)
        assertThat(task.compareIgnoreId(another)).isTrue()
    }

    @Test
    fun compareIgnoreId_falseEmpty() {
        val task: IdentifiedTask = DownloadTask.mockTaskForCompare(1)
        val anotherTask: IdentifiedTask = DownloadTask.mockTaskForCompare(2)

        assertThat(task.compareIgnoreId(task)).isFalse()
        assertThat(task.compareIgnoreId(anotherTask)).isFalse()
    }
}
