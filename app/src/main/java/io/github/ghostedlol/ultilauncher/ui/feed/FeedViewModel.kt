package io.github.ghostedlol.ultilauncher.ui.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.ghostedlol.ultilauncher.data.feed.FeedRepository
import io.github.ghostedlol.ultilauncher.data.feed.FeedSource
import io.github.ghostedlol.ultilauncher.data.feed.FeedState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FeedViewModel @Inject constructor(private val repository: FeedRepository) : ViewModel() {
    val state: StateFlow<FeedState> = repository.state
    val sources: StateFlow<List<FeedSource>?> = repository.sources

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    fun refresh(force: Boolean = false) {
        viewModelScope.launch { repository.refresh(force) }
    }

    fun add(input: String, done: () -> Unit) {
        viewModelScope.launch {
            val problem = repository.add(input)
            if (problem != null) _messages.tryEmit(problem) else done()
        }
    }

    fun remove(source: FeedSource) {
        viewModelScope.launch { repository.remove(source) }
    }
}

/** "now", "5m", "3h", "2d", "4w" since [millis]; empty for unknown dates. */
fun ageLabel(millis: Long, now: Long = System.currentTimeMillis()): String {
    if (millis <= 0L) return ""
    val minutes = (now - millis).coerceAtLeast(0) / 60_000
    return when {
        minutes < 1 -> "now"
        minutes < 60 -> "${minutes}m"
        minutes < 60 * 24 -> "${minutes / 60}h"
        minutes < 60 * 24 * 14 -> "${minutes / (60 * 24)}d"
        else -> "${minutes / (60 * 24 * 7)}w"
    }
}
