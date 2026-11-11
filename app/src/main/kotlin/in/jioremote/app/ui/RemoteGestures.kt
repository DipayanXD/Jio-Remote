package `in`.jioremote.app.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import `in`.jioremote.core.RemoteCommand
import `in`.jioremote.core.RemoteInput

/**
 * Single input adapter for the remote. UI components never talk to the backend or the
 * haptic engine directly; they feed press/gesture intent through this controller.
 */
@Stable
class RemoteInputController internal constructor(
    val enabled: Boolean,
    private val haptics: HapticFeedback,
    private val send: (RemoteCommand) -> Unit,
) {
    fun key(command: RemoteCommand) {
        if (!enabled) return
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        send(command)
    }
}

@Composable
fun rememberRemoteInput(enabled: Boolean, send: (RemoteCommand) -> Unit): RemoteInputController {
    val haptics = LocalHapticFeedback.current
    val currentSend by rememberUpdatedState(send)
    return remember(enabled, haptics) {
        RemoteInputController(enabled, haptics) { currentSend(it) }
    }
}

/**
 * Gesture surface adapter. Kept separate from the visual touchpad so that changing the
 * gesture model never requires touching the UI composables. A completed tap/swipe is one
 * key; multi-touch and canceled gestures deliberately send nothing.
 */
fun Modifier.remoteGestures(input: RemoteInputController): Modifier = semantics {
    role = Role.Button
    if (!input.enabled) disabled()
    onClick("Select") {
        if (input.enabled) input.key(RemoteCommand.SELECT)
        input.enabled
    }
    customActions = DIRECTIONS.map { (label, command) ->
        CustomAccessibilityAction(label) {
            if (input.enabled) input.key(command)
            input.enabled
        }
    }
}.pointerInput(input.enabled) {
    if (!input.enabled) return@pointerInput
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        down.consume()
        val start = down.position
        var end = start
        var canceled = false
        do {
            val event = awaitPointerEvent()
            if (event.changes.size != 1) canceled = true
            val change = event.changes.firstOrNull { it.id == down.id }
            if (change == null || change.isConsumed) {
                canceled = true
                break
            }
            end = change.position
            change.consume()
        } while (event.changes.any { it.pressed })
        if (!canceled) {
            input.key(RemoteInput.gesture(end.x - start.x, end.y - start.y, 28.dp.toPx()))
        }
    }
}

private val DIRECTIONS = listOf(
    "Up" to RemoteCommand.UP,
    "Down" to RemoteCommand.DOWN,
    "Left" to RemoteCommand.LEFT,
    "Right" to RemoteCommand.RIGHT,
)
