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

package com.liulishuo.okdownload.core.listener.assist

import android.util.SparseArray
import androidx.annotation.RestrictTo
import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.DownloadTask
import com.liulishuo.okdownload.core.breakpoint.BreakpointInfo

class ListenerModelHandler<T : ListenerModelHandler.ListenerModel> internal constructor(
    private val creator: ModelCreator<T>
) : ListenerAssist {

    @VisibleForTesting
    @Volatile
    var singleTaskModel: T? = null

    @VisibleForTesting
    val modelList = SparseArray<T>()

    private var alwaysRecoverModel: Boolean? = null

    override var isAlwaysRecoverAssistModel: Boolean
        get() = alwaysRecoverModel != null && alwaysRecoverModel!!
        set(value) {
            alwaysRecoverModel = value
        }

    override fun setAlwaysRecoverAssistModelIfNotSet(isAlwaysRecoverAssistModel: Boolean) {
        if (alwaysRecoverModel == null) alwaysRecoverModel = isAlwaysRecoverAssistModel
    }

    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    fun addAndGetModel(task: DownloadTask, info: BreakpointInfo?): T {
        val model = creator.create(task.id)
        synchronized(this) {
            if (singleTaskModel == null) {
                singleTaskModel = model
            } else {
                modelList.put(task.id, model)
            }

            if (info != null) {
                model.onInfoValid(info)
            }
        }

        return model
    }

    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    fun getOrRecoverModel(task: DownloadTask, info: BreakpointInfo?): T? {
        val id = task.id

        var model: T? = null
        synchronized(this) {
            val single = singleTaskModel
            if (single != null && single.id == id) model = single
            if (model == null) model = modelList.get(id)
        }

        if (model != null || !isAlwaysRecoverAssistModel) return model

        model = addAndGetModel(task, info)
        return model
    }

    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    fun removeOrCreate(task: DownloadTask, info: BreakpointInfo?): T {
        val id = task.id
        var model: T?
        synchronized(this) {
            val single = singleTaskModel
            if (single != null && single.id == id) {
                model = single
                singleTaskModel = null
            } else {
                model = modelList.get(id)
                modelList.remove(id)
            }
        }

        var result = model
        if (result == null) {
            result = creator.create(id)

            if (info != null) {
                result.onInfoValid(info)
            }
        }

        return result
    }

    fun interface ModelCreator<T : ListenerModel> {
        fun create(id: Int): T
    }

    interface ListenerModel {
        val id: Int

        fun onInfoValid(info: BreakpointInfo)
    }
}
