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

package com.liulishuo.okdownload.core.dispatcher

import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.OkDownload
import com.liulishuo.okdownload.StatusUtil
import com.liulishuo.okdownload.core.IdentifiedTask
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.breakpoint.DownloadStore
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.download.DownloadCall
import java.net.UnknownHostException
import java.util.concurrent.ExecutorService
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max

open class DownloadDispatcher internal constructor(
    // for sort performance(not need to copy one array), using ArrayList instead of deque(for add
    // on top, remove on bottom).
    private val readyAsyncCalls: MutableList<DownloadCall>,
    private val runningAsyncCalls: MutableList<DownloadCall>,
    private val runningSyncCalls: MutableList<DownloadCall>,
    // for enqueueing task during task is finishing
    private val finishingCalls: MutableList<DownloadCall>
) {

    @VisibleForTesting
    var maxParallelRunningCount = 5

    // for the case of tasks has been cancelled but didn't remove from runningAsyncCalls list yet.
    private val flyingCanceledAsyncCallCount = AtomicInteger()

    @Volatile
    private var executorServiceField: ExecutorService? = null

    // for avoiding processCalls when doing enqueue/cancel operation
    private val skipProceedCallCount = AtomicInteger()

    private lateinit var store: DownloadStore

    constructor() : this(ArrayList(), ArrayList(), ArrayList(), ArrayList())

    fun setDownloadStore(store: DownloadStore) {
        this.store = store
    }

    @get:VisibleForTesting
    val executorService: ExecutorService
        @Synchronized get() {
            var executorService = executorServiceField
            if (executorService == null) {
                executorService = ThreadPoolExecutor(
                    0, Int.MAX_VALUE,
                    60, TimeUnit.SECONDS, SynchronousQueue(),
                    Util.threadFactory("OkDownload Download", false)
                )
                executorServiceField = executorService
            }

            return executorService
        }

    open fun enqueue(tasks: Array<DownloadTask>) {
        skipProceedCallCount.incrementAndGet()
        enqueueLocked(tasks)
        skipProceedCallCount.decrementAndGet()
    }

    open fun enqueue(task: DownloadTask) {
        skipProceedCallCount.incrementAndGet()
        enqueueLocked(task)
        skipProceedCallCount.decrementAndGet()
    }

    @Synchronized
    private fun enqueueLocked(tasks: Array<DownloadTask>) {
        val startTime = SystemClock.uptimeMillis()
        Util.d(TAG, "start enqueueLocked for bunch task: " + tasks.size)
        val taskList: MutableList<DownloadTask> = ArrayList()
        taskList.addAll(tasks)
        if (taskList.size > 1) taskList.sort()

        val originReadyAsyncCallSize = readyAsyncCalls.size
        try {
            OkDownload.with().downloadStrategy.inspectNetworkAvailable()

            val completedTaskList: MutableCollection<DownloadTask> = ArrayList()
            val sameTaskConflictList: MutableCollection<DownloadTask> = ArrayList()
            val fileBusyList: MutableCollection<DownloadTask> = ArrayList()
            for (task in taskList) {
                if (inspectCompleted(task, completedTaskList)) continue
                if (inspectForConflict(task, sameTaskConflictList, fileBusyList)) continue

                enqueueIgnorePriority(task)
            }
            OkDownload.with().callbackDispatcher
                .endTasks(completedTaskList, sameTaskConflictList, fileBusyList)
        } catch (e: UnknownHostException) {
            val errorList: MutableCollection<DownloadTask> = ArrayList(taskList)
            OkDownload.with().callbackDispatcher.endTasksWithError(errorList, e)
        }
        if (originReadyAsyncCallSize != readyAsyncCalls.size) readyAsyncCalls.sort()

        Util.d(
            TAG, "end enqueueLocked for bunch task: " + tasks.size + " consume " +
                (SystemClock.uptimeMillis() - startTime) + "ms"
        )
    }

    @Synchronized
    private fun enqueueLocked(task: DownloadTask) {
        Util.d(TAG, "enqueueLocked for single task: $task")
        if (inspectCompleted(task)) return
        if (inspectForConflict(task)) return

        val originReadyAsyncCallSize = readyAsyncCalls.size
        enqueueIgnorePriority(task)
        if (originReadyAsyncCallSize != readyAsyncCalls.size) readyAsyncCalls.sort()
    }

    @Synchronized
    private fun enqueueIgnorePriority(task: DownloadTask) {
        val call = DownloadCall.create(task, true, store)
        if (runningAsyncSize() < maxParallelRunningCount) {
            runningAsyncCalls.add(call)
            executorService.execute(call)
        } else {
            // priority
            readyAsyncCalls.add(call)
        }
    }

    open fun execute(task: DownloadTask) {
        Util.d(TAG, "execute: $task")
        val call: DownloadCall

        synchronized(this) {
            if (inspectCompleted(task)) return
            if (inspectForConflict(task)) return

            call = DownloadCall.create(task, false, store)
            runningSyncCalls.add(call)
        }

        syncRunCall(call)
    }

    open fun cancelAll() {
        skipProceedCallCount.incrementAndGet()
        // assemble tasks
        val taskList: MutableList<DownloadTask> = ArrayList()
        // upstream #435: the call lists are mutated under the dispatcher lock elsewhere.
        synchronized(this) {
            for (call in readyAsyncCalls) taskList.add(call.task)
            for (call in runningAsyncCalls) taskList.add(call.task)
            for (call in runningSyncCalls) taskList.add(call.task)
        }

        if (taskList.isNotEmpty()) {
            cancelLocked(taskList.toTypedArray<IdentifiedTask>())
        }

        skipProceedCallCount.decrementAndGet()
    }

    open fun cancel(tasks: Array<out IdentifiedTask>) {
        skipProceedCallCount.incrementAndGet()
        cancelLocked(tasks)
        skipProceedCallCount.decrementAndGet()
        processCalls()
    }

    open fun cancel(task: IdentifiedTask): Boolean {
        skipProceedCallCount.incrementAndGet()
        val result = cancelLocked(task)
        skipProceedCallCount.decrementAndGet()
        processCalls()
        return result
    }

    open fun cancel(id: Int): Boolean {
        skipProceedCallCount.incrementAndGet()
        val result = cancelLocked(DownloadTask.mockTaskForCompare(id))
        skipProceedCallCount.decrementAndGet()
        processCalls()
        return result
    }

    @Synchronized
    private fun cancelLocked(tasks: Array<out IdentifiedTask>) {
        val startCancelTime = SystemClock.uptimeMillis()
        Util.d(TAG, "start cancel bunch task manually: " + tasks.size)

        val needCallbackCalls: MutableList<DownloadCall> = ArrayList()
        val needCancelCalls: MutableList<DownloadCall> = ArrayList()
        try {
            for (task in tasks) {
                filterCanceledCalls(task, needCallbackCalls, needCancelCalls)
            }
        } finally {
            handleCanceledCalls(needCallbackCalls, needCancelCalls)
            Util.d(
                TAG,
                "finish cancel bunch task manually: " + tasks.size + " consume " +
                    (SystemClock.uptimeMillis() - startCancelTime) + "ms"
            )
        }
    }

    @VisibleForTesting
    @Synchronized
    fun cancelLocked(task: IdentifiedTask): Boolean {
        Util.d(TAG, "cancel manually: " + task.id)
        val needCallbackCalls: MutableList<DownloadCall> = ArrayList()
        val needCancelCalls: MutableList<DownloadCall> = ArrayList()

        try {
            filterCanceledCalls(task, needCallbackCalls, needCancelCalls)
        } finally {
            handleCanceledCalls(needCallbackCalls, needCancelCalls)
        }

        return needCallbackCalls.size > 0 || needCancelCalls.size > 0
    }

    @Synchronized
    private fun filterCanceledCalls(
        task: IdentifiedTask,
        needCallbackCalls: MutableList<DownloadCall>,
        needCancelCalls: MutableList<DownloadCall>
    ) {
        val i = readyAsyncCalls.iterator()
        while (i.hasNext()) {
            val call = i.next()
            if (call.task === task || call.task.id == task.id) {
                if (call.isCanceled || call.isFinishing) return

                i.remove()
                needCallbackCalls.add(call)
                return
            }
        }

        for (call in runningAsyncCalls) {
            if (call.task === task || call.task.id == task.id) {
                needCallbackCalls.add(call)
                needCancelCalls.add(call)
                return
            }
        }

        for (call in runningSyncCalls) {
            if (call.task === task || call.task.id == task.id) {
                needCallbackCalls.add(call)
                needCancelCalls.add(call)
                return
            }
        }
    }

    @Synchronized
    private fun handleCanceledCalls(
        needCallbackCalls: MutableList<DownloadCall>,
        needCancelCalls: List<DownloadCall>
    ) {
        Util.d(TAG, "handle cancel calls, cancel calls: " + needCancelCalls.size)
        if (needCancelCalls.isNotEmpty()) {
            for (call in needCancelCalls) {
                if (!call.cancel()) {
                    needCallbackCalls.remove(call)
                }
            }
        }

        Util.d(TAG, "handle cancel calls, callback cancel event: " + needCallbackCalls.size)
        if (needCallbackCalls.isNotEmpty()) {
            if (needCallbackCalls.size <= 1) {
                val call = needCallbackCalls[0]
                OkDownload.with().callbackDispatcher.dispatch()
                    .taskEnd(call.task, EndCause.CANCELED, null)
            } else {
                val callbackCanceledTasks: MutableList<DownloadTask> = ArrayList()
                for (call in needCallbackCalls) {
                    callbackCanceledTasks.add(call.task)
                }
                OkDownload.with().callbackDispatcher.endTasksWithCanceled(callbackCanceledTasks)
            }
        }
    }

    @Synchronized
    open fun findSameTask(task: DownloadTask): DownloadTask? {
        Util.d(TAG, "findSameTask: " + task.id)
        for (call in readyAsyncCalls) {
            if (call.isCanceled) continue
            if (call.equalsTask(task)) return call.task
        }

        for (call in runningAsyncCalls) {
            if (call.isCanceled) continue
            if (call.equalsTask(task)) return call.task
        }

        for (call in runningSyncCalls) {
            if (call.isCanceled) continue
            if (call.equalsTask(task)) return call.task
        }

        return null
    }

    @Synchronized
    open fun isRunning(task: DownloadTask): Boolean {
        Util.d(TAG, "isRunning: " + task.id)
        for (call in runningSyncCalls) {
            if (call.isCanceled) continue
            if (call.equalsTask(task)) {
                return true
            }
        }

        for (call in runningAsyncCalls) {
            if (call.isCanceled) continue
            if (call.equalsTask(task)) {
                return true
            }
        }

        return false
    }

    @Synchronized
    open fun isPending(task: DownloadTask): Boolean {
        Util.d(TAG, "isPending: " + task.id)
        for (call in readyAsyncCalls) {
            if (call.isCanceled) continue
            if (call.equalsTask(task)) return true
        }

        return false
    }

    // this method convenient for unit-test.
    @VisibleForTesting
    fun syncRunCall(call: DownloadCall) {
        call.run()
    }

    @Synchronized
    open fun flyingCanceled(call: DownloadCall) {
        Util.d(TAG, "flying canceled: " + call.task.id)
        if (call.asyncExecuted) flyingCanceledAsyncCallCount.incrementAndGet()
    }

    @Synchronized
    open fun finish(call: DownloadCall) {
        val asyncExecuted = call.asyncExecuted
        val calls: MutableCollection<DownloadCall> = if (finishingCalls.contains(call)) {
            finishingCalls
        } else if (asyncExecuted) {
            runningAsyncCalls
        } else {
            runningSyncCalls
        }
        if (!calls.remove(call)) throw AssertionError("Call wasn't in-flight!")
        if (asyncExecuted && call.isCanceled) flyingCanceledAsyncCallCount.decrementAndGet()
        if (asyncExecuted) processCalls()
    }

    @Synchronized
    open fun isFileConflictAfterRun(task: DownloadTask): Boolean {
        Util.d(TAG, "is file conflict after run: " + task.id)
        val file = task.file ?: return false

        // Other one is running, cancel the current task.
        for (syncCall in runningSyncCalls) {
            if (syncCall.isCanceled || syncCall.task === task) continue

            val otherFile = syncCall.task.file
            if (otherFile != null && file == otherFile) {
                return true
            }
        }

        for (asyncCall in runningAsyncCalls) {
            if (asyncCall.isCanceled || asyncCall.task === task) continue

            val otherFile = asyncCall.task.file
            if (otherFile != null && file == otherFile) {
                return true
            }
        }

        return false
    }

    private fun inspectForConflict(task: DownloadTask): Boolean =
        inspectForConflict(task, null, null)

    private fun inspectForConflict(
        task: DownloadTask,
        sameTaskList: MutableCollection<DownloadTask>?,
        fileBusyList: MutableCollection<DownloadTask>?
    ): Boolean = inspectForConflict(task, readyAsyncCalls, sameTaskList, fileBusyList) ||
        inspectForConflict(task, runningAsyncCalls, sameTaskList, fileBusyList) ||
        inspectForConflict(task, runningSyncCalls, sameTaskList, fileBusyList)

    @VisibleForTesting
    fun inspectCompleted(task: DownloadTask): Boolean = inspectCompleted(task, null)

    @VisibleForTesting
    fun inspectCompleted(
        task: DownloadTask,
        completedCollection: MutableCollection<DownloadTask>?
    ): Boolean {
        if (task.isPassIfAlreadyCompleted && StatusUtil.isCompleted(task)) {
            if (task.filename == null &&
                !OkDownload.with().downloadStrategy.validFilenameFromStore(task)
            ) {
                return false
            }

            OkDownload.with().downloadStrategy.validInfoOnCompleted(task, store)

            if (completedCollection != null) {
                completedCollection.add(task)
            } else {
                OkDownload.with().callbackDispatcher.dispatch()
                    .taskEnd(task, EndCause.COMPLETED, null)
            }

            return true
        }

        return false
    }

    @VisibleForTesting
    fun inspectForConflict(
        task: DownloadTask,
        calls: MutableCollection<DownloadCall>,
        sameTaskList: MutableCollection<DownloadTask>?,
        fileBusyList: MutableCollection<DownloadTask>?
    ): Boolean {
        val callbackDispatcher = OkDownload.with().callbackDispatcher
        val iterator = calls.iterator()
        while (iterator.hasNext()) {
            val call = iterator.next()
            if (call.isCanceled) continue

            if (call.equalsTask(task)) {
                if (call.isFinishing) {
                    Util.d(TAG, "task: " + task.id + " is finishing, move it to finishing list")
                    finishingCalls.add(call)
                    iterator.remove()
                    return false
                }

                if (sameTaskList != null) {
                    sameTaskList.add(task)
                } else {
                    callbackDispatcher.dispatch().taskEnd(task, EndCause.SAME_TASK_BUSY, null)
                }
                return true
            }

            val file = call.file
            val taskFile = task.file
            if (file != null && taskFile != null && file == taskFile) {
                if (fileBusyList != null) {
                    fileBusyList.add(task)
                } else {
                    callbackDispatcher.dispatch().taskEnd(task, EndCause.FILE_BUSY, null)
                }
                return true
            }
        }

        return false
    }

    @Synchronized
    private fun processCalls() {
        if (skipProceedCallCount.get() > 0) return
        if (runningAsyncSize() >= maxParallelRunningCount) return
        if (readyAsyncCalls.isEmpty()) return

        val i = readyAsyncCalls.iterator()
        while (i.hasNext()) {
            val call = i.next()

            i.remove()

            val task = call.task
            if (isFileConflictAfterRun(task)) {
                OkDownload.with().callbackDispatcher.dispatch()
                    .taskEnd(task, EndCause.FILE_BUSY, null)
                continue
            }

            runningAsyncCalls.add(call)
            executorService.execute(call)

            if (runningAsyncSize() >= maxParallelRunningCount) return
        }
    }

    private fun runningAsyncSize(): Int =
        runningAsyncCalls.size - flyingCanceledAsyncCallCount.get()

    companion object {
        private const val TAG = "DownloadDispatcher"

        fun setMaxParallelRunningCount(maxParallelRunningCount: Int) {
            val dispatcher = OkDownload.with().downloadDispatcher
            if (dispatcher.javaClass != DownloadDispatcher::class.java) {
                throw IllegalStateException(
                    "The current dispatcher is $dispatcher not DownloadDispatcher exactly!"
                )
            }

            synchronized(dispatcher) {
                dispatcher.maxParallelRunningCount = max(1, maxParallelRunningCount)
                // start queued calls right away if the limit was raised.
                dispatcher.processCalls()
            }
        }
    }
}
