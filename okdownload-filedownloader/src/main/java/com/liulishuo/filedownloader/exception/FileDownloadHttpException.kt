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

import java.io.IOException
import java.util.Locale

/**
 * Throw this exception, when the HTTP status code is not [java.net.HttpURLConnection.HTTP_OK]
 * and not [java.net.HttpURLConnection.HTTP_PARTIAL] either.
 */
class FileDownloadHttpException(
    /**
     * The HTTP status code.
     */
    val code: Int,
    requestHeaderMap: Map<String, List<String>>,
    responseHeaderMap: Map<String, List<String>>
) : IOException(
    String.format(
        Locale.ENGLISH,
        "response code error: %d, %n request headers: %s %n response headers: %s",
        code, requestHeaderMap, responseHeaderMap
    )
) {

    /**
     * The header of the current response.
     */
    val requestHeader: Map<String, List<String>> = cloneSerializableMap(requestHeaderMap)

    /**
     * The header of the current request.
     */
    // NOTE: kept as-is from the Java original, which also clones the *request* header map here.
    val responseHeader: Map<String, List<String>> = cloneSerializableMap(requestHeaderMap)

    private companion object {
        fun cloneSerializableMap(
            originMap: Map<String, List<String>>
        ): Map<String, List<String>> {
            val serialMap = HashMap<String, List<String>>()
            for ((key, value) in originMap) {
                serialMap[key] = ArrayList(value)
            }
            return serialMap
        }
    }
}
