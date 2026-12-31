package com.casco.kettle.ios

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * What a drawn Back, × and the grabber go back with: the same dispatcher Compose's screen-edge swipe goes
 * through, so whichever handler composed last hears either.
 */
@Composable
internal fun rememberSystemBack(): () -> Unit {
    val dispatcher =
        checkNotNull(LocalNavigationEventDispatcherOwner.current) { "Compose's window has a back dispatcher" }
            .navigationEventDispatcher
    val drawn = remember(dispatcher) { DirectNavigationEventInput() }
    DisposableEffect(dispatcher, drawn) {
        dispatcher.addInput(drawn)
        onDispose { dispatcher.removeInput(drawn) }
    }
    return remember(drawn) { drawn::backCompleted }
}

/** A screen's own back (`LocalBackHandler`): that it happened, and whether a swipe made it. */
@Composable
internal fun ScreenBack(onBack: (swiped: Boolean) -> Unit) {
    val latest by rememberUpdatedState(onBack)
    val state = rememberNavigationEventState(NavigationEventInfo.None)
    // Only a swipe is ever in progress: a control's back and VoiceOver's escape are over at once.
    val swiping = remember { booleanArrayOf(false) }
    NavigationBackHandler(
        state,
        onBackCancelled = { swiping[0] = false },
        onBackCompleted = {
            val swiped = swiping[0]
            swiping[0] = false
            latest(swiped)
        },
    )
    LaunchedEffect(state) {
        snapshotFlow { state.transitionState }.collect {
            if (it is NavigationEventTransitionState.InProgress) swiping[0] = true
        }
    }
}

/** The screen-edge swipe as the back the shell follows (`LocalPredictiveBack`), or a tap's with nothing to follow. */
@Composable
internal fun EdgeBack(
    enabled: Boolean,
    onBack: suspend (progress: Flow<Float>) -> Unit,
) {
    val latest by rememberUpdatedState(onBack)
    val scope = rememberCoroutineScope()
    val state = rememberNavigationEventState(NavigationEventInfo.None)
    val swipe = remember(scope) { FollowedBack(scope) { latest(it) } }
    NavigationBackHandler(
        state,
        isBackEnabled = enabled,
        onBackCancelled = swipe::cancel,
        onBackCompleted = swipe::complete,
    )
    LaunchedEffect(state) {
        snapshotFlow { state.transitionState }.collect {
            if (it is NavigationEventTransitionState.InProgress) swipe.follow(it.latestEvent.progress)
        }
    }
}

/**
 * One swipe at a time, turned from Compose's callbacks into the flow [onBack] collects: it ends when the
 * swipe goes back, and [onBack] is cancelled when it doesn't.
 */
internal class FollowedBack(
    private val scope: CoroutineScope,
    private val onBack: suspend (progress: Flow<Float>) -> Unit,
) {
    private var progress: Channel<Float>? = null
    private var following: Job? = null

    fun follow(at: Float) {
        val open =
            progress ?: Channel<Float>(Channel.UNLIMITED).also {
                progress = it
                following = scope.launch { onBack(it.receiveAsFlow()) }
            }
        open.trySend(at.coerceIn(0f, 1f))
    }

    fun complete() {
        val open = progress
        progress = null
        // Its back is on its way: a later swipe's cancel mustn't reach it.
        following = null
        if (open == null) scope.launch { onBack(emptyFlow()) } else open.close()
    }

    fun cancel() {
        progress = null
        following?.cancel()
    }
}
