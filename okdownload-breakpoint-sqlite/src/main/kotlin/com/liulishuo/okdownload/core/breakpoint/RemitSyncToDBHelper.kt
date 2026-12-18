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

package com.liulishuo.okdownload.core.breakpoint

internal class RemitSyncToDBHelper(private val executor: RemitSyncExecutor) {

    var delayMillis: Long = 1500

    constructor(agent: RemitSyncExecutor.RemitAgent) : this(RemitSyncExecutor(agent))

    fun shutdown() {
        executor.shutdown()
    }

    fun isNotFreeToDatabase(id: Int): Boolean = !executor.isFreeToDatabase(id)

    fun onTaskStart(id: Int) {
        // discard pending sync if we can
        executor.removePostWithId(id)

        executor.postSyncInfoDelay(id, delayMillis)
    }

    fun endAndEnsureToDB(id: Int) {
        executor.removePostWithId(id)

        try {
            // already synced
            if (executor.isFreeToDatabase(id)) return

            // force sync for ids
            executor.postSync(id)
        } finally {
            // remove free state
            executor.postRemoveFreeId(id)
        }
    }

    fun discard(id: Int) {
        executor.removePostWithId(id)
        executor.postRemoveInfo(id)
    }
}
