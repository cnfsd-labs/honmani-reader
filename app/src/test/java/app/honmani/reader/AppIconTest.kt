package app.honmani.reader

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import app.honmani.reader.data.settings.Accent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppIconTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun launcherEntries(): List<String> = context.packageManager
        .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName), 0)
        .map { it.activityInfo.name }

    @Test
    fun theLauncherShowsOneEntryInTheAccentsColour() {
        assertEquals(listOf("app.honmani.reader.MainActivity"), launcherEntries())
        assertFalse("nothing to change", AppIcon.show(context, Accent.PURPLE))
        for (accent in Accent.entries.filter { it.color != null } + Accent.PURPLE) {
            AppIcon.show(context, accent)
            assertEquals(accent.name, listOf(AppIcon.entryOf(accent)), launcherEntries())
        }
        AppIcon.somethingOpen = true
        assertFalse("would close the open book", AppIcon.show(context, Accent.RED))
        AppIcon.somethingOpen = false
        assertTrue(AppIcon.show(context, Accent.RED))
        assertFalse("once is enough", AppIcon.show(context, Accent.RED))
    }
}
