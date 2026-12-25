package com.labiblia.rv

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar

class BibleRepository private constructor(private val context: Context) {

    private var db: SQLiteDatabase? = null
    private var cachedBooks: List<Book>? = null
    private val prefs = Prefs(context)

    private val builtInDbFile: File
        get() = File(context.getDatabasePath("bible_rv_sdv.db").path)

    private val customDbFile: File
        get() = File(context.getDatabasePath("bible_custom.db").path)

    @Synchronized
    private fun ensureOpen(): SQLiteDatabase {
        db?.let { if (it.isOpen) return it }

        val target = if (prefs.useCustomBible && customDbFile.exists()) {
            customDbFile
        } else {
            prefs.useCustomBible = false
            extractBuiltInIfNeeded()
            builtInDbFile
        }
        val opened = SQLiteDatabase.openDatabase(target.path, null, SQLiteDatabase.OPEN_READONLY)
        db = opened
        return opened
    }

    private fun extractBuiltInIfNeeded() {
        val out = builtInDbFile
        if (out.exists() && out.length() > 1_000_000L) return
        out.parentFile?.mkdirs()
        val tmp = File(out.parentFile, "bible_rv_sdv.tmp")
        context.assets.open("bible.db").use { raw ->
            FileOutputStream(tmp).use { fos ->
                raw.copyTo(fos, bufferSize = 32 * 1024)
            }
        }
        if (out.exists()) out.delete()
        tmp.renameTo(out)
    }

    @Synchronized
    fun reload() {
        try {
            db?.close()
        } catch (_: Exception) {
        }
        db = null
        cachedBooks = null
        ensureOpen()
    }

    fun activeTranslationLabel(): String {
        return if (prefs.useCustomBible && customDbFile.exists()) {
            prefs.customBibleName
        } else {
            "RV-SDV (1909)"
        }
    }

    fun isCustomActive(): Boolean = prefs.useCustomBible && customDbFile.exists()

    fun useBuiltIn() {
        prefs.useCustomBible = false
        reload()
    }

    fun getBooks(): List<Book> {
        cachedBooks?.let { return it }
        val database = ensureOpen()
        val list = mutableListOf<Book>()
        database.rawQuery(
            "SELECT orden, id, nombre, nombre_norm, testamento, capitulos FROM libros ORDER BY orden",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    Book(
                        order = c.getInt(0),
                        id = c.getString(1),
                        name = c.getString(2),
                        nameNorm = c.getString(3),
                        testament = c.getString(4),
                        chapters = c.getInt(5)
                    )
                )
            }
        }
        cachedBooks = list
        return list
    }

    fun getBook(bookId: String): Book? = getBooks().firstOrNull { it.id == bookId }

    fun getChapterVerses(bookId: String, chapter: Int): List<Verse> {
        val database = ensureOpen()
        val list = mutableListOf<Verse>()
        database.rawQuery(
            "SELECT orden, id, libro, capitulo, versiculo, texto FROM versiculos WHERE id = ? AND capitulo = ? ORDER BY versiculo",
            arrayOf(bookId, chapter.toString())
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    Verse(
                        order = c.getInt(0),
                        bookId = c.getString(1),
                        bookName = c.getString(2),
                        chapter = c.getInt(3),
                        verse = c.getInt(4),
                        text = c.getString(5)
                    )
                )
            }
        }
        return list
    }

    fun getVerseText(bookId: String, chapter: Int, verse: Int): String {
        val database = ensureOpen()
        database.rawQuery(
            "SELECT texto FROM versiculos WHERE id = ? AND capitulo = ? AND versiculo = ? LIMIT 1",
            arrayOf(bookId, chapter.toString(), verse.toString())
        ).use { c ->
            return if (c.moveToFirst()) c.getString(0) else ""
        }
    }

    fun getAdjacentChapter(bookId: String, chapter: Int, delta: Int): Pair<Book, Int>? {
        val books = getBooks()
        val idx = books.indexOfFirst { it.id == bookId }
        if (idx < 0) return null
        val curBook = books[idx]
        val nextChap = chapter + delta
        return when {
            nextChap in 1..curBook.chapters -> curBook to nextChap
            delta > 0 && idx + 1 < books.size -> books[idx + 1] to 1
            delta < 0 && idx - 1 >= 0 -> books[idx - 1] to books[idx - 1].chapters
            else -> null
        }
    }

    fun search(rawQuery: String, testamentFilter: String?, limit: Int = 120): List<SearchHit> {
        val words = TextNorm.normalize(rawQuery)
            .split(Regex("\\s+"))
            .filter { it.length >= 2 }
        if (words.isEmpty()) return emptyList()

        val whereParts = mutableListOf<String>()
        val args = mutableListOf<String>()
        for (w in words) {
            whereParts.add("v.texto_norm LIKE ?")
            args.add("%$w%")
        }
        if (testamentFilter == "AT" || testamentFilter == "NT") {
            whereParts.add("l.testamento = ?")
            args.add(testamentFilter)
        }

        val sql = """
            SELECT v.id, v.libro, l.testamento, v.capitulo, v.versiculo, v.texto
            FROM versiculos v
            JOIN libros l ON l.id = v.id
            WHERE ${whereParts.joinToString(" AND ")}
            ORDER BY v.orden, v.capitulo, v.versiculo
            LIMIT $limit
        """.trimIndent()

        val results = mutableListOf<SearchHit>()
        ensureOpen().rawQuery(sql, args.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                results.add(
                    SearchHit(
                        bookId = c.getString(0),
                        bookName = c.getString(1),
                        testament = c.getString(2),
                        chapter = c.getInt(3),
                        verse = c.getInt(4),
                        text = c.getString(5)
                    )
                )
            }
        }
        return results
    }

    fun getDailyVerse(): Verse? {
        val picks = listOf(
            Triple("PSA", 23, 1),
            Triple("JHN", 3, 16),
            Triple("PHP", 4, 13),
            Triple("PRO", 3, 5),
            Triple("ISA", 41, 10),
            Triple("ROM", 8, 28),
            Triple("JER", 29, 11),
            Triple("JOS", 1, 9),
            Triple("MAT", 11, 28),
            Triple("PSA", 46, 1),
            Triple("1CO", 13, 4),
            Triple("PSA", 91, 1),
            Triple("JHN", 14, 6),
            Triple("ROM", 12, 2),
            Triple("GAL", 5, 22),
            Triple("PSA", 119, 105),
            Triple("MAT", 5, 14),
            Triple("2TI", 1, 7),
            Triple("HEB", 11, 1),
            Triple("PSA", 121, 1),
            Triple("PRO", 16, 3),
            Triple("PHP", 4, 6),
            Triple("ISA", 40, 31),
            Triple("JHN", 1, 1),
            Triple("MAT", 6, 33),
            Triple("ROM", 8, 38),
            Triple("PSA", 27, 1),
            Triple("COL", 3, 23),
            Triple("EPH", 2, 8),
            Triple("1JN", 4, 8),
            Triple("REV", 21, 4)
        )
        val dayOfYear = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        val (bookId, ch, v) = picks[dayOfYear % picks.size]
        val book = getBook(bookId) ?: return null
        val text = getVerseText(bookId, ch, v)
        if (text.isBlank()) return null
        return Verse(book.order, book.id, book.name, ch, v, text)
    }

    /**
     * Imports a user-provided authorized JSON Bible into local storage.
     * Supports:
     * 1) Array of verse objects: [{"book":"Génesis","id":"GEN","chapter":1,"verse":1,"text":"..."}]
     * 2) Object with "books": [{"id":"GEN","name":"Génesis","testament":"AT","chapters":[["v1","v2"]]}]
     */
    fun importCustomJson(jsonText: String, displayName: String): Result<Int> {
        return try {
            val trimmed = jsonText.trim()
            val builtInBooks = getBooks().associateBy { it.id }
            val builtInByNorm = getBooks().associateBy { it.nameNorm }

            val tmpFile = File(customDbFile.parentFile, "bible_custom.tmp")
            tmpFile.parentFile?.mkdirs()
            if (tmpFile.exists()) tmpFile.delete()

            val targetDb = SQLiteDatabase.openOrCreateDatabase(tmpFile, null)
            var verseCount = 0
            targetDb.beginTransaction()
            try {
                targetDb.execSQL("CREATE TABLE ficha (clave TEXT PRIMARY KEY, valor TEXT)")
                targetDb.execSQL("CREATE TABLE libros (orden INTEGER PRIMARY KEY, id TEXT UNIQUE, nombre TEXT, nombre_norm TEXT, testamento TEXT, capitulos INTEGER)")
                targetDb.execSQL("CREATE TABLE versiculos (orden INTEGER, id TEXT, libro TEXT, capitulo INTEGER, versiculo INTEGER, texto TEXT, texto_norm TEXT, PRIMARY KEY (orden, capitulo, versiculo))")

                val maxChapterByBook = mutableMapOf<String, Int>()
                val bookMeta = mutableMapOf<String, Book>()

                if (trimmed.startsWith("{")) {
                    val root = JSONObject(trimmed)
                    val booksArr = root.getJSONArray("books")
                    for (i in 0 until booksArr.length()) {
                        val bObj = booksArr.getJSONObject(i)
                        val name = bObj.optString("name", bObj.optString("libro", ""))
                        val id = bObj.optString("id", builtInByNorm[TextNorm.normalize(name)]?.id ?: "B${i + 1}")
                        val order = builtInBooks[id]?.order ?: (i + 1)
                        val test = bObj.optString("testament", builtInBooks[id]?.testament ?: if (order <= 39) "AT" else "NT")
                        val chaptersArr = bObj.getJSONArray("chapters")
                        bookMeta[id] = Book(order, id, name.ifBlank { builtInBooks[id]?.name ?: id }, TextNorm.normalize(name), test, chaptersArr.length())
                        for (c in 0 until chaptersArr.length()) {
                            val vArr = chaptersArr.getJSONArray(c)
                            for (v in 0 until vArr.length()) {
                                val text = vArr.getString(v)
                                val cv = ContentValues().apply {
                                    put("orden", order)
                                    put("id", id)
                                    put("libro", bookMeta[id]!!.name)
                                    put("capitulo", c + 1)
                                    put("versiculo", v + 1)
                                    put("texto", text)
                                    put("texto_norm", TextNorm.normalize(text))
                                }
                                targetDb.insertWithOnConflict("versiculos", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                                verseCount++
                            }
                        }
                    }
                } else {
                    val arr = JSONArray(trimmed)
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val rawBook = obj.optString("book", obj.optString("libro", ""))
                        val rawId = obj.optString("id", "")
                        val match = builtInBooks[rawId] ?: builtInByNorm[TextNorm.normalize(rawBook)]
                        val id = match?.id ?: rawId.ifBlank { rawBook.take(3).uppercase() }
                        val name = match?.name ?: rawBook.ifBlank { id }
                        val order = match?.order ?: (bookMeta.size + 1)
                        val test = match?.testament ?: if (order <= 39) "AT" else "NT"
                        val chap = obj.optInt("chapter", obj.optInt("capitulo", 0))
                        val ver = obj.optInt("verse", obj.optInt("versiculo", 0))
                        val text = obj.optString("text", obj.optString("texto", ""))
                        if (chap < 1 || ver < 1 || text.isBlank()) continue

                        val prevMax = maxChapterByBook[id] ?: 0
                        if (chap > prevMax) maxChapterByBook[id] = chap
                        if (!bookMeta.containsKey(id)) {
                            bookMeta[id] = Book(order, id, name, TextNorm.normalize(name), test, chap)
                        }
                        val cv = ContentValues().apply {
                            put("orden", order)
                            put("id", id)
                            put("libro", name)
                            put("capitulo", chap)
                            put("versiculo", ver)
                            put("texto", text)
                            put("texto_norm", TextNorm.normalize(text))
                        }
                        targetDb.insertWithOnConflict("versiculos", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                        verseCount++
                    }
                    maxChapterByBook.forEach { (id, maxCh) ->
                        val b = bookMeta[id] ?: return@forEach
                        bookMeta[id] = b.copy(chapters = maxCh)
                    }
                }

                if (verseCount < 10) {
                    throw IllegalArgumentException("El archivo no contiene suficientes versículos válidos.")
                }

                bookMeta.values.sortedBy { it.order }.forEach { b ->
                    val cv = ContentValues().apply {
                        put("orden", b.order)
                        put("id", b.id)
                        put("nombre", b.name)
                        put("nombre_norm", b.nameNorm)
                        put("testamento", b.testament)
                        put("capitulos", b.chapters)
                    }
                    targetDb.insert("libros", null, cv)
                }

                targetDb.execSQL("CREATE INDEX idx_vers_id_cap ON versiculos(id, capitulo)")
                targetDb.execSQL("CREATE INDEX idx_vers_orden_cap ON versiculos(orden, capitulo)")
                targetDb.setTransactionSuccessful()
            } finally {
                targetDb.endTransaction()
                targetDb.close()
            }

            if (customDbFile.exists()) customDbFile.delete()
            tmpFile.renameTo(customDbFile)
            prefs.customBibleName = displayName.ifBlank { "Traducción importada" }
            prefs.useCustomBible = true
            reload()
            Result.success(verseCount)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        @Volatile
        private var instance: BibleRepository? = null

        fun get(context: Context): BibleRepository {
            return instance ?: synchronized(this) {
                instance ?: BibleRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
