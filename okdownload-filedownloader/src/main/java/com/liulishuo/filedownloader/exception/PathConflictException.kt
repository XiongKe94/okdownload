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

package com.liulishuo.filedownloader.exception

import java.util.Locale

/**
 * Throw this exception, when there is an another running task with the same path with the current
 * task, so if the current task is started, the path of the file is sure to be written by multiple
 * tasks, it is wrong, then we through this exception to avoid such conflict.
 */
class PathConflictException(
    /**
     * The identify of another task which has the same path with the current task and its target
     * file path is the same to the current task too.
     */
    val anotherSamePathTaskId: Int,
    /**
     * The conflict downloading file path, normally, this path is used for store the downloading
     * file relate with the [targetFilePath].
     */
    val downloadingConflictPath: String?,
    /**
     * The target file path, which downloading file path is conflict when downloading the task.
     */
    val targetFilePath: String?
) : IllegalAccessException(
    String.format(
        Locale.ENGLISH,
        "There is an another running task(%d) with the same downloading path(%s), because of "
            + "they are with the same target-file-path(%s), so if the current task is started, "
            + "the path of the file is sure to be written by multiple tasks, it is wrong, then "
            + "you receive this exception to avoid such conflict.",
        anotherSamePathTaskId, downloadingConflictPath, targetFilePath
    )
)
