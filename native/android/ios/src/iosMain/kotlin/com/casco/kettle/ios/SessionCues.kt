package com.casco.kettle.ios

import com.casco.kettle.domain.RunnerCue
import com.casco.kettle.shell.runner.CueSounds
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionMixWithOthers
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSessionInterruptionTypeEnded
import platform.AVFAudio.AVAudioSessionInterruptionTypeKey
import platform.AVFAudio.AVAudioSessionMediaServicesWereResetNotification
import platform.AVFAudio.setActive
import platform.Foundation.NSBundle
import platform.Foundation.NSNotification
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import kotlin.experimental.ExperimentalNativeApi

/** A session's sounds, and what they need of its host. */
internal interface HostedSounds : CueSounds {
    /** Ready before the count-in, so its first tick isn't lost to a sound still loading. */
    fun load()

    /** Takes the speaker again: the app is back on the screen. */
    fun activate()

    /** Before each cue, and its time counts against the cue: takes the speaker again if something else had it. */
    fun ready()
}

/**
 * [cues] on [loop], a queue of their own: iOS can take fifteen seconds to say the speaker won't start, and the
 * session's clock mustn't wait for that. A cue that did wait is skipped: a late tick is wrong.
 */
internal class CuesApart(
    private val cues: HostedSounds,
    private val loop: QueueLoop,
    private val monotonicMs: () -> Long,
) : HostedSounds {
    override fun load() {
        loop.post(cues::load)
        loop.settle()
    }

    override fun activate() = loop.post(cues::activate)

    override fun ready() = loop.post(cues::ready)

    override fun on(): Boolean = cues.on()

    override fun play(cue: RunnerCue) {
        val due = monotonicMs()
        val late = { monotonicMs() - due > LATE_MS }
        loop.post {
            // Before asking for the speaker too, or a backlog would each wait on it in turn.
            if (!late()) cues.ready()
            if (late()) logCue(cue, "late") else cues.play(cue)
        }
    }
}

/** Past this a tick is heard as belonging to no second. */
private const val LATE_MS = 250L

/**
 * The session's three sounds, the repo's `assets/sounds/`, as Android's `RunnerCues` plays them: over whatever
 * else is playing, which goes on as it was, and with the ringer on silent. With the phone in a call, or whatever
 * else iOS gives the speaker to, a cue is skipped, not queued: a late tick is wrong.
 *
 * In a debug build each cue logs whether it played or was skipped and why, which `scripts/ios-session-check.sh`
 * reads the cadence from.
 *
 * Only called from [loop], which isn't the runner's ([CuesApart]).
 */
@OptIn(ExperimentalForeignApi::class)
internal class SessionCues(
    private val loop: QueueLoop,
    private val soundsOn: () -> Boolean,
) : HostedSounds {
    private val session = AVAudioSession.sharedInstance()
    private var players = emptyMap<RunnerCue, AVAudioPlayer>()

    /** Whether iOS has given the speaker to someone else. */
    private var interrupted = false

    init {
        listen(AVAudioSessionInterruptionNotification) {
            val type = it?.userInfo?.get(AVAudioSessionInterruptionTypeKey) as? NSNumber
            interrupted = type?.unsignedLongValue != AVAudioSessionInterruptionTypeEnded
        }
        // iOS's audio crashed and came back, and every player made before is dead.
        listen(AVAudioSessionMediaServicesWereResetNotification) {
            if (players.isNotEmpty()) load()
        }
    }

    override fun load() {
        activate()
        players = RunnerCue.entries.mapNotNull { cue -> player(cue)?.let { cue to it } }.toMap()
    }

    /**
     * For every return too: leaving counts as an interruption and iOS never says it ended, which would skip every
     * cue after it (#399). Never given back: that would cut off a finish's last sound, and iOS takes it as the app
     * leaves.
     */
    override fun activate() {
        session.setCategory(AVAudioSessionCategoryPlayback, AVAudioSessionCategoryOptionMixWithOthers, error = null)
        interrupted = !session.setActive(true, error = null)
    }

    override fun on(): Boolean = soundsOn()

    /** Asked at each cue, in case nobody said the interruption ended. iOS refuses while a call holds it. */
    override fun ready() {
        if (interrupted) activate()
    }

    override fun play(cue: RunnerCue) {
        val player = players[cue]
        val skipped =
            when {
                player == null -> "not loaded"

                interrupted -> "interrupted"

                // Taken without a word, it seems: the next cue asks for the speaker first.
                !player.sound() -> "refused".also { interrupted = true }

                else -> null
            }
        logCue(cue, skipped)
    }

    /** Null for one that won't open, which throws here: the rest are heard without it. */
    private fun player(cue: RunnerCue): AVAudioPlayer? {
        val url = NSURL.fileURLWithPath("${NSBundle.mainBundle.resourcePath}/sounds/${fileOf(cue)}")
        val player = runCatching { AVAudioPlayer(contentsOfURL = url, error = null) }.getOrNull()
        if (player?.prepareToPlay() != true) SystemLog.warn("Couldn't load the ${cue.name} cue; it will be silent")
        return player
    }

    private fun listen(
        name: String?,
        heard: (NSNotification?) -> Unit,
    ) {
        NSNotificationCenter.defaultCenter.addObserverForName(name, `object` = null, queue = null) {
            loop.post { heard(it) }
        }
    }
}

/** From its start, though the last one is still sounding. */
private fun AVAudioPlayer.sound(): Boolean {
    currentTime = 0.0
    return play()
}

/** Said of each cue in a debug build only, so a release session doesn't log a line a second. */
@OptIn(ExperimentalNativeApi::class)
internal fun logCue(
    cue: RunnerCue,
    skipped: String?,
) {
    if (!Platform.isDebugBinary) return
    SystemLog.log(if (skipped == null) "Cue played ${cue.name}" else "Cue skipped ${cue.name}: $skipped")
}

private fun fileOf(cue: RunnerCue): String =
    when (cue) {
        RunnerCue.TICK -> "tick.wav"
        RunnerCue.EXERCISE_CHANGE -> "exercise-change.wav"
        RunnerCue.MILESTONE -> "milestone.wav"
    }
