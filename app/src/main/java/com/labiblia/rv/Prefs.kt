package com.labiblia.rv

import android.content.Context

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("biblia_prefs", Context.MODE_PRIVATE)

    var lastBookId: String
        get() = sp.getString("last_book_id", "JHN") ?: "JHN"
        set(value) = sp.edit().putString("last_book_id", value).apply()

    var lastChapter: Int
        get() = sp.getInt("last_chapter", 1)
        set(value) = sp.edit().putInt("last_chapter", value).apply()

    var fontSizeSp: Float
        get() = sp.getFloat("font_size_sp", 19f)
        set(value) = sp.edit().putFloat("font_size_sp", value.coerceIn(14f, 30f)).apply()

    var useSerif: Boolean
        get() = sp.getBoolean("use_serif", true)
        set(value) = sp.edit().putBoolean("use_serif", value).apply()

    var paperTone: PaperTone
        get() = PaperTone.fromKey(sp.getString("paper_tone", PaperTone.WARM.key))
        set(value) = sp.edit().putString("paper_tone", value.key).apply()

    var ttsSpeed: Float
        get() = sp.getFloat("tts_speed", 1.0f)
        set(value) = sp.edit().putFloat("tts_speed", value.coerceIn(0.6f, 1.8f)).apply()

    var useCustomBible: Boolean
        get() = sp.getBoolean("use_custom_bible", false)
        set(value) = sp.edit().putBoolean("use_custom_bible", value).apply()

    var customBibleName: String
        get() = sp.getString("custom_bible_name", "Traducción importada") ?: "Traducción importada"
        set(value) = sp.edit().putString("custom_bible_name", value).apply()
}
