/*
 * Copyright (c) 2018 LingoChamp Inc.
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

package com.liulishuo.okdownload.kotlin

import com.liulishuo.okdownload.DownloadListener
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.StatusUtil
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.cause.ResumeFailedCause
import com.liulishuo.okdownload.kotlin.listener.createListener1
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

/**
 * Cold [Flow] of a running task's progress, handy for `collectAsState()` in Jetpack Compose.
 *
 * Unlike [spChannel] it only *taps* the task: every callback still reaches the listener the task
 * was enqueued with (including progress), several collectors may observe the same task at once,
 * and the original listener is put back when collection stops.
 *
 * It must be collected after the task has been enqueued. The flow completes when the task ends,
 * or immediately if the task is neither pending nor running when collection starts.
 *
 * ```
 * task.enqueue2 { task, cause, realCause -> }
 * viewModelScope.launch { task.progressFlow().collect { progress = it.progress() } }
 * ```
 */
fun DownloadTask.progressFlow(): Flow<DownloadProgress> = callbackFlow {
    val original = listenerOrNull
    if (original == null) {
        // Not enqueued yet: there is nothing to observe.
        close()
        return@callbackFlow
    }
    val progressListener = createListener1(
        progress = { task, currentOffset, totalLength ->
            trySend(DownloadProgress(task, currentOffset, totalLength))
        }
    ) { _, _, _, _ ->
        channel.close()
    }.also { it.setAlwaysRecoverAssistModelIfNotSet(true) }

    val tap = TapListener(original, progressListener)
    replaceListener(tap)
    // Collected too late: the task already ended, so no taskEnd callback will close the flow.
    if (!StatusUtil.isSameTaskPendingOrRunning(this@progressFlow)) channel.close()

    awaitClose {
        // Only restore when nobody wrapped us in the meantime; otherwise the newer wrapper still
        // forwards everything to us and from us to the original listener.
        if (listenerOrNull === tap) replaceListener(original)
    }
}.conflate()

/** Forwards every callback to [delegate] first, then to [observer]. */
private class TapListener(
    private val delegate: DownloadListener,
    private val observer: DownloadListener,
) : DownloadListener {
    override fun taskStart(task: DownloadTask) {
        delegate.taskStart(task); observer.taskStart(task)
    }

    override fun connectTrialStart(task: DownloadTask, requestHeaderFields: Map<String, List<String>>) {
        delegate.connectTrialStart(task, requestHeaderFields)
        observer.connectTrialStart(task, requestHeaderFields)
    }

    override fun connectTrialEnd(
        task: DownloadTask,
        responseCode: Int,
        responseHeaderFields: Map<String, List<String>>
    ) {
        delegate.connectTrialEnd(task, responseCode, responseHeaderFields)
        observer.connectTrialEnd(task, responseCode, responseHeaderFields)
    }

    override fun downloadFromBeginning(task: DownloadTask, info: BreakpointInfo, cause: ResumeFailedCause) {
        delegate.downloadFromBeginning(task, info, cause)
        observer.downloadFromBeginning(task, info, cause)
    }

    override fun downloadFromBreakpoint(task: DownloadTask, info: BreakpointInfo) {
        delegate.downloadFromBreakpoint(task, info)
        observer.downloadFromBreakpoint(task, info)
    }

    override fun connectStart(task: DownloadTask, blockIndex: Int, requestHeaderFields: Map<String, List<String>>) {
        delegate.connectStart(task, blockIndex, requestHeaderFields)
        observer.connectStart(task, blockIndex, requestHeaderFields)
    }

    override fun connectEnd(
        task: DownloadTask,
        blockIndex: Int,
        responseCode: Int,
        responseHeaderFields: Map<String, List<String>>
    ) {
        delegate.connectEnd(task, blockIndex, responseCode, responseHeaderFields)
        observer.connectEnd(task, blockIndex, responseCode, responseHeaderFields)
    }

    override fun fetchStart(task: DownloadTask, blockIndex: Int, contentLength: Long) {
        delegate.fetchStart(task, blockIndex, contentLength)
        observer.fetchStart(task, blockIndex, contentLength)
    }

    override fun fetchProgress(task: DownloadTask, blockIndex: Int, increaseBytes: Long) {
        delegate.fetchProgress(task, blockIndex, increaseBytes)
        observer.fetchProgress(task, blockIndex, increaseBytes)
    }

    override fun fetchEnd(task: DownloadTask, blockIndex: Int, contentLength: Long) {
        delegate.fetchEnd(task, blockIndex, contentLength)
        observer.fetchEnd(task, blockIndex, contentLength)
    }

    override fun taskEnd(task: DownloadTask, cause: EndCause, realCause: Exception?) {
        delegate.taskEnd(task, cause, realCause)
        observer.taskEnd(task, cause, realCause)
    }
}
