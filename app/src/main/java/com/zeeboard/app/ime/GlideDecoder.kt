package com.zeeboard.app.ime

/**
 * Offline word model used by glide ("slide") typing and the suggestion strip.
 * It combines the built-in common-word list with [LearnedWords], so words you use get decoded
 * and suggested more and more reliably.
 */
class GlideDecoder(private val learned: LearnedWords) {

    private class Entry(val word: String, val collapsed: String, val rank: Int)

    private val builtIn: List<Entry> by lazy {
        GlideWords.TEXT.split(' ')
            .filter { it.length >= 2 }
            .mapIndexed { index, w -> Entry(w, collapse(w), index) }
    }

    private val byEnds: Map<String, List<Entry>> by lazy {
        builtIn.groupBy { "${it.word.first()}${it.word.last()}" }
    }

    private fun collapse(w: String): String = buildString {
        w.forEach { c -> if (isEmpty() || last() != c) append(c) }
    }

    /** Matches the finger path (letter keys crossed, in order) to the most likely word. */
    fun decode(path: List<String>): String? {
        if (path.size < 2) return null
        val keys = path.map { it.lowercase().first() }
        val first = keys.first()
        val last = keys.last()

        var best: String? = null
        var bestScore = Double.MAX_VALUE

        fun consider(word: String, collapsed: String, bonusOrRank: Double) {
            if (!isSubsequence(collapsed, keys)) return
            val score = (keys.size - collapsed.length) * 3.0 + bonusOrRank
            if (score < bestScore) {
                bestScore = score
                best = word
            }
        }

        byEnds["$first$last"]?.forEach { consider(it.word, it.collapsed, it.rank * 0.02) }
        // Learned words win ties and can beat common words by being used often.
        learned.read { words ->
            for ((word, count) in words) {
                if (word.first() == first && word.last() == last) {
                    consider(word, collapse(word), -minOf(count, 40) * 0.25)
                }
            }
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
        val capitalized = prefix.first().isUpperCase()
        return result.take(limit).map { w -> if (capitalized) w.replaceFirstChar { it.uppercaseChar() } else w }
    }

    private fun isSubsequence(word: String, keys: List<Char>): Boolean {
        var i = 0
        for (k in keys) {
            if (i < word.length && word[i] == k) i++
        }
        return i == word.length
    }
}
