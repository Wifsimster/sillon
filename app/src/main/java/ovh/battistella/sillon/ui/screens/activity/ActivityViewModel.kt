package ovh.battistella.sillon.ui.screens.activity

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import ovh.battistella.sillon.R
import ovh.battistella.sillon.activity.ServerActivityWatch
import ovh.battistella.sillon.data.activity.ActivityState
import ovh.battistella.sillon.playback.mystery.Mystery
import ovh.battistella.sillon.playback.mystery.MysterySession
import javax.inject.Inject

internal fun ActivityState.hiding(mystery: Mystery?, label: String): ActivityState {
    if (this !is ActivityState.Live || mystery == null || mystery.revealed) return this
    val titles = mystery.tracks.map { it.track.title }.toSet()
    return ActivityState.Live(
        listens.map { if (it.mine && it.title in titles) it.copy(title = label, subtitle = null, artwork = null) else it },
    )
}

@HiltViewModel
class ActivityViewModel @Inject constructor(
    private val watch: ServerActivityWatch,
    mystery: MysterySession,
    @ApplicationContext context: Context,
) : ViewModel() {
    val state: StateFlow<ActivityState> =
        combine(watch.states, mystery.state) { state, hidden -> state.hiding(hidden, context.getString(R.string.mystery_title)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActivityState.Loading)

    val notify: StateFlow<Boolean> = watch.notify.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setNotify(value: Boolean) = watch.setNotify(value)
}

@HiltViewModel
class ActivityEntryViewModel @Inject constructor(
    private val watch: ServerActivityWatch,
) : ViewModel() {
    val allowed: StateFlow<Boolean> = watch.allowed

    val openRequested: StateFlow<Boolean> = watch.openRequested

    fun opened() = watch.opened()
}
