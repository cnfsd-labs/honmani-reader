package app.honmani.reader

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import app.honmani.reader.data.settings.Accent

/**
 * The icon the launcher shows, in the accent colour if the reader wants that. Each colour is an entry of its own in the
 * manifest (an alias of [HonmaniActivity]); switching means turning one on and the others off.
 */
object AppIcon {
    /**
     * A book, a manga or a review is on screen. Android closes the app's open screens when the entry they were started from
     * is switched off, so the icon waits until there is no place to lose.
     */
    @Volatile
    var somethingOpen = false

    /** The entry for [accent]; the purple one for those without an icon. */
    fun entryOf(accent: Accent): String = when (accent) {
        Accent.PURPLE, Accent.SYSTEM, Accent.CUSTOM -> DEFAULT
        else -> "app.honmani.reader.icon." + accent.name.lowercase().replaceFirstChar(Char::uppercase)
    }

    /** The accent Android takes from the wallpaper (ARGB); null before Android 12. */
    fun systemAccent(context: Context): Long? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getColor(android.R.color.system_accent1_500).toLong() and 0xFFFFFFFF
        } else {
            null
        }

    /** Shows the icon of [accent]; true if it was another one. Called when the app leaves the screen: a launcher redraws, and may move the icon. */
    fun show(context: Context, accent: Accent): Boolean {
        if (somethingOpen) return false
        val wanted = entryOf(accent)
        val packages = context.packageManager
        fun component(entry: String) = ComponentName(context.packageName, entry)
        fun isOn(entry: String) = when (packages.getComponentEnabledSetting(component(entry))) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> entry == DEFAULT
            else -> packages.getComponentEnabledSetting(component(entry)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }
        fun set(entry: String, on: Boolean) = packages.setComponentEnabledSetting(
            component(entry),
            if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
        val others = Accent.entries.map(::entryOf).distinct().filter { it != wanted && isOn(it) }
        if (isOn(wanted) && others.isEmpty()) return false
        // The new one first: without any entry the launcher would take the app for gone.
        set(wanted, on = true)
        others.forEach { set(it, on = false) }
        return true
    }

    private const val DEFAULT = "app.honmani.reader.MainActivity"
}
