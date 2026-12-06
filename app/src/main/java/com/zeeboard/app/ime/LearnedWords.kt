package com.zeeboard.app.ime

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * Your personal dictionary, stored only on this device (filesDir/learned_words.txt).
 * Words you type or glide are counted; glide typing and the suggestion strip both prefer them.
 */
class LearnedWords(private val file: File) {
    private val counts = HashMap<String, Int>()
    private val bigrams = HashMap<String, Int>() // "previous next" -> count
    private var dirty = false
    private var unsavedLearns = 0

    private val _size = MutableStateFlow(0)
    val size: StateFlow<Int> get() = _size

    init {
        load()
    }

    private fun load() {
        runCatching {
            if (file.exists()) {
                file.forEachLine { line ->
                    val parts = line.split('\t')
                    if (parts.getOrNull(0) == "B") {
                        val pair = parts.getOrNull(1).orEmpty()
                        if (pair.contains(' ')) bigrams[pair] = parts.getOrNull(2)?.toIntOrNull() ?: 1
                    } else {
                        val word = parts.getOrNull(0).orEmpty()
                        val count = parts.getOrNull(1)?.toIntOrNull() ?: 1
                        if (word.length >= 2) counts[word] = count
                    }
                }
            }
        }
        _size.value = counts.size
    }

    @Synchronized
    fun learn(word: String) {
        if (word.length < 2 || word.length > 32) return
        counts[word] = (counts[word] ?: 0) + 1
        if (counts.size > MAX_WORDS) {
            val weakest = counts.entries.minByOrNull { it.value }?.key
            if (weakest != null && weakest != word) counts.remove(weakest)
        }
        dirty = true
        unsavedLearns++
        _size.value = counts.size
        if (unsavedLearns >= 20) saveLocked()
    }

    @Synchronized
    fun learnBigram(previous: String, next: String) {
        if (previous.length < 2 || next.length < 2) return
        val key = "$previous $next"
        bigrams[key] = (bigrams[key] ?: 0) + 1
        if (bigrams.size > MAX_WORDS * 2) {
            bigrams.entries.minByOrNull { it.value }?.key?.let { if (it != key) bigrams.remove(it) }
        }
        dirty = true
    }

    /** Words that most often followed [previous] in your own typing. */
    @Synchronized
    fun nextWords(previous: String, limit: Int): List<String> {
        val prefix = "$previous "
        return bigrams.entries
            .filter { it.key.startsWith(prefix) }
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key.substring(prefix.length) }
    }

    /** Adds or overwrites a word (custom dictionary editor). */
    @Synchronized
    fun put(word: String, count: Int = 5) {
        if (word.length < 2 || word.length > 32) return
        counts[word] = count
        dirty = true
        _size.value = counts.size
        saveLocked()
    }

    @Synchronized
    fun forget(word: String) {
        if (counts.remove(word) != null) {
            dirty = true
            _size.value = counts.size
        }
    }

    @Synchronized
    fun clear(): Map<String, Int> {
        val previous = HashMap(counts)
        counts.clear()
        bigrams.clear()
        dirty = true
        _size.value = 0
        saveLocked()
        return previous
    }

    @Synchronized
    fun restore(words: Map<String, Int>) {
        counts.putAll(words)
        dirty = true
        _size.value = counts.size
        saveLocked()
    }

    @Synchronized
    fun <T> read(block: (Map<String, Int>) -> T): T = block(counts)

    @Synchronized
    fun saveIfDirty() {
        if (dirty) saveLocked()
    }

    private fun saveLocked() {
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.bufferedWriter().use { out ->
                counts.forEach { (w, c) -> out.write("$w\t$c\n") }
                bigrams.forEach { (pair, c) -> out.write("B\t$pair\t$c\n") }
            }
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        }
        dirty = false
        unsavedLearns = 0
    }

    private companion object {
        const val MAX_WORDS = 6000
    }
}
