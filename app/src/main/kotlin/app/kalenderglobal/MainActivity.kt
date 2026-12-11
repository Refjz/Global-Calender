package app.kalenderglobal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import app.kalenderglobal.ui.month.MonthScreen
import app.kalenderglobal.ui.onboarding.OnboardingScreen
import app.kalenderglobal.ui.settings.SettingsScreen
import app.kalenderglobal.ui.theme.KalenderTheme
import app.kalenderglobal.widget.AgendaWidget

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as KalenderApp
        Ads.init(this)
        setContent {
            KalenderTheme { Root(app, this) }
        }
    }

    override fun onStop() {
        super.onStop()
        AgendaWidget.refreshAll(this)
    }
}

private enum class Screen { MONTH, SETTINGS, LONG_WEEKENDS, SHIFT, AGENDA, MEETING }

@Composable
private fun Root(app: KalenderApp, activity: Activity) {
    val settings by app.settings.state.collectAsState()
    val packs by app.packs.packs.collectAsState()
    val engine = remember(settings, packs) {
        CalendarEngine(packs, settings, app.packs.pack(BundledPacks.GENERIC))
    }
    LaunchedEffect(settings.countries) { app.packs.refresh(settings.countries) }

    if (!settings.onboarded) {
        OnboardingScreen(app)
        return
    }
    var screen by rememberSaveable { mutableStateOf(Screen.MONTH) }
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
            jumpTo = jumpTo,
            onJumped = { jumpTo = null },
        )
        Screen.SETTINGS -> SettingsScreen(app, engine) { backToMonth() }
        Screen.LONG_WEEKENDS -> LongWeekendScreen(engine) { backToMonth() }
        Screen.SHIFT -> ShiftScreen(app, engine) { backToMonth() }
        Screen.AGENDA -> AgendaScreen(app, engine, onBack = { backToMonth() }, onOpenDate = { d -> jumpTo = d; screen = Screen.MONTH })
        Screen.MEETING -> MeetingScreen(app, engine) { backToMonth() }
    }
}
