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

package com.liulishuo.okdownload.core.breakpoint;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.liulishuo.okdownload.DownloadTask;
import com.liulishuo.okdownload.core.Util;
import com.liulishuo.okdownload.core.cause.EndCause;

import java.io.IOException;

public class BreakpointStoreOnSQLite implements DownloadStore {

    private static final String TAG = "BreakpointStoreOnSQLite";
    protected final BreakpointSQLiteHelper helper;
    protected final BreakpointStoreOnCache onCache;

    BreakpointStoreOnSQLite(BreakpointSQLiteHelper helper, BreakpointStoreOnCache onCache) {
        this.helper = helper;
        this.onCache = onCache;
    }

    public BreakpointStoreOnSQLite(Context context) {
        this.helper = new BreakpointSQLiteHelper(context.getApplicationContext());
        this.onCache = new BreakpointStoreOnCache(helper.loadToCache(),
                helper.loadDirtyFileList(),
                helper.loadResponseFilenameToMap());
    }

    @Nullable @Override public BreakpointInfo get(int id) {
        return onCache.get(id);
    }

    @NonNull @Override public BreakpointInfo createAndInsert(@NonNull DownloadTask task)
            throws IOException {
        final BreakpointInfo info = onCache.createAndInsert(task);
        helper.insert(info);
        return info;
    }

    @Override public void onTaskStart(int id) {
        onCache.onTaskStart(id);
    }

    @Override public void onSyncToFilesystemSuccess(@NonNull BreakpointInfo info, int blockIndex,
                                                    long increaseLength) throws IOException {
        onCache.onSyncToFilesystemSuccess(info, blockIndex, increaseLength);
        final long newCurrentOffset = info.getBlock(blockIndex).getCurrentOffset();
        helper.updateBlockIncrease(info, blockIndex, newCurrentOffset);
    }

    @Override public boolean update(@NonNull BreakpointInfo breakpointInfo) throws IOException {
        final boolean result = onCache.update(breakpointInfo);
        helper.updateInfo(breakpointInfo);
        final String filename = breakpointInfo.getFilename();
        Util.d(TAG, "update " + breakpointInfo);
        if (breakpointInfo.isTaskOnlyProvidedParentPath() && filename != null) {
            helper.updateFilename(breakpointInfo.getUrl(), filename);
        }
        return result;
    }

    @Override
    public void onTaskEnd(int id, @NonNull EndCause cause, @Nullable Exception exception) {
        onCache.onTaskEnd(id, cause, exception);
        if (cause == EndCause.COMPLETED) {
            removeInfoQuietly(id);
        }
    }

    @Nullable @Override public BreakpointInfo getAfterCompleted(int id) {
        return null;
    }

    /**
     * @throws com.liulishuo.okdownload.core.exception.SQLiteException if the dirty mark can't be
     * persisted; it's thrown on the download chain where an {@link IOException} fails the task.
     */
    @Override public boolean markFileDirty(int id) throws IOException {
        if (onCache.markFileDirty(id)) {
            helper.markFileDirty(id);
            return true;
        }

        return false;
    }

    @Override public boolean markFileClear(int id) {
        if (onCache.markFileClear(id)) {
            // best effort: called once the task has completed, nobody up the stack handles an
            // IOException here. A stale dirty mark only makes the next run download again.
            try {
                helper.markFileClear(id);
            } catch (IOException e) {
                Util.w(TAG, "mark file clear " + id + " to database failed: " + e);
            }
            return true;
        }

        return false;
    }

    @Override public void remove(int id) {
        onCache.remove(id);
        removeInfoQuietly(id);
    }

    // Cleanup paths (task end, remove) aren't allowed to throw IOException, so a database failure
    // is only logged; the stale row is overwritten by the next insert of the same id.
    private void removeInfoQuietly(int id) {
        try {
            helper.removeInfo(id);
        } catch (IOException e) {
            Util.w(TAG, "remove info " + id + " from database failed: " + e);
        }
    }

    @Override public int findOrCreateId(@NonNull DownloadTask task) {
        return onCache.findOrCreateId(task);
    }

    @Nullable @Override
    public BreakpointInfo findAnotherInfoFromCompare(@NonNull DownloadTask task,
                                                     @NonNull BreakpointInfo ignored) {
        return onCache.findAnotherInfoFromCompare(task, ignored);
    }

    @Override public boolean isOnlyMemoryCache() {
        return false;
    }

    @Override public boolean isFileDirty(int id) {
        return onCache.isFileDirty(id);
    }

    @Nullable @Override public String getResponseFilename(String url) {
        return onCache.getResponseFilename(url);
    }

    void close() {
        helper.close();
    }

    @NonNull public DownloadStore createRemitSelf() {
        return new RemitStoreOnSQLite(this);
    }
}
