package `in`.jioremote.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.Assume.assumeTrue
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.graphics.asAndroidBitmap
import android.graphics.Bitmap
import java.io.File

class RemoteUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun remoteAndDiagnosticsAreAccessible() {
        compose.onNodeWithText("Jio Remote").assertIsDisplayed()
        compose.onNodeWithContentDescription("Up").assertIsNotEnabled()
        compose.onNodeWithText("OK").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Connection settings").performClick()
        compose.onNodeWithText("Connection diagnostics").assertIsDisplayed()
        compose.onNodeWithText("STB IP address").assertExists()
        compose.onNodeWithText("ADB port").assertExists()
        compose.onNodeWithText("Check TCP").assertExists()
    }

    @Test fun realStbThroughRemoteButtons() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("realUi") == "true")
        compose.waitUntil(10000) {
            compose.onAllNodesWithText("Connect to STB").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Connect to STB").performClick()
        compose.waitUntil(40000) { compose.onAllNodesWithText("Connected").fetchSemanticsNodes().isNotEmpty() }
        val actions = listOf("Home" to "HOME", "Up" to "UP", "Down" to "DOWN", "Left" to "LEFT",
            "Right" to "RIGHT", "OK" to "SELECT", "Back" to "BACK", "Home" to "HOME")
        for ((label, command) in actions) {
            if (label == "OK") compose.onNodeWithText(label).performClick()
            else compose.onNodeWithContentDescription(label).performClick()
            compose.waitUntil(35000) {
                compose.onAllNodesWithText("$command sent").fetchSemanticsNodes().isNotEmpty()
            }
            Thread.sleep(700)
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "remote-connected.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithContentDescription("Connection settings").performClick()
        compose.onNodeWithText("Disconnect").performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Not connected").fetchSemanticsNodes().isNotEmpty() }
    }
}
