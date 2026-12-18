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

package com.liulishuo.filedownloader

import com.liulishuo.filedownloader.message.MessageSnapshot

/**
 * @see com.liulishuo.filedownloader.model.FileDownloadStatus
 */
interface IFileDownloadMessenger {

    /**
     * The task is just received to handle.
     *
     * FileDownloader accept the task.
     *
     * @return Whether allow it to begin.
     */
    fun notifyBegin(): Boolean

    /**
     * The task is pending.
     *
     * enqueue, and pending, waiting.
     */
    fun notifyPending(snapshot: MessageSnapshot)

    /**
     * The download runnable of the task has started running.
     *
     * Finish pending, and start download runnable.
     */
    fun notifyStarted(snapshot: MessageSnapshot)

    /**
     * The task is running.
     *
     * Already connected to the server, and received the Http-response.
     */
    fun notifyConnected(snapshot: MessageSnapshot)

    /**
     * The task is running.
     *
     * Fetching datum, and write to local disk.
     */
    fun notifyProgress(snapshot: MessageSnapshot)

    /**
     * The task is running.
     *
     * Already completed download, and block the current thread to do something, such as unzip,etc.
     */
    fun notifyBlockComplete(snapshot: MessageSnapshot)

    /**
     * The task over.
     *
     * Occur a exception when downloading, but has retry
     * chance [BaseDownloadTask.setAutoRetryTimes], so retry(re-connect,re-download).
     */
    fun notifyRetry(snapshot: MessageSnapshot)

    /**
     * The task over.
     *
     * There has already had some same Tasks(Same-URL & Same-SavePath) in Pending-Queue or is
     * running.
     */
    fun notifyWarn(snapshot: MessageSnapshot)

    /**
     * The task is over.
     *
     * Occur a exception, but don't has any chance to retry.
     *
     * @see com.liulishuo.filedownloader.exception.FileDownloadHttpException
     * @see com.liulishuo.filedownloader.exception.FileDownloadOutOfSpaceException
     * @see com.liulishuo.filedownloader.exception.FileDownloadGiveUpRetryException
     */
    fun notifyError(snapshot: MessageSnapshot)

    /**
     * The task is over.
     *
     * Pause manually by [BaseDownloadTask.pause].
     *
     * @see BaseDownloadTask.pause
     */
    fun notifyPaused(snapshot: MessageSnapshot)

    /**
     * The task is over.
     *
     * Achieve complete ceremony.
     */
    fun notifyCompleted(snapshot: MessageSnapshot)

    /**
     * Handover a message to [FileDownloadListener].
     */
    fun handoverMessage()

    /**
     * @return `true` if handover a message to [FileDownloadListener] directly(do not
     * need to post the callback to the main thread).
     * @see BaseDownloadTask.isSyncCallback
     */
    fun handoverDirectly(): Boolean

    /**
     * @param task Re-appointment for this task, when this messenger has already accomplished the
     *             old one.
     */
    fun reAppointment(
        task: BaseDownloadTask.IRunningTask,
        callback: BaseDownloadTask.LifeCycleCallback
    )

    /**
     * The 'block completed'(status) message will be handover in the non-UI thread and block the
     * 'completed'(status) message.
     *
     * `true` if the status of the current message is
     * [com.liulishuo.filedownloader.model.FileDownloadStatus.blockComplete].
     */
    val isBlockingCompleted: Boolean

    /**
     * Discard this messenger.
     *
     * If this messenger is discarded, all messages sent by this messenger or feature messages
     * handled by this messenger will be discard, no longer callback to the target Listener.
     */
    fun discard()
}
