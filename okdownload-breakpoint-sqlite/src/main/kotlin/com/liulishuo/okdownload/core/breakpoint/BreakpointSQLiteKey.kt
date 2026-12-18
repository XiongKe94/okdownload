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

object BreakpointSQLiteKey {
    const val ID = "id"
    const val URL = "url"
    const val ETAG = "etag"

    const val PARENT_PATH = "parent_path"
    const val FILENAME = "filename"
    const val TASK_ONLY_PARENT_PATH = "task_only_parent_path"
    const val CHUNKED = "chunked"

    const val HOST_ID = "breakpoint_id"
    const val BLOCK_INDEX = "block_index"
    const val START_OFFSET = "start_offset"
    const val CONTENT_LENGTH = "content_length"
    const val CURRENT_OFFSET = "current_offset"
}
