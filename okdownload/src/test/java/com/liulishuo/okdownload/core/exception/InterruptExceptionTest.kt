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


package com.liulishuo.okdownload.core.exception

import com.liulishuo.okdownload.core.NamedRunnable
import org.assertj.core.api.Assertions.assertThat
import org.junit.Assert
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class InterruptExceptionTest {

    @Test
    fun printStackTrace() {
        assertThat(InterruptException.SIGNAL.message).isEqualTo("Interrupted")

        val thrown = assertThrows(IllegalAccessError::class.java) {
            InterruptException.SIGNAL.printStackTrace()
        }
        assertThat(thrown.message).contains("Stack is ignored for signal")
    }

    @Test
    fun testInterruptedStatus() {
        val latch = CountDownLatch(1)
        val r1 = Thread(object : NamedRunnable("test runnable") {
            override fun execute() {
                latch.countDown()
                Thread.sleep(100)
            }

            override fun interrupted(e: InterruptedException) {}

            override fun finished() {
                Assert.assertTrue(Thread.currentThread().isInterrupted)
            }
        })
        r1.start()
        try {
            latch.await(100, TimeUnit.MILLISECONDS)
            r1.interrupt()
            r1.join()
        } catch (ignored: Exception) {
        }
    }
}
