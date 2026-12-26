package app.kalenderglobal

import android.app.Application
import app.kalenderglobal.billing.Premium
import app.kalenderglobal.core.pack.BundledPacks
import app.kalenderglobal.data.AutoBackup
import app.kalenderglobal.data.BirthdayStore
import app.kalenderglobal.data.CalendarEngine
import app.kalenderglobal.data.DeviceCalendar
import app.kalenderglobal.data.EventStore
import app.kalenderglobal.data.LocalEvent
import app.kalenderglobal.data.PackRepository
import app.kalenderglobal.data.SettingsStore
import app.kalenderglobal.reminders.ReminderScheduler
import app.kalenderglobal.reminders.PrayerAlarms
import app.kalenderglobal.reminders.RamadanAlarms
import app.kalenderglobal.widget.Widgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class KalenderApp : Application() {
    lateinit var settings: SettingsStore
    lateinit var events: EventStore
    lateinit var packs: PackRepository
    lateinit var deviceCalendar: DeviceCalendar
    lateinit var birthdays: BirthdayStore
    lateinit var autoBackup: AutoBackup

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        events = EventStore(this)
        packs = PackRepository(this)
        deviceCalendar = DeviceCalendar(this)
        birthdays = BirthdayStore(this)
        autoBackup = AutoBackup(this)
        Premium.init(this)
        ReminderScheduler.ensureChannel(this)
        ReminderScheduler.reschedule(this)
        PrayerAlarms.reschedule(this)
        RamadanAlarms.reschedule(this)
        val scope = MainScope()
        // Contacts are read again whenever the feature is switched on or off.
        scope.launch {
            settings.state.map { it.birthdays }.distinctUntilChanged().collect { birthdays.reload(it) }
        }
        // Automatic backup: also on start, in case the last change never got saved.
        scope.launch(Dispatchers.Default) {
            combine(events.events, settings.state) { _, _ -> }.collect { autoBackup.contentChanged() }
        }
        // Keep the reminder alarm and widgets in step with every event, settings, pack or birthday change.
        scope.launch {
            combine(events.events, settings.state, packs.packs, birthdays.list) { _, _, _, _ -> }.drop(1).collect {
                ReminderScheduler.reschedule(this@KalenderApp)
                PrayerAlarms.reschedule(this@KalenderApp)
                RamadanAlarms.reschedule(this@KalenderApp)
                Widgets.refreshAll(this@KalenderApp)
            }
        }
    }

    fun engine(): CalendarEngine = CalendarEngine(
        packs.packs.value,
        settings.state.value,
        packs.pack(BundledPacks.GENERIC),
    )

    /** Events that can ring a reminder: the user's own plus contact birthdays (day before) when switched on. */
    fun reminderEvents(): List<LocalEvent> {
        val s = settings.state.value
        return events.events.value + if (s.birthdays && s.birthdayReminder) birthdays.reminderEvents() else emptyList()
    }
}
