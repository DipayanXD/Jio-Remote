package `in`.jioremote.core

import org.junit.Test
import kotlin.test.*

class RemoteInputTest {
    @Test fun tapAndJitterSelect() {
        assertEquals(RemoteCommand.SELECT, RemoteInput.gesture(0f, 0f, 28f))
        assertEquals(RemoteCommand.SELECT, RemoteInput.gesture(12f, -9f, 28f))
    }
    @Test fun swipesUseDominantAxis() {
        assertEquals(RemoteCommand.UP, RemoteInput.gesture(10f, -100f, 28f))
        assertEquals(RemoteCommand.DOWN, RemoteInput.gesture(-10f, 100f, 28f))
        assertEquals(RemoteCommand.LEFT, RemoteInput.gesture(-100f, 15f, 28f))
        assertEquals(RemoteCommand.RIGHT, RemoteInput.gesture(100f, -15f, 28f))
        assertEquals(RemoteCommand.RIGHT, RemoteInput.gesture(28f, 0f, 28f))
    }
    @Test fun appParserRejectsShellTextAndDeduplicates() {
        val apps = TvApp.parse("2 activities found:\n priority=0\n com.nuvio.tv/.Main\n com.nuvio.tv/.Main\n bad;reboot/.Main\n")
        assertEquals(listOf(TvApp("com.nuvio.tv/.Main")), apps)
        assertEquals("Nuvio", apps.single().name)
        assertFailsWith<IllegalArgumentException> { TvApp("com.app/.Main';reboot") }
        assertFailsWith<IllegalArgumentException> { TvApp("com.app/.Main\nreboot") }
    }

    @Test fun appNamesAreReadableAndInternalComponentsFiltered() {
        assertEquals("Prime Video", TvApp("com.amazon.amazonvideo.livingroom/com.amazon.ignition.IgnitionActivity").name)
        assertEquals("JioTV+", TvApp("com.jio.media.jiotvplus/com.jio.media.stb.ondemand.patchwall.views.MainActivity").name)
        assertEquals("Oxygen TV", TvApp("io.oxygentv.launcher/.MainActivity").name)
        assertEquals("NV Engineer", TvApp("com.inn.nvengineer/.activity.HomeActivity").name)
        val parsed = TvApp.parse(
            "com.android.tv.settings/.MainSettings\n" +
                "com.jio.dialserver/.LauncherActivity\n" +
                "com.gfs.flow/.HomeActivity\n",
        )
        assertEquals(listOf(TvApp("com.gfs.flow/.HomeActivity")), parsed)
    }

    @Test fun commandKeyCodesAreUniqueAndStable() {
        assertEquals(
            RemoteCommand.entries.size,
            RemoteCommand.entries.map { it.keyCode }.distinct().size,
        )
        assertEquals(87, RemoteCommand.MEDIA_NEXT.keyCode)
        assertEquals(88, RemoteCommand.MEDIA_PREVIOUS.keyCode)
    }
}
