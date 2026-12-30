package app.kalenderglobal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import android.app.Activity
import app.kalenderglobal.ads.Ads
import app.kalenderglobal.core.pack.BundledPacks
import app.kalenderglobal.ui.shift.ShiftScreen
import app.kalenderglobal.ui.agenda.AgendaScreen
import app.kalenderglobal.ui.meeting.MeetingScreen
import java.time.LocalDate
import app.kalenderglobal.data.CalendarEngine
import app.kalenderglobal.ui.longweekend.LongWeekendScreen
import app.kalenderglobal.ui.prayer.PrayerScreen
import app.kalenderglobal.ui.year.YearScreen
import app.kalenderglobal.ui.month.MonthScreen
import app.kalenderglobal.ui.onboarding.OnboardingScreen
import app.kalenderglobal.ui.settings.SettingsScreen
import app.kalenderglobal.billing.Premium
import app.kalenderglobal.ui.theme.KalenderTheme
import app.kalenderglobal.ui.ramadan.RamadanScreen
import app.kalenderglobal.ui.shared.SharedScreen
import app.kalenderglobal.widget.Widgets

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as KalenderApp
        Ads.init(this)
        // While the app is open, shared calendars update every minute.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    app.syncShared()
                    delay(60_000)
                }
            }
        }
        val open = intent?.getStringExtra(EXTRA_OPEN)
        setContent {
            val st by app.settings.state.collectAsState()
            KalenderTheme(accent = st.themeAccent, mode = st.themeMode, premium = Premium.active) { Root(app, this, open) }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as KalenderApp).visible = true
    }

    override fun onStop() {
        super.onStop()
        (application as KalenderApp).visible = false
        Widgets.refreshAll(this)
    }

    companion object {
        /** Screen to open on launch, e.g. from a widget. */
        const val EXTRA_OPEN = "open"
        const val OPEN_LONG_WEEKENDS = "long_weekends"
        const val OPEN_PRAYER = "prayer"
    }
}

private enum class Screen { MONTH, SETTINGS, LONG_WEEKENDS, SHIFT, AGENDA, MEETING, RAMADAN, YEAR, PRAYER, SHARED }

@Composable
private fun Root(app: KalenderApp, activity: Activity, open: String?) {
    val settings by app.settings.state.collectAsState()
    val packs by app.packs.packs.collectAsState()
    val engine = remember(settings, packs) {
        CalendarEngine(packs, settings, app.packs.pack(BundledPacks.GENERIC))
    }
    // Newer holiday data from the server, at most every 12 hours.
    LaunchedEffect(settings.countries) { app.packs.refresh(settings.countries) }

    if (!settings.onboarded) {
        OnboardingScreen(app)
        return
    }
    var screen by rememberSaveable {
        mutableStateOf(
            when (open) {
                MainActivity.OPEN_LONG_WEEKENDS -> Screen.LONG_WEEKENDS
                MainActivity.OPEN_PRAYER -> Screen.PRAYER
                else -> Screen.MONTH
            },
        )
    }
    var jumpTo by remember { mutableStateOf<LocalDate?>(null) }
    fun backToMonth() {
        // Leaving a side screen is a natural pause for a full-screen ad (frequency-capped in Ads).
        if (screen != Screen.MONTH) Ads.maybeShowInterstitial(activity)
        screen = Screen.MONTH
    }
    BackHandler(enabled = screen != Screen.MONTH) { backToMonth() }
    when (screen) {
        Screen.MONTH -> MonthScreen(
            app = app,
            engine = engine,
            onOpenSettings = { screen = Screen.SETTINGS },
            onOpenLongWeekends = { screen = Screen.LONG_WEEKENDS },
            onOpenShift = { screen = Screen.SHIFT },
            onOpenAgenda = { screen = Screen.AGENDA },
            onOpenMeeting = { screen = Screen.MEETING },
            onOpenRamadan = { screen = Screen.RAMADAN },
            onOpenYear = { screen = Screen.YEAR },
            onOpenPrayer = { screen = Screen.PRAYER },
            onOpenShared = { screen = Screen.SHARED },
            jumpTo = jumpTo,
            onJumped = { jumpTo = null },
        )
        Screen.SETTINGS -> SettingsScreen(app, engine) { backToMonth() }
        Screen.LONG_WEEKENDS -> LongWeekendScreen(engine) { backToMonth() }
        Screen.SHIFT -> ShiftScreen(app, engine) { backToMonth() }
        Screen.AGENDA -> AgendaScreen(app, engine, onBack = { backToMonth() }, onOpenDate = { d -> jumpTo = d; screen = Screen.MONTH })
        Screen.MEETING -> MeetingScreen(app, engine) { backToMonth() }
        Screen.RAMADAN -> RamadanScreen(app, engine) { backToMonth() }
        Screen.YEAR -> YearScreen(engine) { backToMonth() }
        Screen.PRAYER -> PrayerScreen(app, engine) { backToMonth() }
        Screen.SHARED -> SharedScreen(app) { backToMonth() }
    }
}
