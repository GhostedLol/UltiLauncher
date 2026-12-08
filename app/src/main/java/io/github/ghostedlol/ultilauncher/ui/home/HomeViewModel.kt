package io.github.ghostedlol.ultilauncher.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.ghostedlol.ultilauncher.time.TimeTicks
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(timeTicks: TimeTicks) : ViewModel() {

    /** Null until the first reading arrives (immediately on subscribe). */
    val header: StateFlow<HeaderState?> = timeTicks.readings()
        .map { HeaderState.from(it.now, it.is24Hour, Locale.getDefault()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
