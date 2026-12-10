package app.kalenderglobal

import android.app.Application
import app.kalenderglobal.reminders.ReminderScheduler
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import app.kalenderglobal.core.pack.BundledPacks
import app.kalenderglobal.data.CalendarEngine
import app.kalenderglobal.data.DeviceCalendar
import app.kalenderglobal.data.EventStore
import app.kalenderglobal.data.PackRepository
import app.kalenderglobal.data.SettingsStore

class KalenderApp : Application() {
    lateinit var settings: SettingsStore
    lateinit var events: EventStore
    lateinit var packs: PackRepository
    lateinit var deviceCalendar: DeviceCalendar

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        events = EventStore(this)
        packs = PackRepository(this)
        deviceCalendar = DeviceCalendar(this)
        ReminderScheduler.ensureChannel(this)
        ReminderScheduler.reschedule(this)
        // Keep the reminder alarm and widget in step with every event or settings change.
        MainScope().launch {
            combine(events.events, settings.state) { _, _ -> }.drop(1).collect {
                ReminderScheduler.reschedule(this@KalenderApp)
                app.kalenderglobal.widget.AgendaWidget.refreshAll(this@KalenderApp)
            }
        }
    }

    fun engine(): CalendarEngine = CalendarEngine(
        packs.packs.value,
        settings.state.value,
        packs.pack(BundledPacks.GENERIC),
    )
}
