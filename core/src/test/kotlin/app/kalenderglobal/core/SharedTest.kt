package app.kalenderglobal.core

import app.kalenderglobal.core.shared.CalendarGoneException
import app.kalenderglobal.core.shared.InviteCode
import app.kalenderglobal.core.shared.PullPage
import app.kalenderglobal.core.shared.SealedItem
import app.kalenderglobal.core.shared.SharedApi
import app.kalenderglobal.core.shared.SharedApiException
import app.kalenderglobal.core.shared.SharedItem
import app.kalenderglobal.core.shared.Space
import app.kalenderglobal.core.shared.SpaceKeys
import app.kalenderglobal.core.shared.SpaceSync
import app.kalenderglobal.core.shared.SupabaseSharedApi
import app.kalenderglobal.core.shared.ZonedOccurrence
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

class SharedTest {
    // --- Invite codes ---

    @Test
    fun inviteCodeRoundTrips() {
        val fixed = listOf(ByteArray(16), ByteArray(16) { -1 }, ByteArray(16) { it.toByte() })
        (fixed + List(200) { InviteCode.newSecret() }).forEach { secret ->
            val code = InviteCode.format(secret)
            assertTrue(code, Regex("KG1(-[0-9A-Z]{4}){7}").matches(code))
            assertArrayEquals(secret, InviteCode.find(code))
        }
    }

    @Test
    fun inviteCodeIsFoundInsideAChatMessage() {
        val secret = InviteCode.newSecret()
        val code = InviteCode.format(secret)
        assertArrayEquals(secret, InviteCode.find("Yuk gabung kalender \"Rumah\"!\nKodenya:\n$code\nBuka menu lalu tempel."))
        assertArrayEquals(secret, InviteCode.find(code.lowercase().replace('-', ' ')))
        assertArrayEquals(secret, InviteCode.find(code.replace("-", "").replace('0', 'o')))
    }

    @Test
    fun mistypedInviteCodeIsRejected() {
        val code = InviteCode.format(ByteArray(16) { (it * 7).toByte() })
        val wrong = code.dropLast(6).let { it.dropLast(1) + (if (it.last() == 'A') 'B' else 'A') } + code.takeLast(6)
        assertNull(InviteCode.find(wrong))
        assertNull(InviteCode.find(code.dropLast(1)))
        assertNull(InviteCode.find("rapat besok jam 3"))
    }

    // --- Encryption ---

    @Test
    fun onlyTheSameCalendarAndItemCanOpenAnEvent() {
        val a = SpaceKeys(InviteCode.newSecret())
        val b = SpaceKeys(InviteCode.newSecret())
        val sealed = a.seal("item1", "Makan malam")
        assertFalse(sealed.contains("Makan"))
        assertNotEquals(sealed, a.seal("item1", "Makan malam"))
        assertEquals("Makan malam", a.open("item1", sealed))
        assertNull(b.open("item1", sealed))
        assertNull(a.open("item2", sealed))
        assertNull(a.open("item1", "rusak"))
    }

    // --- Sync ---

    /** Same rules as the SQL functions, in memory. */
    private class FakeServer : SharedApi {
        val rows = LinkedHashMap<String, SealedItem>()
        var rev = 0L
        var exists = false
        var offline = false
        var pageSize = 500
        var duringPush: () -> Unit = {}

        private fun check() {
            if (offline) throw IOException("offline")
            if (!exists) throw CalendarGoneException()
        }

        override fun create(keys: SpaceKeys, ownerToken: String) { exists = true }
        override fun delete(keys: SpaceKeys, ownerToken: String) { exists = false }
        override fun push(keys: SpaceKeys, items: List<SealedItem>) {
            check()
            items.forEach { rows[it.id] = it.copy(rev = ++rev) }
            duringPush()
        }

        override fun pull(keys: SpaceKeys, since: Long): PullPage {
            check()
            val page = rows.values.filter { it.rev > since }.sortedBy { it.rev }.take(pageSize)
            return PullPage(page, page.lastOrNull()?.rev ?: since, page.size == pageSize)
        }
    }

    private class Phone(code: String, name: String, val api: SharedApi, owner: String? = null) {
        var space = Space(code, name, 0, UUID.randomUUID().toString(), owner).let {
            it.edit(it.me, SharedItem(member = name))
        }

        fun sync() = SpaceSync(api).sync({ space }) { f -> space = f(space) }
        fun save(id: String, title: String) {
            space = space.edit(id, SharedItem(event = buildJsonObject { put("title", title) }, by = space.me))
        }

        fun delete(id: String) { space = space.edit(id, null) }
        val titles get() = space.current.values.mapNotNull { it.event?.get("title")?.jsonPrimitive?.content }.sorted()
    }

    private fun title(i: SharedItem) = i.event!!.getValue("title").jsonPrimitive.content

    private fun twoPhones(api: SharedApi): Pair<Phone, Phone> {
        val code = InviteCode.format(InviteCode.newSecret())
        val token = SpaceKeys.newOwnerToken()
        val a = Phone(code, "Rian", api, token)
        api.create(a.space.keys, token)
        a.space = a.space.edit(Space.NAME_ITEM, SharedItem(name = "Rumah"))
        a.sync()
        val b = Phone(code, "Sari", api)
        b.sync()
        a.sync()
        return a to b
    }

    private fun wholeStory(api: SharedApi) {
        val (a, b) = twoPhones(api)
        assertEquals("Rumah", b.space.name)
        assertEquals(setOf("Rian", "Sari"), a.space.members.values.toSet())
        assertEquals(a.space.members, b.space.members)

        // An event travels, and only the other person hears about it.
        val dinner = UUID.randomUUID().toString()
        a.save(dinner, "Makan malam 🎉")
        assertTrue(a.sync().isEmpty())
        assertEquals(listOf("Makan malam 🎉"), b.sync().map(::title))
        assertTrue(b.sync().isEmpty())

        // Edits aren't announced as new; the last one to arrive wins.
        a.save(dinner, "Makan siang")
        b.save(dinner, "Sarapan")
        a.sync(); b.sync(); a.sync()
        assertEquals(listOf("Sarapan"), a.titles)
        assertEquals(a.titles, b.titles)

        // Deletions travel too.
        b.delete(dinner)
        b.sync(); a.sync()
        assertTrue(a.titles.isEmpty())

        // More than one batch.
        repeat(120) { a.save(UUID.randomUUID().toString(), "acara %03d".format(it)) }
        a.sync()
        assertEquals(120, b.sync().size)
        assertEquals(a.titles, b.titles)

        api.delete(a.space.keys, a.space.ownerToken!!)
        assertThrows(CalendarGoneException::class.java) { b.sync() }
        assertTrue(b.space.gone)
        assertEquals("Events already received stay readable", 120, b.titles.size)
    }

    @Test
    fun twoPhonesStayInStep() = wholeStory(FakeServer())

    @Test
    fun longHistoryArrivesInPages() = wholeStory(FakeServer().apply { pageSize = 7 })

    @Test
    fun offlineEditsWaitAndAreSentLater() {
        val server = FakeServer()
        val (a, b) = twoPhones(server)
        server.offline = true
        a.save("x", "Arisan")
        assertThrows(IOException::class.java) { a.sync() }
        assertEquals(listOf("Arisan"), a.titles)
        assertFalse(a.space.gone)
        server.offline = false
        a.sync(); b.sync()
        assertEquals(listOf("Arisan"), b.titles)
        assertTrue(a.space.outbox.isEmpty())
    }

    @Test
    fun editMadeWhileSyncingIsNotLost() {
        val server = FakeServer()
        val (a, b) = twoPhones(server)
        a.save("x", "Lama")
        server.duringPush = { server.duringPush = {}; a.save("x", "Baru") }
        a.sync()
        assertEquals(listOf("Baru"), a.titles)
        a.sync(); b.sync()
        assertEquals(listOf("Baru"), b.titles)
    }

    @Test
    fun unreadableItemKeepsThePreviousVersion() {
        val server = FakeServer()
        val (a, b) = twoPhones(server)
        a.save("x", "Arisan")
        a.sync(); b.sync()
        server.push(a.space.keys, listOf(SealedItem("x", "bukan data yang benar")))
        b.sync()
        assertEquals(listOf("Arisan"), b.titles)
    }

    @Test
    fun sharedTimesFollowTheTimeZone() {
        val date = LocalDate.of(2027, 1, 1)
        val jakarta = ZoneId.of("Asia/Jakarta")
        assertEquals(LocalDateTime.of(2027, 1, 2, 1, 30), ZonedOccurrence.convert(date, LocalTime.of(23, 30), jakarta, ZoneId.of("Asia/Tokyo")))
        assertEquals(LocalDateTime.of(2026, 12, 31, 18, 0), ZonedOccurrence.convert(date, LocalTime.of(0, 0), jakarta, ZoneId.of("Europe/Berlin")))
        assertEquals(ZoneId.systemDefault(), ZonedOccurrence.zoneOrDefault("Mars/Olympus"))
    }

    // --- Against the real SQL; run supabase/tests/run.sh ---

    private fun realServer(): SupabaseSharedApi {
        val url = System.getenv("SHARED_TEST_URL")
        assumeTrue("SHARED_TEST_URL not set", url != null)
        return SupabaseSharedApi(url!!, System.getenv("SHARED_TEST_KEY").orEmpty())
    }

    @Test
    fun realServer_twoPhonesStayInStep() = wholeStory(realServer())

    @Test
    fun realServer_wrongCredentialsGetNothing() {
        val api = realServer()
        val (a, _) = twoPhones(api)
        val stranger = SpaceKeys(InviteCode.newSecret())
        assertThrows(CalendarGoneException::class.java) { api.pull(stranger, 0) }
        // Member without the owner token can't delete it for everyone.
        assertThrows(CalendarGoneException::class.java) { api.delete(a.space.keys, SpaceKeys.newOwnerToken()) }
        assertThrows(SharedApiException::class.java) { api.create(a.space.keys, SpaceKeys.newOwnerToken()) }
        api.create(a.space.keys, a.space.ownerToken!!) // repeating a lost request is fine
        a.sync()
    }

    @Test
    fun realServer_limitsAreEnforced() {
        val api = realServer()
        val (a, _) = twoPhones(api)
        fun status(block: () -> Unit) = assertThrows(SharedApiException::class.java) { block() }.status
        val keys = a.space.keys
        assertEquals(413, status { api.push(keys, listOf(SealedItem(UUID.randomUUID().toString(), "x".repeat(16385)))) })
        assertEquals(400, status { api.push(keys, List(101) { SealedItem(UUID.randomUUID().toString(), "x") }) })
        assertEquals(
            413,
            status { repeat(3) { api.push(keys, List(100) { SealedItem(UUID.randomUUID().toString(), "x".repeat(16000)) }) } },
        )
    }

    @Test
    fun realServer_fullCalendarCanBeEmptiedAgain() {
        val api = realServer()
        val (a, b) = twoPhones(api)
        val big = List(150) { UUID.randomUUID().toString() }
        big.forEach { a.save(it, "x".repeat(11_000)) }
        a.sync()
        assertTrue(a.space.full)
        assertTrue(a.space.outbox.isNotEmpty())
        b.save("%s".format(UUID.randomUUID()), "Arisan")
        // Deleting old events makes room, and the waiting ones then get through.
        big.take(60).forEach(a::delete)
        a.sync()
        assertFalse(a.space.full)
        assertTrue(a.space.outbox.isEmpty())
        b.sync(); a.sync()
        assertEquals(91, b.titles.size)
        assertEquals(a.titles, b.titles)
    }

    @Test
    fun realServer_simultaneousWritersLoseNothing() {
        val api = realServer()
        val (a, b) = twoPhones(api)
        val writers = List(8) { w ->
            Thread { repeat(20) { api.push(a.space.keys, listOf(SealedItem(UUID.randomUUID().toString(), a.space.keys.seal("-", "$w")))) } }
        }
        val start = b.space.rev
        val seen = mutableSetOf<String>()
        var cursor = start
        writers.forEach { it.start() }
        fun drain() { do { val p = api.pull(b.space.keys, cursor); p.items.forEach { seen += it.id }; cursor = p.rev } while (p.more) }
        while (writers.any { it.isAlive }) drain()
        drain()
        assertEquals(160, seen.size)
    }
}
