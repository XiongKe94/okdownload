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

package com.liulishuo.okdownload.core

abstract class NamedRunnable(protected val name: String) : Runnable {

    final override fun run() {
        val oldName = Thread.currentThread().name
        Thread.currentThread().name = name
        try {
            execute()
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            interrupted(e)
        } finally {
            Thread.currentThread().name = oldName
            finished()
        }
    }

    @Throws(InterruptedException::class)
    protected abstract fun execute()

    protected abstract fun interrupted(e: InterruptedException)

    protected abstract fun finished()
}
