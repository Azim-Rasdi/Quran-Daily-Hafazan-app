package hafazan.core

/** A page to revise. [pieces] is its memorised part. [last] is the day its oldest part was last recited, null if never. */
data class RevisionPage(val page: Int, val pieces: List<Piece>, val last: Long?)

/** Longest unrevised first; what was ticked and never revised comes before that. Today's own portion waits until tomorrow. */
fun revisionOf(progress: Progress, today: Long, meta: QuranMeta): List<RevisionPage> {
    val spans = progress.memorised.filter { it.day == null || it.day < today }
    return (1..PAGE_COUNT).mapNotNull { page ->
        val (first, end) = meta.wordsOfPage(page)
        val here = spans.filter { it.end > first && it.first < end }
        if (here.isEmpty()) return@mapNotNull null
        val at = progress.revised[page]
        val days = here.map { s -> listOfNotNull(s.day, at).maxOrNull() }
        RevisionPage(page, pieces(here, first, end, meta), if (null in days) null else days.minOf { it!! })
    }.sortedWith(compareBy({ it.last ?: Long.MIN_VALUE }, { it.page }))
}

/** The words from [first] until [end], divided by ayah. */
fun wordsByAyah(first: Int, end: Int, meta: QuranMeta) = pieces(listOf(Span(first, end)), first, end, meta)

private fun pieces(spans: List<Span>, first: Int, end: Int, meta: QuranMeta): List<Piece> {
    val out = ArrayList<Piece>()
    for (s in spans) {
        var at = maxOf(s.first, first); val stop = minOf(s.end, end)
        while (at < stop) {
            val ayah = meta.ayahOfWord(at); val to = minOf(stop, meta.wordsOfAyah(ayah).second); val last = out.lastOrNull()
            if (last != null && last.ayah == ayah && last.end == at) out[out.lastIndex] = last.copy(end = to) else out += Piece(ayah, at, to)
            at = to
        }
    }
    return out
}
