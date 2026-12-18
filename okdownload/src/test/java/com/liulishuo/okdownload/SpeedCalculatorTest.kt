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

import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.spy
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class SpeedCalculatorTest {

    private lateinit var calculator: SpeedCalculator

    @Before
    fun setup() {
        calculator = spy(SpeedCalculator())
    }

    @Test
    fun calculate() {
        var now = 66L
        val firstTimestamp = now
        doReturn(now).whenever(calculator).nowMillis()

        calculator.downloading(10)

        assertThat(calculator.timestamp).isEqualTo(firstTimestamp)
        assertThat(calculator.beginTimestamp).isEqualTo(firstTimestamp)
        assertThat(calculator.increaseBytes).isEqualTo(10L)
        assertThat(calculator.allIncreaseBytes).isEqualTo(10L)

        calculator.downloading(20)

        assertThat(calculator.timestamp).isEqualTo(now)
        assertThat(calculator.beginTimestamp).isEqualTo(now)
        assertThat(calculator.increaseBytes).isEqualTo(30L)
        assertThat(calculator.allIncreaseBytes).isEqualTo(30L)

        // 30/1*1000
        assertThat(calculator.getInstantBytesPerSecondAndFlush()).isEqualTo(30000L)

        calculator.downloading(60)

        now = 86
        doReturn(now).whenever(calculator).nowMillis()

        // 60/(86-66)*1000
        assertThat(calculator.getInstantBytesPerSecondAndFlush()).isEqualTo(3000L)
        assertThat(calculator.timestamp).isEqualTo(now)
        assertThat(calculator.beginTimestamp).isEqualTo(firstTimestamp)

        now = 96
        doReturn(now).whenever(calculator).nowMillis()

        calculator.downloading(10)
        calculator.endTask()

        // 10/(96-86)*1000
        assertThat(calculator.getInstantBytesPerSecondAndFlush()).isEqualTo(1000L)
        //(10+20+60+10)
        assertThat(calculator.allIncreaseBytes).isEqualTo(100L)
        assertThat(calculator.endTimestamp).isEqualTo(96L)
        assertThat(calculator.beginTimestamp).isEqualTo(firstTimestamp)
        // (10+20+60+10)/(96-66)*1000
        assertThat(calculator.bytesPerSecondFromBegin).isEqualTo(3333L)

        calculator.reset()
        assertThat(calculator.bytesPerSecondFromBegin).isEqualTo(0L)
    }

    @Test
    fun speed() {
        var now = 66L
        doReturn(now).whenever(calculator).nowMillis()

        calculator.downloading(1000)

        now = 565
        doReturn(now).whenever(calculator).nowMillis()
        assertThat(calculator.speed()).isEqualTo("0 B/s")

        now = 566
        doReturn(now).whenever(calculator).nowMillis()
        assertThat(calculator.speed()).isEqualTo("2.0 kB/s")

        now = 1066
        doReturn(now).whenever(calculator).nowMillis()
        // because than 1 second and last speed is 2.0
        assertThat(calculator.speed()).isEqualTo("2.0 kB/s")
    }

    @Test
    fun instantSpeed() {
        doReturn("1").whenever(calculator).getSpeedWithSIAndFlush()
        assertThat(calculator.instantSpeed()).isEqualTo("1")
    }

    @Test
    fun lastSpeed() {
        calculator.bytesPerSecond = 1
        assertThat(calculator.lastSpeed()).isEqualTo("1 B/s")
    }

    @Test
    fun getInstantSpeedDurationMillis() {
        doReturn(2L).whenever(calculator).nowMillis()
        calculator.timestamp = 1
        assertThat(calculator.instantSpeedDurationMillis).isOne()
    }

    @Test
    fun getSpeedWithBinaryAndFlush() {
        doReturn(1054L).whenever(calculator).getInstantBytesPerSecondAndFlush()
        assertThat(calculator.getSpeedWithBinaryAndFlush()).isEqualTo("1.0 KiB/s")
    }

    @Test
    fun getSpeedWithSIAndFlush() {
        doReturn(1054L).whenever(calculator).getInstantBytesPerSecondAndFlush()
        assertThat(calculator.getSpeedWithSIAndFlush()).isEqualTo("1.1 kB/s")
    }

    @Test
    fun averageSpeed() {
        doReturn("1").whenever(calculator).speedFromBegin()
        assertThat(calculator.averageSpeed()).isEqualTo("1")
    }

    @Test
    fun speedFromBegin() {
        doReturn(1L).whenever(calculator).bytesPerSecondFromBegin
        assertThat(calculator.speedFromBegin()).isEqualTo("1 B/s")
    }
}
