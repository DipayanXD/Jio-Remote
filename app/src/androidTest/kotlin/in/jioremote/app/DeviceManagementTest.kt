package `in`.jioremote.app

import android.util.Log
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import `in`.jioremote.app.data.ConnectionSettings
import `in`.jioremote.core.DeviceSource
import `in`.jioremote.core.Endpoint
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

/**
 * Hardware-only device management flow. It never forgets the real STB: a TEST-NET-1 placeholder
 * is saved and then removed through the UI, and a rename is reverted in a finally block.
 */
class DeviceManagementTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val arguments get() = InstrumentationRegistry.getArguments()

    private fun waitText(text: String) = compose.waitUntil(40000) {
        compose.onAllNodesWithText(text, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitGone(text: String) = compose.waitUntil(15000) {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()
    }

    /** Waits for the rename dialog's text field to leave the tree after a rename is submitted. */
    private fun waitRenameDialogClosed() = compose.waitUntil(15000) {
        compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty()
    }

    private fun waitRenameAction(name: String) = compose.waitUntil(40000) {
        compose.onAllNodesWithContentDescription("Rename $name").fetchSemanticsNodes().isNotEmpty()
    }

    @Test fun renameForgetSavedDeviceAndResumeHealthCheck() {
        assumeTrue(arguments.getString("realUi") == "true")
        val settings = ConnectionSettings(context)
        val stbHost = arguments.getString("stbHost")
        assumeTrue("Pass -e stbHost <ip> to run hardware device management test", !stbHost.isNullOrBlank())
        val original = runBlocking { settings.savedDevices().firstOrNull { it.endpoint.host == stbHost } }
        assumeTrue("A saved STB record is required", original != null)
        val saved = original!!
        val dummy = Endpoint("192.0.2.123", 5555)

        try {
            runBlocking { settings.saveEndpoint(dummy, "Test device", DeviceSource.MANUAL) }
            waitText("Connect to STB")
            compose.onNodeWithContentDescription("Connected device selector").performClick()
            waitText("Your devices")
            waitText("Test device")

            // Forget only the disposable placeholder; the real STB record is never removed.
            compose.onNodeWithContentDescription("Forget Test device").performScrollTo().performClick()
            compose.onNodeWithText("Forget Test device?").assertExists()
            compose.onNodeWithText("Forget").performClick()
            waitGone("Test device")
            Log.i("JioRemoteTest", "forget: placeholder removed through the Devices UI")

            // Rename, verify persistence in the sheet, then restore the original name.
            compose.onNode(hasContentDescription("Rename ${saved.name}") and hasAnyAncestor(hasText(saved.endpoint.toString()))).performScrollTo().performClick()
            compose.onNode(hasSetTextAction()).performTextReplacement("Jio Living Room")
            compose.onNodeWithText("Rename").performClick()
            waitRenameDialogClosed()
            waitRenameAction("Jio Living Room")
            Log.i("JioRemoteTest", "rename: ${saved.name} -> Jio Living Room")

            compose.onNodeWithContentDescription("Rename Jio Living Room").performClick()
            compose.onNode(hasSetTextAction()).performTextReplacement(saved.name)
            compose.onNodeWithText("Rename").performClick()
            waitRenameDialogClosed()
            waitRenameAction(saved.name)
            waitText(saved.name)
            Log.i("JioRemoteTest", "rename: Jio Living Room -> ${saved.name}")

            // Selecting a saved row closes the sheet and connects through the real ADB path.
            compose.onNodeWithText(saved.endpoint.toString()).performScrollTo().performClick()
            compose.waitUntil(10000) { compose.onNodeWithContentDescription("Power").isEnabled() }
            Log.i("JioRemoteTest", "saved-row connect: ${saved.endpoint}")

            // ON_RESUME performs a real shell health check; normal keys no longer show captions.
            compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
            compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            compose.waitUntil(10000) { compose.onNodeWithContentDescription("Power").isEnabled() }
            compose.onNodeWithContentDescription("Home").performClick()
            Thread.sleep(500)
            compose.onNodeWithText("HOME sent").assertDoesNotExist()
            compose.waitUntil(10000) { compose.onNodeWithContentDescription("Power").isEnabled() }
            Log.i("JioRemoteTest", "resume health check: still connected after Home and ON_STOP/ON_RESUME")
        } finally {
            runBlocking {
                settings.forgetDevice(dummy)
                settings.saveEndpoint(saved.endpoint, saved.name, saved.source)
                settings.renameDevice(saved.endpoint, saved.name)
            }
        }
    }
}

private fun SemanticsNodeInteraction.isEnabled(): Boolean = runCatching { assertIsEnabled(); true }.getOrDefault(false)
