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

import android.util.SparseArray
import androidx.annotation.RestrictTo
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.core.breakpoint.BlockInfo
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause

class Listener4Assist<T : Listener4Assist.Listener4Model> : ListenerAssist {

    var callback: Listener4Callback? = null
    var assistExtend: AssistExtend? = null
    private val modelHandler: ListenerModelHandler<T>

    internal constructor(handler: ListenerModelHandler<T>) {
        modelHandler = handler
    }

    constructor(creator: ListenerModelHandler.ModelCreator<T>) {
        modelHandler = ListenerModelHandler(creator)
    }

    fun infoReady(task: DownloadTask, info: BreakpointInfo, fromBreakpoint: Boolean) {
        val model: Listener4Model = modelHandler.addAndGetModel(task, info)

        val assistExtend = assistExtend
        if (assistExtend != null &&
            assistExtend.dispatchInfoReady(task, info, fromBreakpoint, model)
        ) {
            return
        }

        callback?.infoReady(task, info, fromBreakpoint, model)
    }

    fun fetchProgress(task: DownloadTask, blockIndex: Int, increaseBytes: Long) {
        val model: Listener4Model = modelHandler.getOrRecoverModel(task, task.info) ?: return

        // upstream #350: the block may be missing from the map (e.g. model recovered without info).
        val blockCurrentOffset = model.getBlockCurrentOffset(blockIndex) + increaseBytes
        model.blockCurrentOffsetMap.put(blockIndex, blockCurrentOffset)
        model.currentOffset += increaseBytes

        val assistExtend = assistExtend
        if (assistExtend != null &&
            assistExtend.dispatchFetchProgress(task, blockIndex, increaseBytes, model)
        ) {
            return
        }

        val callback = callback
        if (callback != null) {
            callback.progressBlock(task, blockIndex, blockCurrentOffset)
            callback.progress(task, model.currentOffset)
        }
    }

    fun fetchEnd(task: DownloadTask, blockIndex: Int) {
        val model: Listener4Model = modelHandler.getOrRecoverModel(task, task.info) ?: return

        val assistExtend = assistExtend
        if (assistExtend != null && assistExtend.dispatchBlockEnd(task, blockIndex, model)) {
            return
        }

        callback?.blockEnd(task, blockIndex, model.info!!.getBlock(blockIndex))
    }

    // Not synchronized on purpose (upstream #374): the dispatcher calls taskEnd while holding its
    // own lock, so holding this lock while calling user code could deadlock. The model handler is
    // synchronized internally.
    fun taskEnd(task: DownloadTask, cause: EndCause, realCause: Exception?) {
        val model: Listener4Model = modelHandler.removeOrCreate(task, task.info)
        val assistExtend = assistExtend
        if (assistExtend != null &&
            assistExtend.dispatchTaskEnd(task, cause, realCause, model)
        ) {
            return
        }

        callback?.taskEnd(task, cause, realCause, model)
    }

    override var isAlwaysRecoverAssistModel: Boolean
        get() = modelHandler.isAlwaysRecoverAssistModel
        set(value) {
            modelHandler.isAlwaysRecoverAssistModel = value
        }

    override fun setAlwaysRecoverAssistModelIfNotSet(isAlwaysRecoverAssistModel: Boolean) {
        modelHandler.setAlwaysRecoverAssistModelIfNotSet(isAlwaysRecoverAssistModel)
    }

    open class Listener4Model(override val id: Int) : ListenerModelHandler.ListenerModel {
        var info: BreakpointInfo? = null
            @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) set

        var currentOffset = 0L
            @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) set

        @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
        @set:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
        var blockCurrentOffsetMap: SparseArray<Long> = SparseArray()

        fun getBlockCurrentOffset(blockIndex: Int): Long = blockCurrentOffsetMap.get(blockIndex, 0L)

        fun cloneBlockCurrentOffsetMap(): SparseArray<Long> = blockCurrentOffsetMap.clone()

        override fun onInfoValid(info: BreakpointInfo) {
            this.info = info
            currentOffset = info.totalOffset

            val blockCurrentOffsetMap = SparseArray<Long>()
            val blockCount = info.blockCount
            for (i in 0 until blockCount) {
                val blockInfo = info.getBlock(i)
                blockCurrentOffsetMap.put(i, blockInfo.currentOffset)
            }
            this.blockCurrentOffsetMap = blockCurrentOffsetMap
        }
    }

    interface AssistExtend {
        fun dispatchInfoReady(
            task: DownloadTask, info: BreakpointInfo,
            fromBreakpoint: Boolean,
            model: Listener4Model
        ): Boolean

        fun dispatchFetchProgress(
            task: DownloadTask, blockIndex: Int,
            increaseBytes: Long,
            model: Listener4Model
        ): Boolean

        fun dispatchBlockEnd(task: DownloadTask, blockIndex: Int, model: Listener4Model): Boolean

        fun dispatchTaskEnd(
            task: DownloadTask, cause: EndCause, realCause: Exception?,
            model: Listener4Model
        ): Boolean
    }

    interface Listener4Callback {

        fun infoReady(
            task: DownloadTask, info: BreakpointInfo, fromBreakpoint: Boolean,
            model: Listener4Model
        )

        fun progressBlock(task: DownloadTask, blockIndex: Int, currentBlockOffset: Long)

        fun progress(task: DownloadTask, currentOffset: Long)

        fun blockEnd(task: DownloadTask, blockIndex: Int, info: BlockInfo)

        fun taskEnd(
            task: DownloadTask, cause: EndCause, realCause: Exception?,
            model: Listener4Model
        )
    }
}
