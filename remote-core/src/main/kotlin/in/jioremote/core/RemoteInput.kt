package `in`.jioremote.core

import kotlin.math.abs

/** One completed gesture = one key. Small jitter is a tap; canceled gestures never call this. */
object RemoteInput {
    fun gesture(dx: Float, dy: Float, threshold: Float): RemoteCommand {
        require(threshold > 0)
        return when {
            maxOf(abs(dx), abs(dy)) < threshold -> RemoteCommand.SELECT
            abs(dx) > abs(dy) -> if (dx > 0) RemoteCommand.RIGHT else RemoteCommand.LEFT
            else -> if (dy > 0) RemoteCommand.DOWN else RemoteCommand.UP
        }
    }
}

data class TvApp(val component: String) {
    init { require(COMPONENT.matches(component)) { "Invalid Android activity component" } }
    val packageName get() = component.substringBefore('/')
    val name get() = DISPLAY_NAMES[packageName] ?: prettyName(packageName)

    companion object {
        private val COMPONENT = Regex("[A-Za-z][A-Za-z0-9_.$]*/[A-Za-z0-9_.$]+")

        /**
         * Some JioOS components advertise a leanback entry point but are launchers for
         * settings, authentication or partner plumbing. They are not useful as an app tile.
         */
        private val HIDDEN_PACKAGES = setOf(
            "com.android.tv.settings",
            "com.jio.dialserver",
            "com.jio.controlcentre",
            "com.media.jio.sso.stb",
            "com.netflix.partnertoken",
            "com.nuvio.tv.test",
            "com.viewlift.hoichoi",
        )

        private val DISPLAY_NAMES = mapOf(
            "com.google.android.youtube.tv" to "YouTube",
            "com.netflix.ninja" to "Netflix",
            "com.nuvio.tv" to "Nuvio",
            "com.nuvioreshaped.tv" to "Nuvio Reshaped",
            "com.gfs.flow" to "Flow Launcher",
            "com.amazon.amazonvideo.livingroom" to "Prime Video",
            "com.disney.disneyplus" to "Disney+",
            "com.hotstar.android.tv" to "Hotstar",
            "in.startv.hotstar" to "JioHotstar",
            "com.spotify.tv.android" to "Spotify",
            "com.zee5.aosp" to "ZEE5",
            "com.stremio.one" to "Stremio",
            "com.hoichoi.mitv" to "Hoichoi",
            "com.aurora.store" to "Aurora Store",
            "nextapp.fx" to "FX Explorer",
            "com.hamondev.shevery" to "Shizuku",
            "com.yablio.sendfilestotv" to "Send Files to TV",
            "io.freemytv" to "FreeMyTV",
            "io.oxygentv.launcher" to "Oxygen TV",
            "io.github.abhishekkaisar.glassos.personal" to "GlassOS Personal",
            "com.music.bitchord.tv" to "Bitchord",
            "com.inn.nvengineer" to "NV Engineer",
            "com.jio.yt" to "Jio YouTube",
            "com.jio.web" to "Jio Web",
            "com.jio.stb.catv" to "Jio CATV",
            "com.jio.media.jiotvplus" to "JioTV+",
            "com.jio.media.livetv" to "Jio Live TV",
            "com.jio.myjiotv" to "JioTV",
        )

        fun parse(output: String): List<TvApp> = output.lineSequence().map(String::trim)
            .filter(COMPONENT::matches)
            .map(::TvApp)
            .filterNot { it.packageName in HIDDEN_PACKAGES }
            .distinct()
            .sortedBy { it.name.lowercase() }
            .toList()

        private fun prettyName(packageName: String): String =
            packageName.substringAfterLast('.')
                .replace('_', ' ')
                .replace('-', ' ')
                .replaceFirstChar { it.uppercase() }
    }
}
