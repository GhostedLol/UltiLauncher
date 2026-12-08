package io.github.ghostedlol.ultilauncher.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.ghostedlol.ultilauncher.data.apps.AppCategory
import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import io.github.ghostedlol.ultilauncher.data.apps.AppRepository
import io.github.ghostedlol.ultilauncher.data.apps.groupByCategory
import io.github.ghostedlol.ultilauncher.data.favourites.FavouritesRepository
import io.github.ghostedlol.ultilauncher.system.Opener
import io.github.ghostedlol.ultilauncher.time.TimeTicks
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    timeTicks: TimeTicks,
    private val appRepository: AppRepository,
    private val favouritesRepository: FavouritesRepository,
    val opener: Opener,
) : ViewModel() {

    /** Null until the first reading arrives (immediately on subscribe). */
    val header: StateFlow<HeaderState?> = timeTicks.readings()
        .map { HeaderState.from(it.now, it.is24Hour, Locale.getDefault()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Null while apps load. */
    val drawer: StateFlow<List<Pair<AppCategory, List<AppEntry>>>?> = appRepository.apps
        .map { apps -> apps?.let(::groupByCategory) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val allApps: StateFlow<List<AppEntry>?> = appRepository.apps

    /** Null while loading; uninstalled favourites drop out. */
    val favourites: StateFlow<List<AppEntry>?> = combine(
        appRepository.apps.filterNotNull(),
        favouritesRepository.keys,
    ) { apps, keys ->
        keys?.mapNotNull { key -> apps.firstOrNull { it.key == key } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    private val _homePresses = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Fires when Home is pressed while the launcher is already showing. */
    val homePresses: SharedFlow<Unit> = _homePresses

    init {
        viewModelScope.launch { seedFavourites() }
    }

    /** First run: phone, messages, browser, camera and Photos, whichever are installed. */
    private suspend fun seedFavourites() {
        if (favouritesRepository.keys.first() != null) return
        val apps = appRepository.apps.filterNotNull().first()
        val keys = favouritesRepository.defaultPackages().mapNotNull { pkg ->
            apps.filter { it.packageName == pkg }.minByOrNull { it.userSerial }?.key
        }
        favouritesRepository.set(keys)
    }

    fun onHomePressed() {
        _homePresses.tryEmit(Unit)
    }

    fun launch(entry: AppEntry) = appRepository.launch(entry)

    fun openAppInfo(entry: AppEntry) = appRepository.openAppInfo(entry)

    fun uninstall(entry: AppEntry) = appRepository.uninstall(entry)

    fun addFavourite(entry: AppEntry) {
        viewModelScope.launch {
            val added = favouritesRepository.add(entry.key)
            _messages.tryEmit(
                if (added) "Added ${entry.label} to favourites" else "Favourites are full. Remove one first.",
            )
        }
    }

    fun removeFavourite(entry: AppEntry) {
        viewModelScope.launch { favouritesRepository.remove(entry.key) }
    }
}
