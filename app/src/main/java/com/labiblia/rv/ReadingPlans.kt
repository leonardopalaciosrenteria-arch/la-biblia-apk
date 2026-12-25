package com.labiblia.rv

object ReadingPlans {

    fun buildAll(books: List<Book>): List<ReadingPlan> {
        val byId = books.associateBy { it.id }
        return listOf(
            buildEvenPlan(
                id = "gospels_30",
                title = "Evangelios en 30 días",
                subtitle = "Mateo, Marcos, Lucas y Juan — unos 3 capítulos al día",
                books = listOfNotNull(byId["MAT"], byId["MRK"], byId["LUK"], byId["JHN"]),
                totalDays = 30
            ),
            buildPsalmsProverbs(byId),
            buildEvenPlan(
                id = "nt_90",
                title = "Nuevo Testamento en 90 días",
                subtitle = "Los 27 libros del Nuevo Testamento en tres meses",
                books = books.filter { it.testament == "NT" },
                totalDays = 90
            ),
            buildEvenPlan(
                id = "bible_365",
                title = "Toda la Biblia en 1 año",
                subtitle = "Los 66 libros (1 189 capítulos) en 365 días",
                books = books,
                totalDays = 365
            )
        )
    }

    private fun buildPsalmsProverbs(byId: Map<String, Book>): ReadingPlan {
        val psa = byId["PSA"]
        val pro = byId["PRO"]
        val days = mutableListOf<PlanDay>()
        for (day in 1..31) {
            val ranges = mutableListOf<ReadingRange>()
            if (psa != null) {
                val psalmsForDay = (day..psa.chapters step 31).toList()
                psalmsForDay.forEach { ch ->
                    ranges.add(ReadingRange(psa.id, psa.name, ch, ch))
                }
            }
            if (pro != null && day <= pro.chapters) {
                ranges.add(ReadingRange(pro.id, pro.name, day, day))
            }
            val title = if (pro != null && day <= pro.chapters) {
                "Salmos $day+ · Proverbios $day"
            } else {
                "Salmos $day+"
            }
            days.add(PlanDay(day, title, ranges))
        }
        return ReadingPlan(
            id = "psalms_proverbs_31",
            title = "Salmos y Proverbios (31 días)",
            subtitle = "Un capítulo de Proverbios y varios Salmos cada día",
            totalDays = 31,
            days = days
        )
    }

    private fun buildEvenPlan(
        id: String,
        title: String,
        subtitle: String,
        books: List<Book>,
        totalDays: Int
    ): ReadingPlan {
        val flat = mutableListOf<Pair<Book, Int>>()
        for (b in books) {
            for (ch in 1..b.chapters) flat.add(b to ch)
        }
        if (flat.isEmpty()) return ReadingPlan(id, title, subtitle, 0, emptyList())

        val days = mutableListOf<PlanDay>()
        val total = flat.size
        for (d in 0 until totalDays) {
            val startIdx = (d * total) / totalDays
            val endIdx = ((d + 1) * total) / totalDays
            if (startIdx >= endIdx) continue
            val slice = flat.subList(startIdx, endIdx)
            val ranges = mutableListOf<ReadingRange>()
            for ((book, ch) in slice) {
                val last = ranges.lastOrNull()
                if (last != null && last.bookId == book.id && last.endChapter + 1 == ch) {
                    ranges[ranges.lastIndex] = last.copy(endChapter = ch)
                } else {
                    ranges.add(ReadingRange(book.id, book.name, ch, ch))
                }
            }
            days.add(PlanDay(d + 1, ranges.joinToString(" · ") { it.label() }, ranges))
        }
        return ReadingPlan(id, title, subtitle, days.size, days)
    }
}
