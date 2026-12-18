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
import com.liulishuo.okdownload.SpeedCalculator
import com.liulishuo.okdownload.core.breakpoint.BlockInfo
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo
import com.liulishuo.okdownload.core.cause.EndCause

class Listener4SpeedAssistExtend : Listener4Assist.AssistExtend,
    ListenerModelHandler.ModelCreator<Listener4SpeedAssistExtend.Listener4SpeedModel> {

    var callback: Listener4SpeedCallback? = null

    override fun dispatchInfoReady(
        task: DownloadTask, info: BreakpointInfo,
        fromBreakpoint: Boolean,
        model: Listener4Assist.Listener4Model
    ): Boolean {
        callback?.infoReady(task, info, fromBreakpoint, model as Listener4SpeedModel)
        return true
    }

    override fun dispatchFetchProgress(
        task: DownloadTask, blockIndex: Int,
        increaseBytes: Long,
        model: Listener4Assist.Listener4Model
    ): Boolean {
        val speedModel = model as Listener4SpeedModel

        // upstream #350: null-safe, the model may have been recovered without info.
        val blockSpeed = speedModel.getBlockSpeed(blockIndex)
        val taskSpeed = speedModel.getOrCreateTaskSpeed()
        blockSpeed.downloading(increaseBytes)
        taskSpeed.downloading(increaseBytes)

        val callback = callback
        if (callback != null) {
            callback.progressBlock(
                task, blockIndex, model.getBlockCurrentOffset(blockIndex), blockSpeed
            )
            callback.progress(task, model.currentOffset, taskSpeed)
        }

        return true
    }

    override fun dispatchBlockEnd(
        task: DownloadTask, blockIndex: Int,
        model: Listener4Assist.Listener4Model
    ): Boolean {
        val speedModel = model as Listener4SpeedModel

        val blockSpeed = speedModel.getBlockSpeed(blockIndex)
        blockSpeed.endTask()

        callback?.blockEnd(task, blockIndex, model.info!!.getBlock(blockIndex), blockSpeed)

        return true
    }

    override fun dispatchTaskEnd(
        task: DownloadTask, cause: EndCause, realCause: Exception?,
        model: Listener4Assist.Listener4Model
    ): Boolean {
        val speedModel = model as Listener4SpeedModel
        val speedCalculator: SpeedCalculator
        val taskSpeed = speedModel.taskSpeed
        if (taskSpeed != null) {
            speedCalculator = taskSpeed
            speedCalculator.endTask()
        } else {
            speedCalculator = SpeedCalculator()
        }

        callback?.taskEnd(task, cause, realCause, speedCalculator)

        return true
    }

    override fun create(id: Int): Listener4SpeedModel = Listener4SpeedModel(id)

    class Listener4SpeedModel(id: Int) : Listener4Assist.Listener4Model(id) {
        var taskSpeed: SpeedCalculator? = null
            @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) set

        @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
        @set:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
        var blockSpeeds: SparseArray<SpeedCalculator>? = null

        /** Get the speed calculator of the block, creating it if it doesn't exist yet. */
        fun getBlockSpeed(blockIndex: Int): SpeedCalculator {
            val blockSpeeds = blockSpeeds ?: SparseArray<SpeedCalculator>().also {
                this.blockSpeeds = it
            }
            return blockSpeeds.get(blockIndex) ?: SpeedCalculator().also {
                blockSpeeds.put(blockIndex, it)
            }
        }

        internal fun getOrCreateTaskSpeed(): SpeedCalculator =
            taskSpeed ?: SpeedCalculator().also { taskSpeed = it }

        override fun onInfoValid(info: BreakpointInfo) {
            super.onInfoValid(info)
            taskSpeed = SpeedCalculator()
            val blockSpeeds = SparseArray<SpeedCalculator>()
            this.blockSpeeds = blockSpeeds

            val blockCount = info.blockCount
            for (i in 0 until blockCount) {
                blockSpeeds.put(i, SpeedCalculator())
            }
        }
    }

    interface Listener4SpeedCallback {
        fun infoReady(
            task: DownloadTask, info: BreakpointInfo,
            fromBreakpoint: Boolean,
            model: Listener4SpeedModel
        )

        fun progressBlock(
            task: DownloadTask, blockIndex: Int, currentBlockOffset: Long,
            blockSpeed: SpeedCalculator
        )

        fun progress(task: DownloadTask, currentOffset: Long, taskSpeed: SpeedCalculator)

        fun blockEnd(
            task: DownloadTask, blockIndex: Int, info: BlockInfo,
            blockSpeed: SpeedCalculator
        )

        fun taskEnd(
            task: DownloadTask, cause: EndCause,
            realCause: Exception?,
            taskSpeed: SpeedCalculator
        )
    }
}
