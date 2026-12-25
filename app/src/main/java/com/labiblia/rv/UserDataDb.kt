package com.labiblia.rv

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class UserDataDb private constructor(context: Context) :
    SQLiteOpenHelper(context, "user_data.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE annotations (
                book_id TEXT NOT NULL,
                book_name TEXT NOT NULL,
                chapter INTEGER NOT NULL,
                verse INTEGER NOT NULL,
                is_favorite INTEGER NOT NULL DEFAULT 0,
                highlight_color INTEGER NOT NULL DEFAULT 0,
                note TEXT NOT NULL DEFAULT '',
                updated_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (book_id, chapter, verse)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE plan_progress (
                plan_id TEXT NOT NULL,
                day_number INTEGER NOT NULL,
                completed_at INTEGER NOT NULL,
                PRIMARY KEY (plan_id, day_number)
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // No schema changes yet
    }

    fun getChapterAnnotations(bookId: String, chapter: Int): Map<Int, VerseAnnotation> {
        val map = mutableMapOf<Int, VerseAnnotation>()
        readableDatabase.rawQuery(
            """
            SELECT book_id, book_name, chapter, verse, is_favorite, highlight_color, note, updated_at
            FROM annotations
            WHERE book_id = ? AND chapter = ?
            """.trimIndent(),
            arrayOf(bookId, chapter.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val ann = VerseAnnotation(
                    bookId = c.getString(0),
                    bookName = c.getString(1),
                    chapter = c.getInt(2),
                    verse = c.getInt(3),
                    isFavorite = c.getInt(4) == 1,
                    highlightColor = c.getInt(5),
                    note = c.getString(6),
                    updatedAt = c.getLong(7)
                )
                map[ann.verse] = ann
            }
        }
        return map
    }

    fun getAnnotation(bookId: String, chapter: Int, verse: Int): VerseAnnotation? {
        readableDatabase.rawQuery(
            """
            SELECT book_id, book_name, chapter, verse, is_favorite, highlight_color, note, updated_at
            FROM annotations
            WHERE book_id = ? AND chapter = ? AND verse = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf(bookId, chapter.toString(), verse.toString())
        ).use { c ->
            if (!c.moveToFirst()) return null
            return VerseAnnotation(
                bookId = c.getString(0),
                bookName = c.getString(1),
                chapter = c.getInt(2),
                verse = c.getInt(3),
                isFavorite = c.getInt(4) == 1,
                highlightColor = c.getInt(5),
                note = c.getString(6),
                updatedAt = c.getLong(7)
            )
        }
    }

    fun saveAnnotation(ann: VerseAnnotation) {
        if (ann.isEmpty) {
            writableDatabase.delete(
                "annotations",
                "book_id = ? AND chapter = ? AND verse = ?",
                arrayOf(ann.bookId, ann.chapter.toString(), ann.verse.toString())
            )
            return
        }
        val cv = ContentValues().apply {
            put("book_id", ann.bookId)
            put("book_name", ann.bookName)
            put("chapter", ann.chapter)
            put("verse", ann.verse)
            put("is_favorite", if (ann.isFavorite) 1 else 0)
            put("highlight_color", ann.highlightColor)
            put("note", ann.note.trim())
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("annotations", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun listAnnotations(filter: String): List<VerseAnnotation> {
        val where = when (filter) {
            "fav" -> "WHERE is_favorite = 1"
            "hl" -> "WHERE highlight_color != 0"
            "note" -> "WHERE TRIM(note) != ''"
            else -> ""
        }
        val list = mutableListOf<VerseAnnotation>()
        readableDatabase.rawQuery(
            """
            SELECT book_id, book_name, chapter, verse, is_favorite, highlight_color, note, updated_at
            FROM annotations
            $where
            ORDER BY updated_at DESC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    VerseAnnotation(
                        bookId = c.getString(0),
                        bookName = c.getString(1),
                        chapter = c.getInt(2),
                        verse = c.getInt(3),
                        isFavorite = c.getInt(4) == 1,
                        highlightColor = c.getInt(5),
                        note = c.getString(6),
                        updatedAt = c.getLong(7)
                    )
                )
            }
        }
        return list
    }

    fun getCompletedDays(planId: String): Set<Int> {
        val set = mutableSetOf<Int>()
        readableDatabase.rawQuery(
            "SELECT day_number FROM plan_progress WHERE plan_id = ?",
            arrayOf(planId)
        ).use { c ->
            while (c.moveToNext()) set.add(c.getInt(0))
        }
        return set
    }

    fun setDayCompleted(planId: String, dayNumber: Int, completed: Boolean) {
        if (completed) {
            val cv = ContentValues().apply {
                put("plan_id", planId)
                put("day_number", dayNumber)
                put("completed_at", System.currentTimeMillis())
            }
            writableDatabase.insertWithOnConflict("plan_progress", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        } else {
            writableDatabase.delete(
                "plan_progress",
                "plan_id = ? AND day_number = ?",
                arrayOf(planId, dayNumber.toString())
            )
        }
    }

    companion object {
        @Volatile
        private var instance: UserDataDb? = null

        fun get(context: Context): UserDataDb {
            return instance ?: synchronized(this) {
                instance ?: UserDataDb(context.applicationContext).also { instance = it }
            }
        }
    }
}
