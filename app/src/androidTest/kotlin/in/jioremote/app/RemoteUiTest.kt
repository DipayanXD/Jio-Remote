package `in`.jioremote.app

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File

class RemoteUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val stbHost get() = InstrumentationRegistry.getArguments().getString("stbHost") ?: "10.0.0.10"

    private fun waitText(text: String) = compose.waitUntil(40000) {
        compose.onAllNodesWithText(text, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitEnabled(description: String) = compose.waitUntil(10000) {
        compose.onNodeWithContentDescription(description).isEnabled()
    }

    private fun screenshot(name: String) {
        compose.waitForIdle()
        Thread.sleep(600) // let bottom-sheet window fades finish before capture
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        File(context.getExternalFilesDir(null), "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun theme(name: String) {
        compose.onNodeWithContentDescription("Connection settings").performClick()
        compose.onNodeWithText(name).performClick()
        compose.onNodeWithText("Done").performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun layout(name: String) {
        compose.onNodeWithText(name).performClick()
        compose.waitForIdle()
    }

    private fun key(label: String, command: String) {
        compose.onNodeWithContentDescription(label).performClick()
        Thread.sleep(350) // real transport completion is covered by DeviceSmokeTest
        compose.onNodeWithText("$command sent").assertDoesNotExist()
        compose.onNodeWithText("Connected").assertExists()
        waitEnabled(label)
    }

    private fun gesture(label: String, command: String, block: TouchInjectionScope.() -> Unit) {
        compose.onNodeWithContentDescription(label).performTouchInput(block)
        Thread.sleep(350) // real transport completion is covered by DeviceSmokeTest
        compose.onNodeWithText("$command sent").assertDoesNotExist()
        compose.onNodeWithText("Connected").assertExists()
        waitEnabled(label)
    }

    @Test fun remoteAndDiagnosticsAreAccessible() {
        waitText("Connect to STB")
        layout("Clickpad")
        listOf(
            "Up", "Down", "Left", "Right", "OK", "Back", "Home", "Play / Pause",
            "Apps", "Volume up", "Volume down", "Power",
        ).forEach { description ->
            compose.onNodeWithContentDescription(description).assertExists().assertIsNotEnabled()
        }

        layout("Touchpad")
        compose.onNodeWithContentDescription("Touch surface").assertExists().assertIsNotEnabled()
        compose.onNodeWithContentDescription("Previous").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Next").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Seek back 15 seconds (unsupported)").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Seek forward 15 seconds (unsupported)").assertIsNotEnabled()

        compose.onNodeWithContentDescription("Connected device selector").performClick()
        waitText("Your devices")
        waitText("SAVED")
        compose.onNodeWithText("10.0.0.10:5555").assertExists()
        compose.onNodeWithText("Scan Again").assertExists()
        compose.onNodeWithContentDescription("Active device").assertDoesNotExist()
        compose.onNodeWithText("Connect by IP address").performScrollTo().performClick()
        waitText("Connection diagnostics")
        compose.onNodeWithText("STB IP address").assertExists()
        compose.onNodeWithText("ADB port").assertExists()
        compose.onNodeWithText("Check TCP").assertExists()
        compose.onNodeWithText("Dark").assertExists()
        compose.onNodeWithText("Light").assertExists()
        compose.onNodeWithText("Done").performScrollTo().performClick()
        layout("Clickpad")
    }

    @Test fun themeAndLayoutSurviveActivityRecreation() {
        waitText("Connect to STB")
        layout("Touchpad")
        waitText("VOLUME")
        theme("Light")
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        compose.waitUntil(40000) {
            compose.onAllNodesWithContentDescription("Touch surface").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Connection settings").performClick()
        compose.onNodeWithText("Light").assertIsSelected()
        compose.onNodeWithText("Done").performScrollTo().performClick()
        theme("Dark")
        layout("Clickpad")
    }

    @Test fun modesKeepTheSameControlAndChromePositions() {
        waitText("Connect to STB")
        theme("Light")
        layout("Clickpad")
        val tags = listOf("control-surface", "secondary-controls", "mode-switch")
        val before = tags.associateWith { compose.onNodeWithTag(it).getUnclippedBoundsInRoot() }
        val settings = compose.onNodeWithContentDescription("Connection settings").getUnclippedBoundsInRoot()
        Log.i("JioRemoteTest", "Shared layout bounds: $before")
        repeat(3) {
            layout("Touchpad")
            tags.forEach { tag -> assertEquals(tag, before[tag], compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()) }
            compose.onNodeWithText("Touchpad").assertIsSelected()
            compose.onNodeWithContentDescription("Seek back 15 seconds (unsupported)").assertIsNotEnabled()
            assertEquals(settings, compose.onNodeWithContentDescription("Connection settings").getUnclippedBoundsInRoot())
            layout("Clickpad")
            tags.forEach { tag -> assertEquals(tag, before[tag], compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()) }
            compose.onNodeWithText("Clickpad").assertIsSelected()
        }
    }

    @Test fun capturePolishComparison() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("polishCapture") == "true")
        waitText("Connect to STB")
        theme("Light")
        layout("Clickpad")
        compose.onNodeWithContentDescription("Connection settings").performClick()
        compose.onNodeWithText("STB IP address").performTextReplacement(args.getString("stbHost") ?: "10.0.0.10")
        compose.onNodeWithText("Done").performScrollTo().performClick()
        compose.onNodeWithText("Connect to STB").performClick()
        waitText("Connected")
        waitEnabled("Power")
        val prefix = args.getString("capturePrefix") ?: "polish-after"
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val launcher = context.packageManager.getApplicationIcon(context.packageName)
        val icon = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        launcher.setBounds(0, 0, 256, 256)
        launcher.draw(android.graphics.Canvas(icon))
        File(context.getExternalFilesDir(null), "$prefix-launcher.png").outputStream().use {
            icon.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        screenshot("$prefix-clickpad-light")
        layout("Touchpad")
        screenshot("$prefix-touchpad-light")
        compose.onNodeWithContentDescription("Apps").performClick()
        compose.waitUntil(40000) { compose.onNodeWithContentDescription("Refresh apps").isEnabled() }
        screenshot("$prefix-apps-light")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Flow Launcher"))
        compose.onNodeWithContentDescription("Open Flow Launcher").performClick()
        waitText("Opened Flow Launcher")
        compose.onNodeWithContentDescription("Connected device selector").performClick()
        compose.onNodeWithContentDescription("Active device").assertExists()
        screenshot("$prefix-devices-light")
    }

    @Test fun realStbThroughBothLayouts() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("realUi") == "true")
        waitText("Connect to STB")
        compose.onNodeWithContentDescription("Connection settings").performClick()
        compose.onNodeWithText("STB IP address").performTextReplacement(stbHost)
        compose.onNodeWithText("Done").performScrollTo().performClick()
        theme("Dark")
        layout("Clickpad")
        compose.onNodeWithText("Connect to STB").performClick()
        waitText("Connected")
        waitEnabled("Power")

        listOf(
            "Home" to "HOME", "Up" to "UP", "Down" to "DOWN", "Left" to "LEFT",
            "Right" to "RIGHT", "OK" to "SELECT", "Back" to "BACK", "Home" to "HOME",
            "Volume up" to "VOLUME UP", "Volume down" to "VOLUME DOWN",
            "Play / Pause" to "PLAY PAUSE",
        ).forEach { (label, command) -> key(label, command) }
        screenshot("polish-clickpad-dark")

        compose.onNodeWithContentDescription("Power").performClick()
        compose.onNodeWithText("Toggle STB power?").assertExists()
        compose.onNodeWithText("Toggle power").assertIsEnabled()
        compose.onNodeWithText("Cancel").performClick()

        compose.onNodeWithContentDescription("Connected device selector").performClick()
        compose.onNodeWithContentDescription("Active device").assertExists()
        compose.waitUntil(40000) { compose.onNodeWithText("Scan Again").isEnabled() }
        screenshot("polish-devices-dark")
        compose.onNodeWithText("$stbHost:5555").performScrollTo().performClick()
        waitText("Connected")
        waitEnabled("Power")

        // Returning to the app must run a real session health check, not keep a stale green state.
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitText("Connected")
        waitEnabled("Power")
        Log.i("JioRemoteTest", "resume health check: still Connected after ON_STOP/ON_RESUME")

        layout("Touchpad")
        val surface = "Touch surface"
        gesture(surface, "LEFT") { swipeLeft() }
        gesture(surface, "RIGHT") { swipeRight() }
        gesture(surface, "UP") { swipeUp() }
        gesture(surface, "DOWN") { swipeDown() }
        gesture(surface, "SELECT") { click() }
        key("Previous", "MEDIA PREVIOUS")
        key("Next", "MEDIA NEXT")
        key("Back", "BACK")
        key("Home", "HOME")
        screenshot("polish-touchpad-dark")

        compose.onNodeWithContentDescription("Apps").performClick()
        compose.waitUntil(40000) { compose.onNodeWithContentDescription("Refresh apps").isEnabled() }
        compose.onNodeWithContentDescription("Keyboard unavailable").assertIsNotEnabled()
        screenshot("polish-apps-dark")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Flow Launcher"))
        compose.onNodeWithContentDescription("Open Flow Launcher").performClick()
        waitText("Opened Flow Launcher")
        compose.waitUntil(15000) { compose.onAllNodesWithText("Opened Flow Launcher").fetchSemanticsNodes().isEmpty() }

        theme("Light")
        screenshot("polish-touchpad-light")
        layout("Clickpad")
        screenshot("polish-clickpad-light")
        theme("Dark")

        compose.onNodeWithContentDescription("Connection settings").performClick()
        compose.onNodeWithText("Disconnect").performScrollTo().performClick()
        compose.onNodeWithText("Done").performScrollTo().performClick()
        waitText("Not connected")
    }
}

private fun SemanticsNodeInteraction.isEnabled(): Boolean = runCatching { assertIsEnabled(); true }.getOrDefault(false)
