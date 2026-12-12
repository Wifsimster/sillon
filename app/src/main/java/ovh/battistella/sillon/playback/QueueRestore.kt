package ovh.battistella.sillon.playback

object QueueRestore {
    fun wanted(queued: Int, grouped: Boolean, onSpeaker: Boolean): Boolean =
        queued == 0 && !grouped && !onSpeaker

    fun applies(restored: Int, queued: Int, grouped: Boolean, onSpeaker: Boolean): Boolean =
        restored > 0 && wanted(queued, grouped, onSpeaker)
}
