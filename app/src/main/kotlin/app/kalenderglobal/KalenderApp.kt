package app.kalenderglobal

import android.app.Application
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
    }

    fun engine(): CalendarEngine = CalendarEngine(
        packs.packs.value,
        settings.state.value,
        packs.pack(BundledPacks.GENERIC),
    )
}
