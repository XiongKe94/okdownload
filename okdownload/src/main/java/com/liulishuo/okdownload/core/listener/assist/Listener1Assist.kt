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

package com.liulishuo.okdownload.core.listener.assist

import androidx.annotation.IntRange
import androidx.annotation.RestrictTo
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.cause.ResumeFailedCause
import java.util.concurrent.atomic.AtomicLong

class Listener1Assist : ListenerAssist, ListenerModelHandler.ModelCreator<Listener1Assist.Listener1Model> {
    private val modelHandler: ListenerModelHandler<Listener1Model>
    private var callback: Listener1Callback? = null

    constructor() {
        modelHandler = ListenerModelHandler(this)
    }

    internal constructor(handler: ListenerModelHandler<Listener1Model>) {
        modelHandler = handler
    }

    fun setCallback(callback: Listener1Callback) {
        this.callback = callback
    }

    fun taskStart(task: DownloadTask) {
        val model = modelHandler.addAndGetModel(task, null)
        callback?.taskStart(task, model)
    }

    fun taskEnd(task: DownloadTask, cause: EndCause, realCause: Exception?) {
        val model = modelHandler.removeOrCreate(task, task.info)
        callback?.taskEnd(task, cause, realCause, model)
    }

    fun downloadFromBeginning(task: DownloadTask, info: BreakpointInfo, cause: ResumeFailedCause) {
        val model = modelHandler.getOrRecoverModel(task, info) ?: return
        model.onInfoValid(info)

        if (model.isStarted!! && callback != null) {
            callback!!.retry(task, cause)
        }

        model.isStarted = true
        model.isFromResumed = false
        model.isFirstConnect = true
    }

    fun downloadFromBreakpoint(task: DownloadTask, info: BreakpointInfo) {
        val model = modelHandler.getOrRecoverModel(task, info) ?: return
        model.onInfoValid(info)

        model.isStarted = true
        model.isFromResumed = true
        model.isFirstConnect = true
    }

    fun connectEnd(task: DownloadTask) {
        val model = modelHandler.getOrRecoverModel(task, task.info) ?: return

        if (model.isFromResumed == true && model.isFirstConnect == true) {
            model.isFirstConnect = false
        }

        callback?.connected(task, model.blockCount, model.currentOffset.get(), model.totalLength)
    }

    fun fetchProgress(task: DownloadTask, increaseBytes: Long) {
        val model = modelHandler.getOrRecoverModel(task, task.info) ?: return

        model.currentOffset.addAndGet(increaseBytes)
        callback?.progress(task, model.currentOffset.get(), model.totalLength)
    }

    override var isAlwaysRecoverAssistModel: Boolean
        get() = modelHandler.isAlwaysRecoverAssistModel
        set(value) {
            modelHandler.isAlwaysRecoverAssistModel = value
        }

    override fun setAlwaysRecoverAssistModelIfNotSet(isAlwaysRecoverAssistModel: Boolean) {
        modelHandler.setAlwaysRecoverAssistModelIfNotSet(isAlwaysRecoverAssistModel)
    }

    override fun create(id: Int): Listener1Model = Listener1Model(id)

    class Listener1Model internal constructor(override val id: Int) :
        ListenerModelHandler.ListenerModel {
        @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
        @set:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
        var isStarted: Boolean? = null

        @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
        @set:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
        var isFromResumed: Boolean? = null

        @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
        @set:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
        @Volatile
        var isFirstConnect: Boolean? = null

        @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
        @set:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
        var blockCount = 0

        var totalLength = 0L
            @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) set

        @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
        val currentOffset = AtomicLong()

        override fun onInfoValid(info: BreakpointInfo) {
            blockCount = info.blockCount
            totalLength = info.totalLength
            currentOffset.set(info.totalOffset)

            if (isStarted == null) isStarted = false
            if (isFromResumed == null) isFromResumed = currentOffset.get() > 0
            if (isFirstConnect == null) isFirstConnect = true
        }
    }

    interface Listener1Callback {
        fun taskStart(task: DownloadTask, model: Listener1Model)

        fun retry(task: DownloadTask, cause: ResumeFailedCause)

        fun connected(
            task: DownloadTask, @IntRange(from = 0) blockCount: Int,
            @IntRange(from = 0) currentOffset: Long,
            @IntRange(from = 0) totalLength: Long
        )

        fun progress(
            task: DownloadTask, @IntRange(from = 0) currentOffset: Long,
            @IntRange(from = 0) totalLength: Long
        )

        fun taskEnd(
            task: DownloadTask, cause: EndCause,
            realCause: Exception?,
            model: Listener1Model
        )
    }
}
