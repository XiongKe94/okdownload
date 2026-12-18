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

package com.liulishuo.filedownloader.services

import android.annotation.TargetApi
import android.app.Notification
import android.content.Context

/**
 * No service in OkDownload, so this configuration class is useless.
 */
@Deprecated("No service in OkDownload, so this configuration class is useless.")
@TargetApi(26)
class ForegroundServiceConfig private constructor() {

    @Suppress("unused", "UNUSED_PARAMETER")
    private fun buildDefaultNotification(context: Context): Notification? = null

    @Suppress("UNUSED_PARAMETER", "DEPRECATION")
    class Builder {

        fun notificationId(notificationId: Int): Builder = this

        fun notificationChannelId(notificationChannelId: String?): Builder = this

        fun notificationChannelName(notificationChannelName: String?): Builder = this

        fun notification(notification: Notification?): Builder = this

        fun needRecreateChannelId(needRecreateChannelId: Boolean): Builder = this

        fun build(): ForegroundServiceConfig = ForegroundServiceConfig()
    }
}
