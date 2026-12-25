package com.labiblia.rv

import java.text.Normalizer
import java.util.Locale

object TextNorm {
    private val diacriticsRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val refRegex = Regex("^\\s*([1-3]?\\s*[a-zñ]+)\\.?\\s+(\\d+)(?:\\s*[:.,]\\s*(\\d+))?\\s*$")

    private val aliases = mapOf(
        "gn" to "GEN", "gen" to "GEN", "genesis" to "GEN",
        "ex" to "EXO", "exo" to "EXO", "exodo" to "EXO",
        "lv" to "LEV", "lev" to "LEV", "levitico" to "LEV",
        "nm" to "NUM", "num" to "NUM", "numeros" to "NUM",
        "dt" to "DEU", "deut" to "DEU", "deuteronomio" to "DEU",
        "jos" to "JOS", "josue" to "JOS",
        "jue" to "JDG", "jueces" to "JDG",
        "rut" to "RUT", "rt" to "RUT",
        "1sam" to "1SA", "1s" to "1SA", "1samuel" to "1SA",
        "2sam" to "2SA", "2s" to "2SA", "2samuel" to "2SA",
        "1re" to "1KI", "1rey" to "1KI", "1reyes" to "1KI",
        "2re" to "2KI", "2rey" to "2KI", "2reyes" to "2KI",
        "1cr" to "1CH", "1cro" to "1CH", "1cronicas" to "1CH",
        "2cr" to "2CH", "2cro" to "2CH", "2cronicas" to "2CH",
        "esd" to "EZR", "esdras" to "EZR",
        "neh" to "NEH", "nehemias" to "NEH",
        "est" to "EST", "ester" to "EST",
        "job" to "JOB",
        "sal" to "PSA", "salmo" to "PSA", "salmos" to "PSA",
        "pr" to "PRO", "prov" to "PRO", "proverbios" to "PRO",
        "ec" to "ECC", "ecl" to "ECC", "eclesiastes" to "ECC",
        "cnt" to "SNG", "cant" to "SNG", "cantares" to "SNG",
        "is" to "ISA", "isa" to "ISA", "isaias" to "ISA",
        "jer" to "JER", "jeremias" to "JER",
        "lm" to "LAM", "lam" to "LAM", "lamentaciones" to "LAM",
        "ez" to "EZK", "eze" to "EZK", "ezequiel" to "EZK",
        "dn" to "DAN", "dan" to "DAN", "daniel" to "DAN",
        "os" to "HOS", "oseas" to "HOS",
        "jl" to "JOL", "joel" to "JOL",
        "am" to "AMO", "amos" to "AMO",
        "abd" to "OBA", "abdias" to "OBA",
        "jon" to "JON", "jonas" to "JON",
        "mi" to "MIC", "miq" to "MIC", "miqueas" to "MIC",
        "nah" to "NAM", "nahum" to "NAM",
        "hab" to "HAB", "habacuc" to "HAB",
        "sof" to "ZEP", "sofonias" to "ZEP",
        "hag" to "HAG", "hageo" to "HAG",
        "zac" to "ZEC", "zacarias" to "ZEC",
        "mal" to "MAL", "malaquias" to "MAL",
        "mt" to "MAT", "mat" to "MAT", "mateo" to "MAT",
        "mr" to "MRK", "mar" to "MRK", "marcos" to "MRK",
        "lc" to "LUK", "luc" to "LUK", "lucas" to "LUK",
        "jn" to "JHN", "juan" to "JHN",
        "hch" to "ACT", "hech" to "ACT", "hechos" to "ACT",
        "ro" to "ROM", "rom" to "ROM", "romanos" to "ROM",
        "1co" to "1CO", "1cor" to "1CO", "1corintios" to "1CO",
        "2co" to "2CO", "2cor" to "2CO", "2corintios" to "2CO",
        "ga" to "GAL", "gal" to "GAL", "galatas" to "GAL",
        "ef" to "EPH", "efe" to "EPH", "efesios" to "EPH",
        "fil" to "PHP", "flp" to "PHP", "filipenses" to "PHP",
        "col" to "COL", "colosenses" to "COL",
        "1ts" to "1TH", "1tes" to "1TH", "1tesalonicenses" to "1TH",
        "2ts" to "2TH", "2tes" to "2TH", "2tesalonicenses" to "2TH",
        "1ti" to "1TI", "1tim" to "1TI", "1timoteo" to "1TI",
        "2ti" to "2TI", "2tim" to "2TI", "2timoteo" to "2TI",
        "tit" to "TIT", "tito" to "TIT",
        "flm" to "PHM", "filemon" to "PHM",
        "he" to "HEB", "heb" to "HEB", "hebreos" to "HEB",
        "stg" to "JAS", "snt" to "JAS", "santiago" to "JAS",
        "1p" to "1PE", "1pe" to "1PE", "1ped" to "1PE", "1pedro" to "1PE",
        "2p" to "2PE", "2pe" to "2PE", "2ped" to "2PE", "2pedro" to "2PE",
        "1jn" to "1JN", "1juan" to "1JN",
        "2jn" to "2JN", "2juan" to "2JN",
        "3jn" to "3JN", "3juan" to "3JN",
        "jud" to "JUD", "judas" to "JUD",
        "ap" to "REV", "apoc" to "REV", "apocalipsis" to "REV"
    )

    fun normalize(input: String): String {
        val decomposed = Normalizer.normalize(input.lowercase(Locale("es")), Normalizer.Form.NFD)
        return diacriticsRegex.replace(decomposed, "")
    }

    fun parseReference(query: String, books: List<Book>): PassageRef? {
        val cleaned = normalize(query)
            .replace("san ", "")
            .replace("santa ", "")
            .trim()
        val match = refRegex.matchEntire(cleaned) ?: return null
        val bookToken = match.groupValues[1].replace("\\s+".toRegex(), "")
        val chapter = match.groupValues[2].toIntOrNull() ?: return null
        val verse = match.groupValues[3].toIntOrNull()

        val bookId = aliases[bookToken]
        val book = if (bookId != null) {
            books.firstOrNull { it.id == bookId }
        } else {
            books.firstOrNull { it.nameNorm.replace(" ", "") == bookToken }
                ?: books.firstOrNull { it.nameNorm.replace(" ", "").startsWith(bookToken) && bookToken.length >= 3 }
        } ?: return null

        if (chapter < 1 || chapter > book.chapters) return null
        return PassageRef(book.id, book.name, chapter, verse)
    }
}
