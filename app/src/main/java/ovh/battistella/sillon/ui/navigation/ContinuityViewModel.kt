package ovh.battistella.sillon.ui.navigation

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import ovh.battistella.sillon.playback.continuity.Continuity
import ovh.battistella.sillon.playback.continuity.ResumedNotice
import javax.inject.Inject

@HiltViewModel
class ContinuityViewModel @Inject constructor(
    private val continuity: Continuity,
) : ViewModel() {
    val notice: StateFlow<ResumedNotice?> = continuity.notice

    fun foreground() = continuity.foreground()

    fun undo() = continuity.cancel()

    fun dismiss() = continuity.dismiss()
}
