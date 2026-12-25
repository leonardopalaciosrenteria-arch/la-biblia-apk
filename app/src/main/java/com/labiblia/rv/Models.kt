package com.labiblia.rv

data class Book(
    val order: Int,
    val id: String,
    val name: String,
    val nameNorm: String,
    val testament: String, // "AT" or "NT"
    val chapters: Int
)

data class Verse(
    val order: Int,
    val bookId: String,
    val bookName: String,
    val chapter: Int,
    val verse: Int,
    val text: String
)

data class VerseAnnotation(
    val bookId: String,
    val bookName: String,
    val chapter: Int,
    val verse: Int,
    val isFavorite: Boolean = false,
    val highlightColor: Int = HIGHLIGHT_NONE,
    val note: String = "",
    val updatedAt: Long = 0L
) {
    val isEmpty: Boolean
        get() = !isFavorite && highlightColor == HIGHLIGHT_NONE && note.isBlank()

    companion object {
        const val HIGHLIGHT_NONE = 0
        const val HIGHLIGHT_YELLOW = 1
        const val HIGHLIGHT_GREEN = 2
        const val HIGHLIGHT_BLUE = 3
        const val HIGHLIGHT_ROSE = 4
        const val HIGHLIGHT_LAVENDER = 5
    }
}

data class SavedEntry(
    val annotation: VerseAnnotation,
    val verseText: String
)

data class SearchHit(
    val bookId: String,
    val bookName: String,
    val testament: String,
    val chapter: Int,
    val verse: Int,
    val text: String
)

data class PassageRef(
    val bookId: String,
    val bookName: String,
    val chapter: Int,
    val verse: Int? = null
)

data class ReadingRange(
    val bookId: String,
    val bookName: String,
    val startChapter: Int,
    val endChapter: Int
) {
    fun label(): String = if (startChapter == endChapter) {
        "$bookName $startChapter"
    } else {
        "$bookName $startChapter–$endChapter"
    }
}

data class PlanDay(
    val dayNumber: Int,
    val title: String,
    val ranges: List<ReadingRange>
)

data class ReadingPlan(
    val id: String,
    val title: String,
    val subtitle: String,
    val totalDays: Int,
    val days: List<PlanDay>
)

enum class PaperTone(val key: String, val label: String, val bgRes: Int, val surfaceRes: Int, val cardRes: Int, val navRes: Int) {
    WARM("warm", "Papel cálido", R.color.paper_bg, R.color.paper_surface, R.color.paper_card, R.color.paper_nav),
    IVORY("ivory", "Marfil suave", R.color.paper_ivory, R.color.paper_surface, R.color.paper_ivory, R.color.paper_bg),
    CREAM("cream", "Crema", R.color.paper_cream, R.color.paper_divider, R.color.paper_bg, R.color.paper_surface);

    companion object {
        fun fromKey(key: String?): PaperTone = values().firstOrNull { it.key == key } ?: WARM
    }
}
