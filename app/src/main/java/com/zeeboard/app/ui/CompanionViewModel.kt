package com.zeeboard.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zeeboard.app.ZeeboardApp
import com.zeeboard.app.data.ClipboardItemEntity
import com.zeeboard.app.data.ClipboardTier
import com.zeeboard.app.data.DeletedTextEntity
import com.zeeboard.app.data.SessionSummary
import com.zeeboard.app.data.TypingHistoryEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

enum class TimeFilterMode(val label: String) {
    ALL("All Day"),
    MORNING("Morning"),
    AFTERNOON("Afternoon"),
    EVENING("Evening"),
    CUSTOM("After Time")
}

data class DateRangeFilter(val fromTs: Long? = null, val toTs: Long? = null) {
    val isActive: Boolean get() = fromTs != null
}

data class TimeFilter(val mode: TimeFilterMode = TimeFilterMode.ALL, val afterMinutes: Int = 9 * 60) {
    val isActive: Boolean get() = mode != TimeFilterMode.ALL
}

fun matchesTimeFilter(timestamp: Long, filter: TimeFilter): Boolean {
    if (filter.mode == TimeFilterMode.ALL) return true
    val time = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalTime()
    val minuteOfDay = time.hour * 60 + time.minute
    return when (filter.mode) {
        TimeFilterMode.ALL -> true
        TimeFilterMode.MORNING -> time.hour in 5..11
        TimeFilterMode.AFTERNOON -> time.hour in 12..16
        TimeFilterMode.EVENING -> time.hour >= 17 || time.hour < 5
        TimeFilterMode.CUSTOM -> minuteOfDay >= filter.afterMinutes
    }
}

/**
 * Holds search/filter/selection state for the companion app so it survives rotation,
 * and exposes the three database-backed lists as lifecycle-friendly StateFlows.
 * `null` means "still loading", which lets the UI avoid flashing an empty state.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class CompanionViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ZeeboardApp
    private val repo = app.repository

    val searchQuery = MutableStateFlow("")
    val dateRange = MutableStateFlow(DateRangeFilter())
    val timeFilter = MutableStateFlow(TimeFilter())
    val clipboardFilter = MutableStateFlow<ClipboardTier?>(null)

    /** Keys of the selected rows on the current tab (session id, or row id as text). */
    val selection = MutableStateFlow<Set<String>>(emptySet())

    private val debouncedQuery = searchQuery.debounce(150).distinctUntilChanged().map { it.trim() }

    val sessions: StateFlow<List<SessionSummary>?> =
        combine(debouncedQuery, dateRange) { q, d -> q to d }
            .flatMapLatest { (q, d) -> repo.searchSessions(q, d.fromTs, d.toTs) }
            .combine(timeFilter) { list, tf -> list.filter { matchesTimeFilter(it.latest.timestamp, tf) } }
            .map<List<SessionSummary>, List<SessionSummary>?> { it }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val deleted: StateFlow<List<DeletedTextEntity>?> =
        combine(debouncedQuery, dateRange) { q, d -> q to d }
            .flatMapLatest { (q, d) -> repo.searchDeletedVault(q, d.fromTs, d.toTs) }
            .combine(timeFilter) { list, tf -> list.filter { matchesTimeFilter(it.timestamp, tf) } }
            .map<List<DeletedTextEntity>, List<DeletedTextEntity>?> { it }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val clipboard: StateFlow<List<ClipboardItemEntity>?> =
        combine(debouncedQuery, clipboardFilter) { q, t -> q to t }
            .flatMapLatest { (q, t) -> repo.searchClipboard(q, t) }
            .map<List<ClipboardItemEntity>, List<ClipboardItemEntity>?> { it }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val historyCount: StateFlow<Int> =
        repo.observeSessionCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val deletedCount: StateFlow<Int> =
        repo.observeDeletedCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val clipboardCount: StateFlow<Int> =
        repo.observeClipboardCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    init {
        // Expired RECENT clips (older than 48h) are pruned whenever the companion app opens too.
        viewModelScope.launch { repo.pruneOldRecentClips() }
    }

    // ── selection ──
    fun toggleSelection(key: String) = selection.update { if (key in it) it - key else it + key }
    fun selectAll(keys: Collection<String>) { selection.value = keys.toSet() }
    fun clearSelection() { selection.value = emptySet() }

    // ── filters ──
    fun setSearch(text: String) { searchQuery.value = text }
    fun setDateRange(fromTs: Long?, toTs: Long?) { dateRange.value = DateRangeFilter(fromTs, toTs) }
    fun clearDateRange() { dateRange.value = DateRangeFilter() }
    fun setTimeFilter(filter: TimeFilter) { timeFilter.value = filter }
    fun setClipboardFilter(tier: ClipboardTier?) { clipboardFilter.value = tier }
    fun resetFilters() {
        dateRange.value = DateRangeFilter()
        timeFilter.value = TimeFilter()
    }

    // ── history ──
    fun sessionTimeline(sessionId: String): Flow<List<TypingHistoryEntity>> =
        repo.observeSessionTimeline(sessionId)

    /** Deletes whole sessions. Returns an action that puts every snapshot back (for Undo). */
    suspend fun deleteSessions(sessionIds: List<String>): suspend () -> Unit {
        val snapshots = repo.getSnapshotsForSessions(sessionIds)
        repo.deleteSessions(sessionIds)
        return { repo.restoreTypingEntries(snapshots) }
    }

    /** Deletes a single snapshot (one point on the rewind slider). */
    suspend fun deleteSnapshot(entry: TypingHistoryEntity): suspend () -> Unit {
        repo.deleteHistoryItem(entry.id)
        return { repo.restoreTypingEntries(listOf(entry)) }
    }

    fun textsForSessions(sessionIds: Set<String>): List<String> =
        sessions.value.orEmpty().filter { it.latest.sessionId in sessionIds }.map { it.latest.text }

    suspend fun clearHistory(): suspend () -> Unit {
        val all = repo.getAllTypingSnapshots()
        repo.clearTypingHistory()
        return { repo.restoreTypingEntries(all) }
    }

    // ── deleted vault ──
    suspend fun deleteVaultItems(ids: List<Long>): suspend () -> Unit {
        val rows = repo.getDeletedByIds(ids)
        repo.deleteVaultItems(ids)
        return { repo.restoreVaultItems(rows) }
    }

    suspend fun clearDeletedVault(): suspend () -> Unit {
        val rows = repo.getAllDeleted()
        repo.clearDeletedVault()
        return { repo.restoreVaultItems(rows) }
    }

    // ── clipboard ──
    suspend fun deleteClips(ids: List<Long>): suspend () -> Unit {
        val rows = repo.getClipboardByIds(ids)
        repo.deleteClipboardItems(ids)
        return { repo.restoreClipboardItems(rows) }
    }

    suspend fun clearRecentClips(): suspend () -> Unit {
        val rows = repo.getRecentClips()
        repo.clearRecentClipboard()
        return { repo.restoreClipboardItems(rows) }
    }

    fun setClipTier(id: Long, tier: ClipboardTier) {
        viewModelScope.launch { repo.setClipboardTier(id, tier) }
    }
}
