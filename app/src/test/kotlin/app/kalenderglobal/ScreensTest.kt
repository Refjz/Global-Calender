package app.kalenderglobal

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.kalenderglobal.data.CalendarEngine
import app.kalenderglobal.data.L
import app.kalenderglobal.data.LocalEvent
import app.kalenderglobal.ui.leave.LeavePlannerScreen
import app.kalenderglobal.ui.month.MonthScreen
import app.kalenderglobal.ui.onboarding.OnboardingScreen
import app.kalenderglobal.ui.ramadan.RamadanScreen
import app.kalenderglobal.ui.settings.SettingsScreen
import app.kalenderglobal.ui.theme.KalenderTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** Opens the screens for real (Robolectric) and leaves a picture of each in build/screens. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "+in-rID")
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app get() = RuntimeEnvironment.getApplication() as KalenderApp

    @Before fun setUp() {
        app.settings.update {
            it.copy(
                onboarded = true, primaryCountry = "ID", extraCountries = listOf("DE"), ramadanCity = "id-jakarta",
                modules = setOf("ID:public_holidays", "ID:collective_leave", "ID:ramadan", "ID:hijri", "DE:public_holidays", "DE:@BY"),
            )
        }
    }

    private fun show(content: @Composable (CalendarEngine) -> Unit) = rule.setContent {
        val s by app.settings.state.collectAsState()
        KalenderTheme { content(CalendarEngine(app.packs.packs.value, s, app.packs.pack("XX"))) }
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bmp)) }
        val dir = File("build/screens").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun leavePlannerSuggestsAndSaves() {
        // The screen opens on this year, or next year from November; skip when the pack has no dates for it yet.
        val today = java.time.LocalDate.now()
        assumeTrue((if (today.monthValue >= 11) today.year + 1 else today.year) in app.packs.pack("ID").verifiedYears)
        show { LeavePlannerScreen(app, it) {} }
        shot("leave-several")
        rule.onNodeWithText(L.t("Satu libur panjang", "One long break")).performClick()
        shot("leave-single")
        rule.onAllNodesWithText(L.t("Simpan ke kalender", "Save to calendar")).onFirst().performClick()
        val saved = app.events.events.value.single()
        assertTrue(saved.extraDays >= 1)
    }

    @Test fun ramadanSwitches() {
        show { RamadanScreen(app, it) {} }
        rule.onNodeWithText(L.t("Notifikasi sahur", "Sahur notification")).assertIsDisplayed()
        rule.runOnIdle { app.settings.update { it.copy(sahurNotify = true, bukaNotify = true) } }
        rule.onNodeWithText(L.t("60 menit", "60 min")).performClick()
        assertEquals(60, app.settings.state.value.sahurMinutes)
        shot("ramadan")
    }

    @Test fun settingsShowsAutomaticBackup() {
        show { SettingsScreen(app, it, onRunSetup = {}) {} }
        rule.onNodeWithText(L.t("Backup otomatis ke Google Drive", "Automatic backup to Google Drive")).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(L.t("Aktifkan", "Turn on")).performScrollTo()
        shot("settings-backup")
    }

    @Test fun runningSetupAgainKeepsChoices() {
        val before = app.settings.state.value
        var done = false
        rule.setContent { KalenderTheme { OnboardingScreen(app, onDone = { done = true }, onCancel = {}) } }
        shot("setup-again")
        rule.onNodeWithText(L.next).performScrollTo().performClick()
        rule.onNodeWithText(L.next).performScrollTo().performClick()
        rule.onNodeWithText(L.skip).performScrollTo().performClick()
        assertTrue(done)
        assertEquals(before, app.settings.state.value)
    }

    @Test fun monthShowsMultiDayEventOnItsDays() {
        val today = java.time.LocalDate.now()
        app.events.add(LocalEvent(title = "Mudik", date = today.minusDays(1).toString(), endDate = today.plusDays(1).toString()))
        show { MonthScreen(app, it, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
        rule.onNodeWithText("Mudik").assertIsDisplayed()
        shot("month")
    }
}
