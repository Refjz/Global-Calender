package app.kalenderglobal

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.job.JobScheduler
import android.net.Uri
import app.kalenderglobal.core.nlp.NaturalLanguageParser
import app.kalenderglobal.core.ramadan.Cities
import app.kalenderglobal.core.ramadan.FastingAlarm
import app.kalenderglobal.core.ramadan.Ramadan
import app.kalenderglobal.data.AutoBackup
import app.kalenderglobal.data.Backup
import app.kalenderglobal.data.EventStore
import app.kalenderglobal.data.LocalEvent
import app.kalenderglobal.reminders.PrayerAlarms
import app.kalenderglobal.reminders.RamadanAlarms
import app.kalenderglobal.reminders.RamadanReceiver
import app.kalenderglobal.core.ramadan.Prayer
import app.kalenderglobal.ui.event.EventDraft
import app.kalenderglobal.ui.event.SaveOutcome
import app.kalenderglobal.ui.event.saveDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class AndroidBehaviourTest {
    private val app get() = RuntimeEnvironment.getApplication() as KalenderApp
    private val drive = Uri.parse("content://com.google.android.apps.docs.storage/document/1")

    @Before fun indonesiaWithRamadan() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        app.settings.update {
            it.copy(onboarded = true, primaryCountry = "ID", ramadanCity = "id-jakarta", modules = setOf("ID:public_holidays", "ID:ramadan"))
        }
    }

    private fun ramadanAlarm() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
        .firstOrNull { shadowOf(it.operation).savedIntent.component?.className == RamadanReceiver::class.java.name }

    @Test fun sahurAlarmIsSetOnlyWhenSwitchedOn() {
        RamadanAlarms.reschedule(app)
        assertNull(ramadanAlarm())
        app.settings.update { it.copy(sahurNotify = true) }
        RamadanAlarms.reschedule(app)
        val i = shadowOf(ramadanAlarm()!!.operation).savedIntent
        assertEquals("SAHUR", i.getStringExtra("kind"))
        assertEquals(Ramadan.currentOrNext(LocalDate.now())!!.contains(LocalDate.parse(i.getStringExtra("date"))), true)
        app.settings.update { it.copy(modules = it.modules - "ID:ramadan") }
        RamadanAlarms.reschedule(app)
        assertNull(ramadanAlarm())
    }

    @Test fun bukaNotifies() {
        app.settings.update { it.copy(bukaNotify = true) }
        RamadanAlarms.notify(app, FastingAlarm.BUKA, LocalDate.of(2027, 2, 10))
        val n = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.single()
        val text = n.extras.getCharSequence("android.text").toString()
        assertTrue(text, text.contains("Maghrib") && text.contains(Cities.byId("id-jakarta")!!.name))
        assertTrue(RamadanAlarms.bukaRingsOn(app.settings.state.value, LocalDate.of(2027, 2, 10)))
        assertFalse(RamadanAlarms.bukaRingsOn(app.settings.state.value, LocalDate.of(2027, 1, 10)))
    }

    @Test fun maghribPrayerStillNotifiesOutsideRamadan() {
        app.settings.update { it.copy(bukaNotify = true, modules = it.modules + "ID:prayer_times") }
        val inRamadan = Ramadan.currentOrNext(LocalDate.now())!!.contains(LocalDate.now())
        PrayerAlarms.notify(app, Prayer.MAGHRIB)
        val shown = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.size
        assertEquals(if (inRamadan) 0 else 1, shown)
    }

    private fun pendingJob() = app.getSystemService(JobScheduler::class.java).allPendingJobs.singleOrNull()

    @Test fun backupIsWrittenOnceAndAgainAfterAChange() {
        val out = ByteArrayOutputStream()
        shadowOf(app.contentResolver).registerOutputStreamSupplier(drive) { out.reset(); out }
        assertTrue(app.autoBackup.enable(drive))
        assertTrue(app.autoBackup.state.value.let { it.enabled && it.onDrive && !it.broken && it.lastOk > 0 })
        app.autoBackup.contentChanged()
        assertNull("nothing changed yet", pendingJob())

        app.events.add(LocalEvent(id = "e1", title = "Mudik", date = "2027-03-08", endDate = "2027-03-12"))
        app.autoBackup.contentChanged()
        assertNotNull(pendingJob())
        assertEquals(AutoBackup.Result.SAVED, app.autoBackup.run())

        app.events.delete("e1")
        assertEquals(1, Backup.importJson(app, out.toString()))
        assertEquals("2027-03-12", app.events.get("e1")!!.endDate)
        app.autoBackup.disable()
        assertNull(pendingJob())
        assertFalse(app.autoBackup.state.value.enabled)
    }

    @Test fun lostPermissionStopsAndSaysSo() {
        shadowOf(app.contentResolver).registerOutputStreamSupplier(drive) { ByteArrayOutputStream() }
        app.autoBackup.enable(drive)
        shadowOf(app.contentResolver).registerOutputStreamSupplier(drive) { throw SecurityException("gone") }
        assertEquals(AutoBackup.Result.GAVE_UP, app.autoBackup.run())
        assertTrue(app.autoBackup.state.value.broken)
    }

    @Test fun shortOutageIsRetriedThenRecovers() {
        shadowOf(app.contentResolver).registerOutputStreamSupplier(drive) { ByteArrayOutputStream() }
        app.autoBackup.enable(drive)
        shadowOf(app.contentResolver).registerOutputStreamSupplier(drive) { FailingStream() }
        assertEquals(AutoBackup.Result.RETRY, app.autoBackup.run())
        assertFalse(app.autoBackup.state.value.broken)
        shadowOf(app.contentResolver).registerOutputStreamSupplier(drive) { ByteArrayOutputStream() }
        assertEquals(AutoBackup.Result.SAVED, app.autoBackup.run())
    }

    @Test fun unreadableEventFileNeverOverwritesTheBackup() {
        shadowOf(app.contentResolver).registerOutputStreamSupplier(drive) { ByteArrayOutputStream() }
        app.autoBackup.enable(drive)
        File(app.filesDir, "events.json").writeText("{broken")
        app.events = EventStore(app)
        assertTrue(app.events.damaged)
        assertEquals(AutoBackup.Result.GAVE_UP, app.autoBackup.run())
    }

    @Test fun eventIsKeptOnThePhoneWhenTheCalendarRefusesIt() {
        // No calendar permission, so the insert fails.
        val p = NaturalLanguageParser().parse("cuti 24-26 des", LocalDate.of(2026, 12, 8).atTime(8, 0))
        val draft = EventDraft(p.title, p.date, p.start, p.end, p.recurrence, p.reminderMinutes, endDate = p.endDate)
        assertEquals(SaveOutcome.FELL_BACK_TO_PHONE, saveDraft(app, draft, calendarId = 1))
        val e = app.events.events.value.single()
        assertEquals("Cuti", e.title)
        assertEquals("2026-12-26", e.endDate)
        // Editing it keeps the same event.
        assertEquals(SaveOutcome.ON_PHONE, saveDraft(app, draft.copy(title = "Libur", localId = e.id), calendarId = null))
        assertEquals("Libur", app.events.events.value.single().title)
    }

    private class FailingStream : java.io.OutputStream() {
        override fun write(b: Int) = throw IOException("offline")
    }
}
