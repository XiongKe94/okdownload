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
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BreakpointEntity::class,
        BlockEntity::class,
        ResponseFilenameEntity::class,
        TaskFileDirtyEntity::class,
    ],
    version = BreakpointDatabase.VERSION,
    exportSchema = true,
)
internal abstract class BreakpointDatabase : RoomDatabase() {

    abstract fun breakpointDao(): BreakpointDao

    companion object {
        /** Same file as the legacy `SQLiteOpenHelper` so existing breakpoints survive upgrades. */
        const val NAME = "okdownload-breakpoint.db"

        /** Versions 1..3 were written by the legacy `BreakpointSQLiteHelper`, 4 is the first Room one. */
        const val VERSION = 4

        fun create(context: Context): BreakpointDatabase =
            Room.databaseBuilder(context, BreakpointDatabase::class.java, NAME).configure()

        fun createInMemory(context: Context): BreakpointDatabase =
            Room.inMemoryDatabaseBuilder(context, BreakpointDatabase::class.java).configure()

        private fun Builder<BreakpointDatabase>.configure(): BreakpointDatabase =
            addMigrations(*LegacyMigration.ALL)
                // Breakpoints are only a resume cache: losing them on an unknown (down)grade
                // just means the next download restarts from the beginning.
                .fallbackToDestructiveMigration(dropAllTables = true)
                // OkDownload loads the store synchronously while building its singleton and
                // calls it from its own download threads, exactly like the old SQLiteOpenHelper.
                .allowMainThreadQueries()
                .build()
    }
}

/**
 * Moves data from the hand-written `SQLiteOpenHelper` schema (versions 1..3) into the Room schema.
 *
 * The legacy tables declared nullable `TINYINT`/`VARCHAR` columns which do not match what Room
 * validates, so every table is rebuilt and its rows copied over.
 */
internal class LegacyMigration(startVersion: Int) : Migration(startVersion, BreakpointDatabase.VERSION) {

    override fun migrate(db: SupportSQLiteDatabase) {
        // Version 1 had no response-filename table and versions < 3 had no dirty table.
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS okdownloadResponseFilename" +
                "(url VARCHAR NOT NULL PRIMARY KEY, filename VARCHAR NOT NULL)"
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS taskFileDirty(id INTEGER PRIMARY KEY)")

        db.execSQL("ALTER TABLE breakpoint RENAME TO breakpoint_legacy")
        db.execSQL("ALTER TABLE block RENAME TO block_legacy")
        db.execSQL("ALTER TABLE okdownloadResponseFilename RENAME TO response_filename_legacy")
        db.execSQL("ALTER TABLE taskFileDirty RENAME TO task_file_dirty_legacy")

        db.execSQL(CREATE_BREAKPOINT)
        db.execSQL(CREATE_BLOCK)
        db.execSQL(CREATE_BLOCK_INDEX)
        db.execSQL(CREATE_RESPONSE_FILENAME)
        db.execSQL(CREATE_TASK_FILE_DIRTY)

        db.execSQL(
            "INSERT OR IGNORE INTO breakpoint " +
                "(id, url, etag, parent_path, filename, task_only_parent_path, chunked) " +
                "SELECT id, url, etag, parent_path, filename, " +
                "IFNULL(task_only_parent_path, 0), IFNULL(chunked, 0) " +
                "FROM breakpoint_legacy WHERE url IS NOT NULL AND parent_path IS NOT NULL"
        )
        // Legacy code could leave orphan/duplicated blocks behind; keep the newest per index.
        db.execSQL(
            "INSERT OR REPLACE INTO block " +
                "(breakpoint_id, block_index, start_offset, content_length, current_offset) " +
                "SELECT breakpoint_id, block_index, IFNULL(start_offset, 0), " +
                "IFNULL(content_length, 0), IFNULL(current_offset, 0) " +
                "FROM block_legacy " +
                "WHERE breakpoint_id IN (SELECT id FROM breakpoint) AND block_index IS NOT NULL " +
                "ORDER BY id"
        )
        db.execSQL(
            "INSERT OR IGNORE INTO okdownloadResponseFilename (url, filename) " +
                "SELECT url, filename FROM response_filename_legacy"
        )
        db.execSQL(
            "INSERT OR IGNORE INTO taskFileDirty (id) " +
                "SELECT id FROM task_file_dirty_legacy WHERE id IS NOT NULL"
        )

        db.execSQL("DROP TABLE breakpoint_legacy")
        db.execSQL("DROP TABLE block_legacy")
        db.execSQL("DROP TABLE response_filename_legacy")
        db.execSQL("DROP TABLE task_file_dirty_legacy")
    }

    companion object {
        val ALL: Array<Migration> = arrayOf(LegacyMigration(1), LegacyMigration(2), LegacyMigration(3))

        // Must match the schema Room generates for the entities, see schemas/…/4.json.
        private const val CREATE_BREAKPOINT =
            "CREATE TABLE IF NOT EXISTS `breakpoint` (`id` INTEGER NOT NULL, `url` TEXT NOT NULL, " +
                "`etag` TEXT, `parent_path` TEXT NOT NULL, `filename` TEXT, " +
                "`task_only_parent_path` INTEGER NOT NULL, `chunked` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))"
        private const val CREATE_BLOCK =
            "CREATE TABLE IF NOT EXISTS `block` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`breakpoint_id` INTEGER NOT NULL, `block_index` INTEGER NOT NULL, " +
                "`start_offset` INTEGER NOT NULL, `content_length` INTEGER NOT NULL, " +
                "`current_offset` INTEGER NOT NULL, FOREIGN KEY(`breakpoint_id`) " +
                "REFERENCES `breakpoint`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        private const val CREATE_BLOCK_INDEX =
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_block_breakpoint_id_block_index` " +
                "ON `block` (`breakpoint_id`, `block_index`)"
        private const val CREATE_RESPONSE_FILENAME =
            "CREATE TABLE IF NOT EXISTS `okdownloadResponseFilename` (`url` TEXT NOT NULL, " +
                "`filename` TEXT NOT NULL, PRIMARY KEY(`url`))"
        private const val CREATE_TASK_FILE_DIRTY =
            "CREATE TABLE IF NOT EXISTS `taskFileDirty` (`id` INTEGER NOT NULL, PRIMARY KEY(`id`))"
    }
}
