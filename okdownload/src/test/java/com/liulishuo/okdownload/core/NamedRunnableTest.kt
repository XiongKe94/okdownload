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

import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class NamedRunnableTest {

    // Kotlin `protected` members are not visible from the same package (unlike Java), so the
    // test uses a subclass which widens the visibility of the abstract hooks to verify them.
    open class TestNamedRunnable(name: String) : NamedRunnable(name) {
        public override fun execute() {}

        public override fun interrupted(e: InterruptedException) {}

        public override fun finished() {}
    }

    private lateinit var runnable: TestNamedRunnable

    @Before
    fun setup() {
        val name = "name"
        runnable = spy(TestNamedRunnable(name))
    }

    @Test
    fun run_nonInterrupt() {
        Thread.currentThread().name = "oldName"
        runnable.run()

        verify(runnable).execute()
        verify(runnable, never()).interrupted(any())
        verify(runnable).finished()
        assertThat(Thread.currentThread().name).isEqualTo("oldName")
    }

    @Test
    fun run_interrupt() {
        doAnswer { throw InterruptedException() }.whenever(runnable).execute()

        runnable.run()
        verify(runnable).execute()
        verify(runnable).interrupted(any())
        verify(runnable).finished()
    }
}
