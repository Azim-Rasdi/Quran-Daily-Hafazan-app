package hafazan.core

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNames
import java.util.BitSet
import kotlin.math.roundToInt

enum class JuzOrder { FROM_30, FROM_1 }
/** The other names are steps of versions before 0.4, which open at Listen. */
@OptIn(ExperimentalSerializationApi::class)
enum class Step { @JsonNames("LOOK", "HIDE", "JOIN") LISTEN, TEST }

/** Memorised words [first] until [end]. [day] is when, counted from 1970; null means the user ticked it. */
@Serializable data class Span(val first: Int, val end: Int, val day: Long? = null)

/** What the user chose. [listen] is how often the qari recites each ayah and [again] how often the whole portion, each one of [ROUNDS]. */
@Serializable data class Plan(val size: PortionSize = PortionSize.THIRD, val order: JuzOrder = JuzOrder.FROM_30, val listen: Int = 3, val again: Int = 1, val qari: String = Qari.ALAFASY.name)

/** Place inside one portion. [first] and [end] say which portion, so a session never moves to another. It keeps its [qari] to the end. */
@Serializable data class Session(val first: Int, val end: Int, val step: Step = Step.LISTEN, val qari: String? = null)

/** The last completed portion. [before] is what was already memorised inside it, so that it can be undone. */
@Serializable data class Done(val day: Long, val first: Int, val end: Int, val before: List<Span>, val session: Session)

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
    /** Page to the day it was last recited in revision. */
    val revised: Map<Int, Long> = emptyMap(),
    /** First word of a memorised portion the user went back to; null when at the next one to memorise. */
    val at: Int? = null,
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

    /** Puts the last portion back as it was. Anything ticked elsewhere since then stays. */
    fun undo() = if (done == null) this else unmark(done.first, done.end).let { it.copy(memorised = joined(it.memorised + done.before), session = done.session, done = null, at = null) }

    fun revised(page: Int, day: Long) = copy(revised = revised + (page to day))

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
            require(p.plan.listen in 0..20) { "bad counts" }
            require(p.revised.keys.all { it in 1..PAGE_COUNT }) { "bad page" }
            require(p.at == null || p.at in 0 until WORD_COUNT) { "bad place" }
            // Older versions had other counts, such as 5: they become 3.
            return p.copy(plan = p.plan.copy(listen = if (p.plan.listen in ROUNDS) p.plan.listen else 3, again = if (p.plan.again in ROUNDS) p.plan.again else 1))
        }
    }
}

/** The ayah repeats until the user goes on. */
const val ENDLESS = 0
/** The choices in hafazan. */
val ROUNDS = listOf(1, 3, ENDLESS)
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
    private val held = BitSet(meta.wordCount).apply { progress.memorised.forEach { set(it.first, it.end) } }
    private fun isKnown(first: Int, end: Int) = held.nextClearBit(first) >= end
    private fun portions(page: Int) = portionsOf(page, plan.size, meta)

    private val pages = pageOrder(plan.order, progress.start, meta)
    private val left: List<Portion> = pages
        .filter { p -> meta.wordsOfPage(p).let { (a, b) -> !isKnown(a, b) } }
        .flatMap { p -> portions(p).filter { !isKnown(it.first, it.end) } }
    private fun isKnown(p: Portion) = isKnown(p.first, p.end)

    /** The portion on the screen: the one gone back to, or else the next to memorise. Null when all is memorised. */
    val portion: Portion? = progress.at?.let { word -> portions((1..PAGE_COUNT).first { meta.wordsOfPage(it).second > word }).first { it.end > word } } ?: left.firstOrNull()
    /** Already memorised, and opened again by going back. */
    val known = portion != null && isKnown(portion)
    val remaining = left.size
    val juz = portion?.let { meta.juzOfPage(it.page) }
    val remainingInJuz = left.count { meta.juzOfPage(it.page) == juz }

    /** What is left to memorise in the portion, or all of it when it is known. */
    val pieces: List<Piece> = portion?.let { if (known) wordsByAyah(it.first, it.end, meta) else piecesOf(it) }.orEmpty()

    private fun beside(step: Int): Portion? {
        val p = portion ?: return if (step < 0) portions(pages.last()).last() else null
        val own = portions(p.page); own.getOrNull(own.indexOf(p) + step)?.let { return it }
        val page = pages.getOrNull(pages.indexOf(p.page) + step) ?: return null
        return portions(page).let { if (step < 0) it.last() else it.first() }
    }
    val hasPrevious = beside(-1) != null

    /** Back to the portion before, in the order of memorising. What is memorised stays so. */
    fun previous(): Progress = beside(-1)?.let(::open) ?: progress

    /** Marks this portion memorised [today] and opens the next. From a known portion it only moves on. */
    fun next(today: Long): Progress {
        val p = portion ?: return progress
        if (known) return beside(1)?.let(::open) ?: progress.copy(at = null, session = null)
        return progress.mark(p.first, p.end, today).copy(session = null, at = null, begun = true, done = Done(today, p.first, p.end, before(p), session))
    }

    private fun open(p: Portion) = progress.copy(at = p.first.takeIf { isKnown(p) }, session = null, begun = true)

    /** The user could not recite it: it is given again, from here. */
    fun forget(): Progress = portion?.let { progress.unmark(it.first, it.end).copy(at = null, session = null) } ?: progress

    private fun piecesOf(p: Portion) = buildList {
        var at = held.nextClearBit(p.first)
        while (at < p.end) {
            val ayah = meta.ayahOfWord(at)
            val stop = minOf(p.end, meta.wordsOfAyah(ayah).second, held.nextSetBit(at).let { if (it < 0) Int.MAX_VALUE else it })
            add(Piece(ayah, at, stop)); at = held.nextClearBit(stop)
        }
    }

    /** The saved place if it belongs to this portion, otherwise the beginning. */
    val session: Session = run {
        val new = Session(portion?.first ?: 0, portion?.end ?: 0); val old = progress.session
        if (old == null || old.first != new.first || old.end != new.end) new else old
    }

    /** The voice of this portion. A new choice starts with the next portion. */
    val qari: Qari = Qari.of(session.qari) ?: Qari.of(plan.qari) ?: Qari.ALAFASY

    /** Begins the portion again, with the newly chosen qari. */
    fun restart(): Progress = progress.copy(session = null)

    /**
     * What the qari recites at this step: each ayah as often as chosen before the next, and the whole
     * portion as often as chosen. Without end the portion stands here once and the player begins it again.
     */
    fun clips(): List<Clip> {
        val (rounds, passes) = if (session.step == Step.LISTEN) plan.listen to plan.again else 1 to 1
        val once = clips(pieces.map { it.ayah }.distinct(), maxOf(rounds, 1), meta).map { it.copy(rounds = rounds, passes = passes) }
        return (1..maxOf(passes, 1)).flatMap { n -> once.map { it.copy(pass = n) } }
    }

    /** Where in [clips] to begin with [ayah], in the same [pass] of the portion if there still is one. */
    fun start(ayah: Int, pass: Int = 1): Int = clips().let { all ->
        val n = pass.coerceIn(1, all.lastOrNull()?.pass ?: 1); all.indexOfFirst { it.ayah == ayah && it.pass == n }.coerceAtLeast(0)
    }

    fun goTo(step: Step): Progress = progress.copy(session = session.copy(step = step, qari = qari.name), begun = true)

    private fun before(p: Portion) = progress.memorised.filter { it.end > p.first && it.first < p.end }.map { it.copy(first = maxOf(it.first, p.first), end = minOf(it.end, p.end)) }

    /** The day the last portion falls on, at one a day. */
    fun finishDay(today: Long, portions: Int = remaining): Long = today + portions - if (progress.done?.day == today) 0 else 1

    /** Pages of [juz] fully memorised, and how many it has. */
    fun juzPages(juz: Int): Pair<Int, Int> {
        val pages = (1..PAGE_COUNT).filter { meta.juzOfPage(it) == juz }
        return pages.count { p -> meta.wordsOfPage(p).let { (a, b) -> isKnown(a, b) } } to pages.size
    }

    /** Rough minutes to listen once through the coming portion at another [size]: 1.4 seconds a word, as Mishary Alafasy recites. */
    fun minutes(size: PortionSize): Int {
        val page = portion?.page ?: return 0
        val p = portionsOf(page, size, meta).let { all -> all.find { !isKnown(it) } ?: all.first() }
        return ((if (isKnown(p)) wordsByAyah(p.first, p.end, meta) else piecesOf(p)).sumOf { it.end - it.first } * 1.4 / 60).roundToInt().coerceAtLeast(1)
    }
}
