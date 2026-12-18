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

import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test

class PreAllocateExceptionTest {

    private lateinit var exception: PreAllocateException
    private val freeSpace = 1L
    private val requireSpace = 2L

    @Before
    fun setup() {
        exception = PreAllocateException(requireSpace, freeSpace)
    }

    @Test
    fun construct() {
        assertThat(exception.message).isEqualTo(
            "There is Free space less than Require space: $freeSpace < $requireSpace"
        )
        assertThat(exception.requireSpace).isEqualTo(requireSpace)
        assertThat(exception.freeSpace).isEqualTo(freeSpace)
    }
}
