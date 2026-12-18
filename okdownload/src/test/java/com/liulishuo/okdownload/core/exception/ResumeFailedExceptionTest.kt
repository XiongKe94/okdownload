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

import com.liulishuo.okdownload.core.cause.ResumeFailedCause
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class ResumeFailedExceptionTest {

    @Test
    fun construct() {
        val cause = ResumeFailedCause.FILE_NOT_EXIST

        val exception = ResumeFailedException(cause)
        assertThat(exception.message).isEqualTo("Resume failed because of $cause")
        assertThat(exception.resumeFailedCause).isEqualTo(cause)
    }
}
