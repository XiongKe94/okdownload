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

package com.liulishuo.okdownload.core.file

import androidx.annotation.VisibleForTesting
import com.liulishuo.okdownload.core.Util
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.LockSupport

/**
 * Because of we cancel call asynchronous like
 * [MultiPointOutputStream.cancel] so we have to know whether the
 * same store file is locked or not before the following call with the same store file.
 */
class FileLock internal constructor(
    private val fileLockCountMap: MutableMap<String?, AtomicInteger>,
    private val waitThreadForFileLockMap: MutableMap<String?, Thread>
) {

    internal constructor() : this(HashMap<String?, AtomicInteger>(), HashMap<String?, Thread>())

    // `path` may be null while the target file is still unknown; like the original Java
    // implementation it is then used as a (HashMap-compatible) null key.
    fun increaseLock(path: String?) {
        var lockCount: AtomicInteger?
        synchronized(fileLockCountMap) {
            lockCount = fileLockCountMap[path]
        }
        val finalLockCount = lockCount ?: AtomicInteger(0).also {
            synchronized(fileLockCountMap) {
                fileLockCountMap[path] = it
            }
        }
        Util.d(TAG, "increaseLock increase lock-count to " + finalLockCount.incrementAndGet() + path)
    }

    fun decreaseLock(path: String?) {
        val lockCount: AtomicInteger?
        synchronized(fileLockCountMap) {
            lockCount = fileLockCountMap[path]
        }

        if (lockCount != null && lockCount.decrementAndGet() == 0) {
            Util.d(TAG, "decreaseLock decrease lock-count to 0 $path")
            val lockedThread: Thread?
            synchronized(waitThreadForFileLockMap) {
                lockedThread = waitThreadForFileLockMap[path]
                if (lockedThread != null) {
                    waitThreadForFileLockMap.remove(path)
                }
            }

            if (lockedThread != null) {
                Util.d(TAG, "decreaseLock $path unpark locked thread $lockCount")
                unpark(lockedThread)
            }
            synchronized(fileLockCountMap) {
                fileLockCountMap.remove(path)
            }
        }
    }

    fun waitForRelease(filePath: String) {
        val lockCount: AtomicInteger?
        synchronized(fileLockCountMap) {
            lockCount = fileLockCountMap[filePath]
        }
        if (lockCount == null || lockCount.get() <= 0) return

        synchronized(waitThreadForFileLockMap) {
            waitThreadForFileLockMap[filePath] = Thread.currentThread()
        }
        Util.d(TAG, "waitForRelease start $filePath")
        while (true) {
            if (isNotLocked(lockCount)) break
            park()
        }
        Util.d(TAG, "waitForRelease finish $filePath")
    }

    // convenient for test
    @VisibleForTesting
    fun isNotLocked(lockCount: AtomicInteger): Boolean = lockCount.get() <= 0

    // convenient for test
    @VisibleForTesting
    fun park() {
        LockSupport.park(WAIT_RELEASE_LOCK_NANO)
    }

    // convenient for test
    @VisibleForTesting
    fun unpark(lockedThread: Thread) {
        LockSupport.unpark(lockedThread)
    }

    private companion object {
        private const val TAG = "FileLock"
        private val WAIT_RELEASE_LOCK_NANO = TimeUnit.MILLISECONDS.toNanos(100)
    }
}
