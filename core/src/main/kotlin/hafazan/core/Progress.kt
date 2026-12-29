package hafazan.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.BitSet
import kotlin.math.roundToInt

enum class JuzOrder { FROM_30, FROM_1 }
enum class Step { LISTEN, LOOK, HIDE, JOIN, TEST }

/** Memorised words [first] until [end]. [day] is when, counted from 1970; null means the user ticked it. */
@Serializable data class Span(val first: Int, val end: Int, val day: Long? = null)

/** What the user chose. [look] and [hide] are recitations of each ayah with the text shown and hidden, [listen] is how often the qari says it first. */
@Serializable data class Plan(val size: PortionSize = PortionSize.THIRD, val order: JuzOrder = JuzOrder.FROM_30, val look: Int = 5, val hide: Int = 5, val join: Int = 1, val listen: Int = 3, val qari: String = Qari.ALAFASY.name)

/** Place inside one portion. [first] and [end] say which portion, so a session never moves to another. It keeps its [qari] to the end. */
@Serializable data class Session(val first: Int, val end: Int, val step: Step = Step.LISTEN, val piece: Int = 0, val count: Int = 0, val qari: String? = null)

/** The last completed portion. [before] is what was already memorised inside it, so that it can be undone. */
@Serializable data class Done(val day: Long, val first: Int, val end: Int, val before: List<Span>, val session: Session, val goOn: Boolean = false)

/** Everything saved. Word numbers refer to the KFGQPC text bundled with the app. */
@Serializable
data class Progress(
    val version: Int = 1,
    val memorised: List<Span> = emptyList(),
    val plan: Plan = Plan(),
    /** Page chosen with "Start hafazan here". */
    val start: Int? = null,
    val session: Session? = null,
    val done: Done? = null,
    /** False until the user has chosen a portion size on the first day. */
    val begun: Boolean = false,
) {
    /** Marks what is not yet memorised in the range. What was already memorised keeps its date. */
    fun mark(first: Int, end: Int, day: Long? = null): Progress {
        val new = ArrayList<Span>(); var at = first
        for (s in memorised) if (s.end > first && s.first < end) { if (s.first > at) new += Span(at, s.first, day); at = maxOf(at, s.end) }
        if (at < end) new += Span(at, end, day)
        return copy(memorised = joined(memorised + new))
    }

    fun unmark(first: Int, end: Int) = copy(memorised = memorised.flatMap { s ->
        if (s.end <= first || s.first >= end) listOf(s)
        else listOfNotNull(Span(s.first, first, s.day).takeIf { s.first < first }, Span(end, s.end, s.day).takeIf { s.end > end })
    })

    fun isMemorised(first: Int, end: Int): Boolean {
        var at = first
        for (s in memorised) { if (s.first > at) break; if (s.end > at) at = s.end }
        return at >= end
    }

    fun hasAny(first: Int, end: Int) = memorised.any { it.end > first && it.first < end }

    /** True when part of the range was memorised in a session, so that removing it loses a date. */
    fun hasDates(first: Int, end: Int) = memorised.any { it.day != null && it.end > first && it.first < end }

    fun isDone(today: Long) = done != null && done.day == today && !done.goOn
    fun continueToday() = copy(done = done?.copy(goOn = true))
    /** Puts the last portion back as it was. Anything ticked elsewhere since then stays. */
    fun undo() = if (done == null) this else unmark(done.first, done.end).let { it.copy(memorised = joined(it.memorised + done.before), session = done.session, done = null) }

    fun toJson(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

        /** Neighbouring words memorised on the same day become one span. */
        private fun joined(spans: List<Span>): List<Span> {
            val out = ArrayList<Span>()
            for (s in spans.sortedBy { it.first }) {
                val last = out.lastOrNull()
                if (last != null && last.end == s.first && last.day == s.day) out[out.lastIndex] = last.copy(end = s.end) else out += s
            }
            return out
        }

        /** Throws [IllegalArgumentException] for anything that is not a complete, valid progress file. */
        fun parse(text: String): Progress {
            val p = json.decodeFromString(serializer(), text)
            require(p.version == 1) { "unknown version ${p.version}" }
            for (list in listOfNotNull(p.memorised, p.done?.before)) {
                var at = 0
                for (s in list) { require(s.first >= at && s.end > s.first && s.end <= WORD_COUNT) { "bad span $s" }; at = s.end }
            }
            require(p.start == null || p.start in 1..PAGE_COUNT) { "bad start" }
            require(p.plan.look in REPEATS && p.plan.hide in REPEATS && p.plan.join in REPEATS && p.plan.listen in REPEATS) { "bad counts" }
            return p
        }
    }
}

val REPEATS = 1..20
/** Words in the bundled text; the data checks stop the build if it changes. */
const val WORD_COUNT = 77432

/**
 * All pages in the order they will be memorised. Juz follow [order], each read forward. A [start]
 * page comes first, then the rest of its juz, then the pages of that juz before it.
 */
fun pageOrder(order: JuzOrder, start: Int?, meta: QuranMeta): List<Int> {
    val pages = (1..PAGE_COUNT).groupBy(meta::juzOfPage)
    val juz = if (order == JuzOrder.FROM_30) (30 downTo 1).toList() else (1..30).toList()
    if (start == null) return juz.flatMap(pages::getValue)
    val at = juz.indexOf(meta.juzOfPage(start)); val own = pages.getValue(juz[at])
    return own.filter { it >= start } + own.filter { it < start } + (juz.drop(at + 1) + juz.take(at)).flatMap(pages::getValue)
}

/** An ayah, or the part of it still to be memorised, inside a portion. */
data class Piece(val ayah: Int, val first: Int, val end: Int)

/** Works out from the saved [progress] what comes now. Every action returns the new progress to save. */
class Journey(private val meta: QuranMeta, val progress: Progress) {
    private val plan = progress.plan
    private val known = BitSet(meta.wordCount).apply { progress.memorised.forEach { set(it.first, it.end) } }
    private fun isKnown(first: Int, end: Int) = known.nextClearBit(first) >= end
    private fun portions(page: Int) = portionsOf(page, plan.size, meta)

    private val left: List<Portion> = pageOrder(plan.order, progress.start, meta)
        .filter { p -> meta.wordsOfPage(p).let { (a, b) -> !isKnown(a, b) } }
        .flatMap { p -> portions(p).filter { !isKnown(it.first, it.end) } }

    /** Today's portion, or null when the whole Quran is memorised. */
    val portion: Portion? = left.firstOrNull()
    val remaining = left.size
    val juz = portion?.let { meta.juzOfPage(it.page) }
    val remainingInJuz = left.count { meta.juzOfPage(it.page) == juz }

    val pieces: List<Piece> = portion?.let(::piecesOf).orEmpty()

    private fun piecesOf(p: Portion) = buildList {
        var at = known.nextClearBit(p.first)
        while (at < p.end) {
            val ayah = meta.ayahOfWord(at)
            val stop = minOf(p.end, meta.wordsOfAyah(ayah).second, known.nextSetBit(at).let { if (it < 0) Int.MAX_VALUE else it })
            add(Piece(ayah, at, stop)); at = known.nextClearBit(stop)
        }
    }

    /** The saved place if it belongs to this portion, otherwise the beginning. */
    val session: Session = run {
        val new = Session(portion?.first ?: 0, portion?.end ?: 0); val old = progress.session
        if (old == null || old.first != new.first || old.end != new.end || old.piece !in pieces.indices) new else old
    }

    /** The voice of this portion. A new choice starts with the next portion. */
    val qari: Qari = Qari.of(session.qari) ?: Qari.of(plan.qari) ?: Qari.ALAFASY

    /** Begins the portion again, with the newly chosen qari. */
    fun restart(): Progress = progress.copy(session = null)

    /** What the qari recites at this step. */
    fun clips(): List<Clip> {
        val i = session.piece
        val (part, times) = when (session.step) {
            Step.LISTEN, Step.TEST -> pieces to 1
            Step.LOOK -> pieces.subList(i, i + 1) to plan.listen
            Step.HIDE -> pieces.subList(i, i + 1) to 1
            Step.JOIN -> pieces.take(i + 1) to 1
        }
        return clips(part.map { it.ayah }.distinct(), times, meta)
    }

    private fun at(step: Step, piece: Int, count: Int = 0) = progress.copy(session = session.copy(step = step, piece = piece, count = count, qari = qari.name), begun = true)

    val target: Int get() = when (session.step) { Step.LOOK -> plan.look; Step.HIDE -> plan.hide; Step.JOIN -> plan.join; else -> 1 }

    /** One recitation finished. */
    fun recited(): Progress = if (session.count + 1 < target) at(session.step, session.piece, session.count + 1) else skip()

    /** Moves on without finishing the count. */
    fun skip(): Progress {
        val i = session.piece
        return when (session.step) {
            Step.LISTEN -> at(Step.LOOK, 0)
            Step.LOOK -> at(Step.HIDE, i)
            Step.HIDE -> if (i > 0) at(Step.JOIN, i) else afterPiece(i)
            Step.JOIN -> afterPiece(i)
            Step.TEST -> progress
        }
    }

    private fun afterPiece(i: Int) = if (i + 1 < pieces.size) at(Step.LOOK, i + 1) else at(Step.TEST, i)

    fun goTo(step: Step): Progress = when {
        step == Step.JOIN && pieces.size < 2 -> at(Step.TEST, 0)
        step == Step.JOIN -> at(Step.JOIN, maxOf(1, session.piece))
        step == Step.LISTEN -> at(step, 0)
        else -> at(step, session.piece)
    }

    fun memorise(today: Long): Progress = portion?.let { p ->
        progress.mark(p.first, p.end, today).copy(session = null, begun = true, done = Done(today, p.first, p.end, before(p), session))
    } ?: progress

    private fun before(p: Portion) = progress.memorised.filter { it.end > p.first && it.first < p.end }.map { it.copy(first = maxOf(it.first, p.first), end = minOf(it.end, p.end)) }

    /** The day the last portion falls on, at one a day. */
    fun finishDay(today: Long, portions: Int = remaining): Long = today + portions - if (progress.isDone(today)) 0 else 1

    /** Pages of [juz] fully memorised, and how many it has. */
    fun juzPages(juz: Int): Pair<Int, Int> {
        val pages = (1..PAGE_COUNT).filter { meta.juzOfPage(it) == juz }
        return pages.count { p -> meta.wordsOfPage(p).let { (a, b) -> isKnown(a, b) } } to pages.size
    }

    /** Rough minutes for the coming portion at another [size]: about a second a word for each recitation. */
    fun minutes(size: PortionSize): Int {
        val page = portion?.page ?: return 0
        val p = portionsOf(page, size, meta).first { !isKnown(it.first, it.end) }
        val parts = piecesOf(p).map { it.end - it.first }; val words = parts.sum()
        val joining = parts.runningReduce { a, b -> a + b }.drop(1).sum() * plan.join
        return ((words * (1.4 + plan.look + plan.hide + 1) + joining) / 60).roundToInt().coerceAtLeast(1)
    }
}
