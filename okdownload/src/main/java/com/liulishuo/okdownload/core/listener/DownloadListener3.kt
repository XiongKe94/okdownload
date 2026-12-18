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

package com.liulishuo.okdownload.core.listener

import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.listener.assist.Listener1Assist

/**
 * started->connected->progress<-->progress(currentOffset)-> completed/canceled/error/warn
 */
abstract class DownloadListener3 : DownloadListener1() {
    final override fun taskStart(task: DownloadTask, model: Listener1Assist.Listener1Model) {
        started(task)
    }

    override fun taskEnd(
        task: DownloadTask, cause: EndCause,
        realCause: Exception?,
        model: Listener1Assist.Listener1Model
    ) {
        when (cause) {
            EndCause.COMPLETED -> completed(task)
            EndCause.CANCELED -> canceled(task)
            EndCause.ERROR, EndCause.PRE_ALLOCATE_FAILED -> error(task, realCause!!)
            EndCause.FILE_BUSY, EndCause.SAME_TASK_BUSY -> warn(task)
        }
    }

    protected abstract fun started(task: DownloadTask)

    protected abstract fun completed(task: DownloadTask)

    protected abstract fun canceled(task: DownloadTask)

    protected abstract fun error(task: DownloadTask, e: Exception)

    protected abstract fun warn(task: DownloadTask)
}
