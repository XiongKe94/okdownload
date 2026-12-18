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

package com.liulishuo.okdownload.core.breakpoint

import android.os.Handler
import android.os.HandlerThread
import android.os.Message
import com.liulishuo.okdownload.core.Util
import java.io.IOException

class RemitSyncExecutor : Handler.Callback {

    private val handler: Handler
    private val freeToDBIdList: MutableSet<Int>
    private val agent: RemitAgent

    internal constructor(agent: RemitAgent) {
        this.agent = agent
        freeToDBIdList = HashSet()

        val thread = HandlerThread("OkDownload RemitHandoverToDB")
        thread.start()

        handler = Handler(thread.looper, this)
    }

    internal constructor(agent: RemitAgent, handler: Handler, freeToDBIdList: MutableSet<Int>) {
        this.agent = agent
        this.handler = handler
        this.freeToDBIdList = freeToDBIdList
    }

    fun shutdown() {
        handler.looper.quit()
    }

    fun isFreeToDatabase(id: Int): Boolean = freeToDBIdList.contains(id)

    fun postSyncInfoDelay(id: Int, delayMillis: Long) {
        handler.sendEmptyMessageDelayed(id, delayMillis)
    }

    fun postSync(id: Int) {
        handler.sendEmptyMessage(id)
    }

    fun postSync(idList: List<Int>) {
        val message = handler.obtainMessage(WHAT_SYNC_BUNCH_ID)
        message.obj = idList
        handler.sendMessage(message)
    }

    fun postRemoveInfo(id: Int) {
        val message = handler.obtainMessage(WHAT_REMOVE_INFO)
        message.arg1 = id
        handler.sendMessage(message)
    }

    fun postRemoveFreeIds(idList: List<Int>) {
        val message = handler.obtainMessage(WHAT_REMOVE_FREE_BUNCH_ID)
        message.obj = idList
        handler.sendMessage(message)
    }

    fun postRemoveFreeId(id: Int) {
        val message = handler.obtainMessage(WHAT_REMOVE_FREE_ID)
        message.arg1 = id
        handler.sendMessage(message)
    }

    fun removePostWithId(id: Int) {
        handler.removeMessages(id)
    }

    fun removePostWithIds(ids: IntArray) {
        for (id in ids) {
            handler.removeMessages(id)
        }
    }

    override fun handleMessage(msg: Message): Boolean {
        when (msg.what) {
            WHAT_REMOVE_INFO -> {
                val id = msg.arg1
                freeToDBIdList.remove(id)
                agent.removeInfo(id)
                Util.d(TAG, "remove info $id")
            }
            WHAT_REMOVE_FREE_BUNCH_ID -> {
                // remove bunch free-ids
                val idList = msg.idList
                freeToDBIdList.removeAll(idList)
                Util.d(TAG, "remove free bunch ids $idList")
            }
            WHAT_REMOVE_FREE_ID -> {
                // remove free-id
                val id = msg.arg1
                freeToDBIdList.remove(id)
                Util.d(TAG, "remove free bunch id $id")
            }
            WHAT_SYNC_BUNCH_ID -> {
                // sync bunch id
                val idList = msg.idList
                try {
                    agent.syncCacheToDB(idList)
                    freeToDBIdList.addAll(idList)
                    Util.d(TAG, "sync bunch info with ids: $idList")
                } catch (e: IOException) {
                    Util.w(TAG, "sync info to db failed for ids: $idList")
                }
            }
            else -> {
                // sync id
                val id = msg.what
                try {
                    agent.syncCacheToDB(id)
                    freeToDBIdList.add(id)
                    Util.d(TAG, "sync info with id: $id")
                } catch (e: IOException) {
                    Util.w(TAG, "sync cache to db failed for id: $id")
                }
            }
        }
        return true
    }

    @Suppress("UNCHECKED_CAST")
    private val Message.idList: List<Int>
        get() = obj as List<Int>

    interface RemitAgent {
        @Throws(IOException::class)
        fun syncCacheToDB(idList: List<Int>)

        @Throws(IOException::class)
        fun syncCacheToDB(id: Int)

        fun removeInfo(id: Int)
    }

    companion object {
        private const val TAG = "RemitSyncExecutor"

        internal const val WHAT_SYNC_BUNCH_ID = BreakpointStoreOnCache.FIRST_ID - 1
        internal const val WHAT_REMOVE_FREE_BUNCH_ID = BreakpointStoreOnCache.FIRST_ID - 2
        internal const val WHAT_REMOVE_FREE_ID = BreakpointStoreOnCache.FIRST_ID - 3
        internal const val WHAT_REMOVE_INFO = BreakpointStoreOnCache.FIRST_ID - 4
    }
}
