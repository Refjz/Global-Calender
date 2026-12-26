package app.kalenderglobal.ui.shared

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.kalenderglobal.KalenderApp
import app.kalenderglobal.core.shared.InviteCode
import app.kalenderglobal.core.shared.SharedApiException
import app.kalenderglobal.core.shared.Space
import app.kalenderglobal.data.L
import app.kalenderglobal.shared.SharedStore
import app.kalenderglobal.ui.theme.holidayColor
import kotlinx.coroutines.launch
import java.io.IOException

private enum class Form { CREATE, JOIN }

private enum class Confirm { LEAVE, DELETE, REPLACE_CODE }

/** Calendars shared with family or a partner: make one, join one, invite people, leave. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedScreen(app: KalenderApp, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val spaces by app.shared.spaces.collectAsState()
    var form by rememberSaveable { mutableStateOf<Form?>(null) }
    var confirm by remember { mutableStateOf<Pair<Confirm, Space>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /** Runs a server action; [block] returns an error text or null when it worked. */
    fun run(block: suspend () -> String?) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            error = try {
                block()
            } catch (e: IOException) {
                errorText(e)
            }
            busy = false
        }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(L.t("Kalender bareng", "Shared calendars")) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, L.back) } },
        )
    }) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (form == null) error?.let { Text(it, color = holidayColor()) }
            if (spaces.isEmpty()) {
                Text(
                    L.t("Satu kalender untuk keluarga atau pasangan", "One calendar for your family or partner"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    L.t(
                        "Buat kalender, lalu kirim kode undangannya. Semua anggota bisa menambah dan mengubah acara. Tidak perlu akun atau email.",
                        "Make a calendar and send its invite code. Every member can add and change events. No account or email needed.",
                    ),
                )
            }
            spaces.forEach { s ->
                SpaceCard(
                    s,
                    enabled = !busy,
                    onInvite = { invite(context, s) },
                    onColor = { app.shared.setColor(s.me, it) },
                    onConfirm = { confirm = it to s },
                    onKeepEvents = {
                        // New ids: an event with the same id may exist on this phone already.
                        app.events.upsertAll(app.shared.forget(s.me).map { it.copy(id = java.util.UUID.randomUUID().toString()) })
                    },
                    onForget = { app.shared.forget(s.me) },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { error = null; form = Form.CREATE }, enabled = !busy, modifier = Modifier.weight(1f)) {
                    Text(L.t("Buat kalender", "New calendar"))
                }
                OutlinedButton(onClick = { error = null; form = Form.JOIN }, enabled = !busy, modifier = Modifier.weight(1f)) {
                    Text(L.t("Pakai kode", "Use a code"))
                }
            }
            Text(
                L.t(
                    "🔒 Nama dan isi acara dienkripsi di HP kamu. Server hanya menyimpan data acak dan tidak bisa membacanya. Siapa pun yang punya kode undangan bisa membuka kalender ini, jadi kirim hanya ke orang yang kamu percaya.",
                    "🔒 Names and events are encrypted on your phone. The server only stores scrambled data and can't read it. Anyone with the invite code can open the calendar, so only send it to people you trust.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    form?.let { f ->
        SpaceForm(
            form = f,
            busy = busy,
            error = error,
            onDismiss = { if (!busy) { form = null; error = null } },
            onSubmit = { text, myName ->
                run {
                    val problem = when (f) {
                        Form.CREATE -> { app.shared.create(text, myName); null }
                        Form.JOIN -> when (app.shared.join(text, myName)) {
                            SharedStore.JoinResult.JOINED -> null
                            SharedStore.JoinResult.BAD_CODE -> L.t("Kodenya belum lengkap atau salah ketik.", "That code is incomplete or mistyped.")
                            SharedStore.JoinResult.ALREADY_IN -> L.t("Kamu sudah ada di kalender ini.", "You're already in this calendar.")
                            SharedStore.JoinResult.NOT_FOUND -> L.t(
                                "Kalender ini sudah dihapus atau kodenya sudah diganti. Minta kode yang baru.",
                                "This calendar was deleted or its code was replaced. Ask for the new code.",
                            )
                        }
                    }
                    if (problem == null) {
                        form = null
                        app.syncShared()
                        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    problem
                }
            },
        )
    }

    confirm?.let { (what, s) ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = {
                Text(
                    when (what) {
                        Confirm.LEAVE -> L.t("Keluar dari ${s.name}?", "Leave ${s.name}?")
                        Confirm.DELETE -> L.t("Hapus ${s.name} untuk semua?", "Delete ${s.name} for everyone?")
                        Confirm.REPLACE_CODE -> L.t("Ganti kode ${s.name}?", "Replace the code for ${s.name}?")
                    },
                )
            },
            text = {
                Text(
                    when (what) {
                        Confirm.LEAVE -> if (s.ownerToken != null) L.t(
                            "Acaranya hilang dari HP ini, tapi anggota lain tetap bisa memakainya. Setelah kamu keluar, tidak ada lagi yang bisa menghapus kalender ini atau mengganti kodenya.",
                            "Its events disappear from this phone; the other members keep them. Once you leave, nobody can delete this calendar or replace its code any more.",
                        ) else L.t(
                            "Acaranya hilang dari HP ini, tapi anggota lain tetap bisa memakainya. Kamu bisa masuk lagi dengan kode undangan.",
                            "Its events disappear from this phone; the other members keep them. You can come back with the invite code.",
                        )
                        Confirm.DELETE -> L.t(
                            "Kalender dan semua acaranya dihapus dari server. Ini tidak bisa dibatalkan.",
                            "The calendar and all its events are deleted from the server. This can't be undone.",
                        )
                        Confirm.REPLACE_CODE -> L.t(
                            "Kode lama berhenti berlaku dan semua anggota lain keluar. Kirim kode baru ke orang yang masih boleh ikut. Acaranya tetap ada.",
                            "The old code stops working and every other member is removed. Send the new code to those who should stay. The events are kept.",
                        )
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    run {
                        when (what) {
                            Confirm.LEAVE -> app.shared.leave(s.me)
                            Confirm.DELETE -> app.shared.deleteForEveryone(s.me)
                            Confirm.REPLACE_CODE -> app.shared.replaceCode(s.me)
                        }
                        null
                    }
                }) {
                    Text(
                        when (what) {
                            Confirm.LEAVE -> L.t("Keluar", "Leave")
                            Confirm.DELETE -> L.delete
                            Confirm.REPLACE_CODE -> L.t("Ganti kode", "Replace code")
                        },
                        color = holidayColor(),
                    )
                }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(L.cancel) } },
        )
    }
}

private fun errorText(e: IOException): String = when ((e as? SharedApiException)?.status) {
    null -> L.t("Tidak bisa terhubung. Cek internet lalu coba lagi.", "Can't connect. Check your internet and try again.")
    404 -> L.t("Kalender ini sudah tidak ada di server.", "This calendar no longer exists on the server.")
    413 -> L.t("Kalender ini sudah penuh.", "This calendar is full.")
    else -> L.t("Server sedang bermasalah. Coba lagi nanti.", "The server is having trouble. Try again later.")
}

private fun invite(context: Context, s: Space) {
    val text = L.t(
        "Yuk pakai kalender bareng \"${s.name}\" di Kalender Global.\n\n" +
            "1. Pasang app-nya: ${playLink(context)}\n" +
            "2. Buka menu ⋮ → Kalender bareng → Pakai kode\n" +
            "3. Tempel pesan ini atau kodenya:\n${s.code}",
        "Join my shared calendar \"${s.name}\" in Kalender Global.\n\n" +
            "1. Install the app: ${playLink(context)}\n" +
            "2. Open menu ⋮ → Shared calendars → Use a code\n" +
            "3. Paste this message or the code:\n${s.code}",
    )
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, L.t("Undang ke ${s.name}", "Invite to ${s.name}")))
}

private fun playLink(context: Context) = "https://play.google.com/store/apps/details?id=${context.packageName}"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpaceCard(
    s: Space,
    enabled: Boolean,
    onInvite: () -> Unit,
    onColor: (Int) -> Unit,
    onConfirm: (Confirm) -> Unit,
    onKeepEvents: () -> Unit,
    onForget: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, top = 8.dp, end = 4.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(14.dp).background(Color(s.color), CircleShape))
                Spacer(Modifier.width(10.dp))
                Text(
                    s.name,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (s.gone) Spacer(Modifier.height(48.dp)) else Box {
                    IconButton(onClick = { menu = true }, enabled = enabled) { Icon(Icons.Default.MoreVert, L.t("Lainnya", "More")) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (s.ownerToken != null) {
                            DropdownMenuItem(
                                text = { Text(L.t("Ganti kode undangan", "Replace invite code")) },
                                onClick = { menu = false; onConfirm(Confirm.REPLACE_CODE) },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(L.t("Keluar", "Leave")) },
                            onClick = { menu = false; onConfirm(Confirm.LEAVE) },
                        )
                        if (s.ownerToken != null) {
                            DropdownMenuItem(
                                text = { Text(L.t("Hapus untuk semua", "Delete for everyone"), color = holidayColor()) },
                                onClick = { menu = false; onConfirm(Confirm.DELETE) },
                            )
                        }
                    }
                }
            }
            if (s.gone) {
                Text(
                    L.t(
                        "Kalender ini sudah dihapus atau kodenya diganti, jadi tidak ikut tersinkron lagi. Kalau kodenya diganti, minta kode baru ke pembuatnya.",
                        "This calendar was deleted or its code was replaced, so it no longer syncs. If the code was replaced, ask its maker for the new one.",
                    ),
                    Modifier.padding(end = 12.dp),
                )
                Row {
                    TextButton(onClick = onKeepEvents) { Text(L.t("Simpan acaranya di HP", "Keep events on phone")) }
                    TextButton(onClick = onForget) { Text(L.delete, color = holidayColor()) }
                }
                return@Column
            }
            val members = s.members
            Text(
                (listOf(L.t("Kamu", "You")) + members.filterKeys { it != s.me }.values.sorted()).joinToString(", "),
                Modifier.padding(end = 12.dp),
            )
            if (s.outbox.isNotEmpty()) {
                Text(
                    L.t("${s.outbox.size} perubahan menunggu dikirim", "${s.outbox.size} changes waiting to be sent"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (s.full) {
                Text(
                    L.t("Kalender ini penuh. Hapus acara lama supaya acara baru bisa terkirim.", "This calendar is full. Delete old events so new ones can be sent."),
                    Modifier.padding(end = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = holidayColor(),
                )
            }
            FlowRow(Modifier.padding(vertical = 8.dp).offset(x = (-10).dp)) { // lines the first dot up with the text
                SharedStore.COLORS.forEachIndexed { i, c ->
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable { onColor(c) }
                            .semantics { contentDescription = L.t("Warna ${i + 1}", "Color ${i + 1}") },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(24.dp).background(Color(c), CircleShape).then(
                                if (c == s.color) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier,
                            ),
                        )
                    }
                }
            }
            Button(onClick = onInvite, enabled = enabled) {
                Icon(Icons.Default.PersonAdd, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(L.t("Undang", "Invite"))
            }
        }
    }
}

@Composable
private fun SpaceForm(form: Form, busy: Boolean, error: String?, onDismiss: () -> Unit, onSubmit: (String, String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var myName by rememberSaveable { mutableStateOf("") }
    val create = form == Form.CREATE
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (create) L.t("Buat kalender", "New calendar") else L.t("Pakai kode undangan", "Use an invite code")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    text,
                    { text = if (create) it.take(60) else it.take(2000) },
                    label = {
                        Text(if (create) L.t("Nama kalender, misal: Keluarga", "Calendar name, e.g. Family") else L.t("Tempel kode atau pesan undangan", "Paste the code or invitation"))
                    },
                    singleLine = create,
                    maxLines = 3,
                )
                OutlinedTextField(
                    myName,
                    { myName = it.take(40) },
                    label = { Text(L.t("Nama kamu (dilihat anggota lain)", "Your name (shown to members)")) },
                    singleLine = true,
                )
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = holidayColor(), style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSubmit(text.trim(), myName.trim()) },
                enabled = !busy && myName.isNotBlank() && (if (create) text.isNotBlank() else InviteCode.find(text) != null || text.length >= 32),
            ) { Text(if (create) L.t("Buat", "Create") else L.t("Gabung", "Join")) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(L.cancel) } },
    )
}
