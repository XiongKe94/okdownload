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

package com.liulishuo.okdownload.core

import java.io.File

abstract class IdentifiedTask {

    abstract val id: Int

    abstract val url: String

    protected abstract val providedPathFile: File

    abstract val parentFile: File

    abstract val filename: String?

    open fun compareIgnoreId(another: IdentifiedTask): Boolean {
        if (url != another.url) return false

        if (url == EMPTY_URL || parentFile == EMPTY_FILE) return false

        if (providedPathFile == another.providedPathFile) return true

        if (parentFile != another.parentFile) return false

        // cover the case of filename is provided by response.
        val filename = filename
        val anotherFilename = another.filename
        return anotherFilename != null && filename != null && anotherFilename == filename
    }

    companion object {
        const val EMPTY_URL = ""
        val EMPTY_FILE = File("")
    }
}
