package com.zeeboard.app.ime

import androidx.compose.ui.geometry.Offset
import kotlin.math.acos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Offline word model for glide typing, completions and next-word prediction.
 *
 * Glide decoding compares the real finger path against the ideal path through the letter keys of each
 * candidate word, using the actual on-screen key centers. The start key, end key and sharp corners of the
 * swipe weigh the most; word frequency (built-in rank or your personal usage) breaks ties.
 */
class GlideDecoder(private val learned: LearnedWords) {

    private class Entry(val word: String, val collapsed: String, val rank: Int)

    private val builtIn: List<Entry> by lazy {
        GlideWords.TEXT.split(' ')
            .filter { it.length >= 2 }
            .mapIndexed { index, w -> Entry(w, collapse(w), index) }
    }

    private fun collapse(w: String): String = buildString {
        w.forEach { c -> if (isEmpty() || last() != c) append(c) }
    }

    /**
     * @param points finger path in window coordinates
     * @param keyPath letter keys the finger crossed, in order (used as a soft sequence check)
     * @param centers center of every letter key in window coordinates
     * @param keyWidth width of a letter key in pixels
     */
    fun decode(points: List<Offset>, keyPath: List<String>, centers: Map<String, Offset>, keyWidth: Float): String? {
        if (points.size < 2 || centers.isEmpty() || keyWidth <= 0f) return null
        val start = points.first()
        val end = points.last()
        val startKeys = nearKeys(start, centers, keyWidth * 1.6f)
        val endKeys = nearKeys(end, centers, keyWidth * 1.6f)
        if (startKeys.isEmpty() || endKeys.isEmpty()) return null

        val userResampled = resample(points, SAMPLES)
        val corners = findCorners(points, keyWidth)
        val pathLetters = keyPath.map { it.lowercase().first() }

        var best: String? = null
        var bestScore = Double.MAX_VALUE

        fun consider(word: String, collapsed: String, frequencyTerm: Double) {
            if (collapsed.length < 2) return
            if (collapsed.first() !in startKeys || collapsed.last() !in endKeys) return
            val ideal = ArrayList<Offset>(collapsed.length)
            for (ch in collapsed) ideal.add(centers[ch.toString()] ?: return)

            val idealResampled = resample(ideal, SAMPLES)
            var spatial = 0.0
            for (i in 0 until SAMPLES) spatial += (userResampled[i] - idealResampled[i]).getDistance()
            spatial /= (SAMPLES * keyWidth)

            var cornerCost = 0.0
            if (corners.isNotEmpty()) {
                for (c in corners) cornerCost += ideal.minOf { (it - c).getDistance() }
                cornerCost /= (corners.size * keyWidth)
            }

            val missing = missingFromPath(collapsed, pathLetters).toDouble() / collapsed.length
            val ends = ((start - ideal.first()).getDistance() + (end - ideal.last()).getDistance()) / keyWidth

            val score = spatial + 0.5 * cornerCost + 0.8 * missing + 0.25 * ends + frequencyTerm
            if (score < bestScore) {
                bestScore = score
                best = word
            }
        }

        for (e in builtIn) consider(e.word, e.collapsed, e.rank * 0.0006)
        learned.read { words ->
            for ((word, count) in words) consider(word, collapse(word), -min(count, 40) * 0.01)
        }
        return best
    }

    /** Up to [limit] completions for the word being typed, learned words first. */
    fun suggest(prefix: String, limit: Int): List<String> {
        if (prefix.isEmpty()) return emptyList()
        val lower = prefix.lowercase()
        val result = LinkedHashSet<String>()
        learned.read { words ->
            words.entries
                .filter { it.key.startsWith(lower) && it.key != lower }
                .sortedByDescending { it.value }
                .take(limit)
                .forEach { result.add(it.key) }
        }
        if (result.size < limit) {
            for (e in builtIn) {
                if (e.word.startsWith(lower) && e.word != lower) {
                    result.add(e.word)
                    if (result.size >= limit) break
                }
            }
        }
        // Keep what the user typed as a candidate when we have fewer than [limit] completions.
        if (result.size < limit && prefix.length > 1) result.add(lower)
        val capitalized = prefix.first().isUpperCase()
        return result.take(limit).map { w -> if (capitalized) w.replaceFirstChar { it.uppercaseChar() } else w }
    }

    /** Three next-word candidates: your own bigrams, then the built-in table, then common starters. */
    fun nextWords(previous: String, limit: Int): List<String> {
        val prev = previous.lowercase()
        val result = LinkedHashSet<String>()
        if (prev.isNotEmpty()) {
            learned.nextWords(prev, limit).forEach { result.add(it) }
            NextWordData.continuations[prev]?.forEach { if (result.size < limit) result.add(it) }
        }
        for (w in NextWordData.starters) {
            if (result.size >= limit) break
            result.add(w)
        }
        return result.take(limit).toList()
    }

    // ───────────────────────── geometry helpers ─────────────────────────

    private fun nearKeys(p: Offset, centers: Map<String, Offset>, radius: Float): Set<Char> =
        centers.filter { (_, c) -> (c - p).getDistance() <= radius }.keys.map { it.first() }.toSet()

    private fun missingFromPath(word: String, pathLetters: List<Char>): Int {
        var i = 0
        for (k in pathLetters) {
            if (i < word.length && word[i] == k) i++
        }
        return word.length - i
    }

    private fun resample(pts: List<Offset>, n: Int): List<Offset> {
        if (pts.size < 2) return List(n) { pts.firstOrNull() ?: Offset.Zero }
        val cumulative = DoubleArray(pts.size)
        for (i in 1 until pts.size) cumulative[i] = cumulative[i - 1] + (pts[i] - pts[i - 1]).getDistance()
        val total = cumulative.last()
        if (total <= 0.0) return List(n) { pts.first() }
        val out = ArrayList<Offset>(n)
        var seg = 1
        for (k in 0 until n) {
            val target = total * k / (n - 1)
            while (seg < pts.size - 1 && cumulative[seg] < target) seg++
            val span = cumulative[seg] - cumulative[seg - 1]
            val t = if (span <= 0.0) 0f else ((target - cumulative[seg - 1]) / span).toFloat()
            out.add(pts[seg - 1] + (pts[seg] - pts[seg - 1]) * t)
        }
        return out
    }

    /** Points where the swipe changes direction sharply: the letters the user meant to hit. */
    private fun findCorners(points: List<Offset>, keyWidth: Float): List<Offset> {
        val step = max(3, points.size / 24)
        val corners = ArrayList<Offset>()
        var i = step
        while (i + step < points.size) {
            val a = points[i] - points[i - step]
            val b = points[i + step] - points[i]
            val la = a.getDistance()
            val lb = b.getDistance()
            if (la > keyWidth * 0.25f && lb > keyWidth * 0.25f) {
                val cos = ((a.x * b.x + a.y * b.y) / (la * lb)).coerceIn(-1f, 1f)
                if (acos(cos.toDouble()) > Math.toRadians(55.0)) corners.add(points[i])
            }
            i += step
        }
        return corners
    }

    private companion object {
        const val SAMPLES = 24
    }
}
