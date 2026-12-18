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

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Opens a database written by the pre-Room `SQLiteOpenHelper` (schema version 3) with Room. */
@RunWith(RobolectricTestRunner::class)
class LegacyMigrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    @After
    fun clean() {
        context.deleteDatabase(BreakpointDatabase.NAME)
    }

    @Test
    fun migrateFromVersion3() {
        createLegacyDatabase(version = 3) { db ->
            db.execSQL(
                "INSERT INTO breakpoint (id, url, etag, parent_path, filename, task_only_parent_path, chunked) " +
                    "VALUES (1, 'url1', 'etag1', '/p1', 'f1', 0, 1)"
            )
            db.execSQL(
                "INSERT INTO breakpoint (id, url, parent_path, filename) VALUES (2, 'url2', '/p2', NULL)"
            )
            db.execSQL(
                "INSERT INTO block (breakpoint_id, block_index, start_offset, content_length, current_offset) " +
                    "VALUES (1, 0, 0, 10, 5), (1, 1, 10, 10, 2), (99, 0, 0, 1, 1)"
            )
            db.execSQL("INSERT INTO okdownloadResponseFilename (url, filename) VALUES ('url2', 'resp')")
            db.execSQL("INSERT INTO taskFileDirty (id) VALUES (2)")
        }

        val helper = BreakpointSQLiteHelper(context)
        try {
            val infos = helper.loadToCache()
            assertThat(infos.size()).isEqualTo(2)

            val info1 = infos[1]
            assertThat(info1.etag).isEqualTo("etag1")
            assertThat(info1.isChunked).isTrue()
            assertThat(info1.filename).isEqualTo("f1")
            assertThat(info1.blockCount).isEqualTo(2)
            assertThat(info1.getBlock(1).currentOffset).isEqualTo(2)

            val info2 = infos[2]
            assertThat(info2.isChunked).isFalse()
            assertThat(info2.isTaskOnlyProvidedParentPath).isFalse()
            assertThat(info2.blockCount).isZero()

            assertThat(helper.loadResponseFilenameToMap()).containsEntry("url2", "resp")
            assertThat(helper.loadDirtyFileList()).containsExactly(2)
        } finally {
            helper.close()
        }
    }

    @Test
    fun migrateFromVersion1_missingTables() {
        createLegacyDatabase(version = 1, withResponseFilename = false, withDirty = false) { db ->
            db.execSQL("INSERT INTO breakpoint (id, url, parent_path) VALUES (1, 'url1', '/p1')")
        }

        val helper = BreakpointSQLiteHelper(context)
        try {
            assertThat(helper.loadToCache().size()).isEqualTo(1)
            assertThat(helper.loadResponseFilenameToMap()).isEmpty()
            assertThat(helper.loadDirtyFileList()).isEmpty()
        } finally {
            helper.close()
        }
    }

    private fun createLegacyDatabase(
        version: Int,
        withResponseFilename: Boolean = true,
        withDirty: Boolean = true,
        fill: (SQLiteDatabase) -> Unit,
    ) {
        val file = context.getDatabasePath(BreakpointDatabase.NAME).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL(
                "CREATE TABLE breakpoint( id INTEGER PRIMARY KEY, url VARCHAR NOT NULL, " +
                    "etag VARCHAR, parent_path VARCHAR NOT NULL, filename VARCHAR, " +
                    "task_only_parent_path TINYINT(1) DEFAULT 0, chunked TINYINT(1) DEFAULT 0)"
            )
            db.execSQL(
                "CREATE TABLE block( id INTEGER PRIMARY KEY AUTOINCREMENT, breakpoint_id INTEGER, " +
                    "block_index INTEGER, start_offset INTEGER, content_length INTEGER, " +
                    "current_offset INTEGER)"
            )
            if (withResponseFilename) {
                db.execSQL(
                    "CREATE TABLE okdownloadResponseFilename( url VARCHAR NOT NULL PRIMARY KEY, " +
                        "filename VARCHAR NOT NULL)"
                )
            }
            if (withDirty) db.execSQL("CREATE TABLE taskFileDirty( id INTEGER PRIMARY KEY)")
            fill(db)
            db.version = version
        }
    }
}
