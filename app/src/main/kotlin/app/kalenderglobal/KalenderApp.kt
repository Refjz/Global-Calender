package app.kalenderglobal

import android.app.Application
import app.kalenderglobal.billing.Premium
import app.kalenderglobal.core.pack.BundledPacks
import app.kalenderglobal.data.BirthdayStore
import app.kalenderglobal.data.CalendarEngine
import app.kalenderglobal.data.DeviceCalendar
import app.kalenderglobal.data.EventStore
import app.kalenderglobal.data.LocalEvent
import app.kalenderglobal.data.PackRepository
import app.kalenderglobal.data.SettingsStore
import app.kalenderglobal.reminders.ReminderScheduler
import app.kalenderglobal.shared.SharedStore
import app.kalenderglobal.shared.SharedSyncJob
import app.kalenderglobal.reminders.PrayerAlarms
import app.kalenderglobal.widget.Widgets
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
    lateinit var shared: SharedStore

    /** True while the app is on screen; background news then needs no notification. */
    @Volatile
    var visible = false

    private val scope = MainScope()

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        events = EventStore(this)
        packs = PackRepository(this)
        deviceCalendar = DeviceCalendar(this)
        birthdays = BirthdayStore(this)
        shared = SharedStore(this)
        Premium.init(this)
        ReminderScheduler.ensureChannel(this)
        ReminderScheduler.reschedule(this)
        PrayerAlarms.reschedule(this)
        // Contacts are read again whenever the feature is switched on or off.
        scope.launch {
            settings.state.map { it.birthdays }.distinctUntilChanged().collect { birthdays.reload(it) }
        }
        // Keep the reminder alarm and widgets in step with every event, settings, pack or birthday change.
        scope.launch {
            combine(events.events, settings.state, packs.packs, birthdays.list, shared.events) { _, _, _, _, _ -> }.drop(1).collect {
                ReminderScheduler.reschedule(this@KalenderApp)
                PrayerAlarms.reschedule(this@KalenderApp)
                Widgets.refreshAll(this@KalenderApp)
            }
        }
        scope.launch {
            shared.spaces.map { list -> shared.available && list.any { !it.gone } }.distinctUntilChanged()
                .collect { SharedSyncJob.schedule(this@KalenderApp, it) }
        }
    }

    /** Sends and fetches shared calendar changes now, or as soon as the phone is online again. */
    fun syncShared() {
        if (!shared.available || shared.spaces.value.isEmpty()) return
        scope.launch { if (shared.sync().failed) SharedSyncJob.runWhenOnline(this@KalenderApp) }
    }

    fun engine(): CalendarEngine = CalendarEngine(
        packs.packs.value,
        settings.state.value,
        packs.pack(BundledPacks.GENERIC),
    )

    /** Events that can ring a reminder: the user's own, shared ones, plus contact birthdays (day before) when switched on. */
    fun reminderEvents(): List<LocalEvent> {
        val s = settings.state.value
        return events.events.value + shared.events.value.map { it.event } + if (s.birthdays && s.birthdayReminder) birthdays.reminderEvents() else emptyList()
    }
}
