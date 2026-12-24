package app.kalenderglobal.ui.year

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.kalenderglobal.data.CalendarEngine
import app.kalenderglobal.data.L
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private fun share(context: Context, uri: Uri?, mime: String, text: String) {
    if (uri == null) {
        Toast.makeText(context, L.t("Gagal membuat file", "Couldn't create the file"), Toast.LENGTH_SHORT).show()
        return
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, text)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, L.share))
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun YearScreen(engine: CalendarEngine, onBack: () -> Unit) {
    val context = LocalContext.current
    val today = LocalDate.now()
    // From December on, people are planning next year.
    val defaultYear = if (today.monthValue == 12) today.year + 1 else today.year
    var year by rememberSaveable { mutableIntStateOf(defaultYear) }
    var month by rememberSaveable { mutableIntStateOf(if (year == today.year) today.monthValue else 1) }
    val caption = L.t("Kalender $year lengkap dengan tanggal merah. Dibuat dengan Kalender Global", "$year calendar with public holidays. Made with Kalender Global")
    val preview = remember(engine, year) {
        Bitmap.createBitmap(540, 675, Bitmap.Config.ARGB_8888).also { b ->
            val c = android.graphics.Canvas(b)
            c.scale(0.5f, 0.5f)
            YearPrint.drawYear(c, year, engine, 1080f, 1350f)
        }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(L.t("Kalender $year", "$year calendar")) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, L.back) } },
            actions = {
                IconButton(onClick = { share(context, YearPrint.yearImage(context, year, engine), "image/png", caption) }) {
                    Icon(Icons.Default.Share, L.share)
                }
            },
        )
    }) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(today.year, today.year + 1).forEach { y ->
                    FilterChip(selected = y == year, onClick = { year = y }, label = { Text("$y") })
                }
            }
            Image(preview.asImageBitmap(), contentDescription = L.t("Kalender $year", "$year calendar"), Modifier.fillMaxWidth())
            Button(
                onClick = { share(context, YearPrint.yearImage(context, year, engine), "image/png", caption) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Image, null)
                Text("  " + L.t("Bagikan gambar setahun", "Share the whole year"))
            }
            OutlinedButton(
                onClick = { share(context, YearPrint.pdf(context, year, engine), "application/pdf", caption) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.PictureAsPdf, null)
                Text("  " + L.t("PDF siap cetak (A4, 13 halaman)", "Printable PDF (A4, 13 pages)"))
            }
            Text(L.t("Satu bulan saja", "Just one month"), style = MaterialTheme.typography.titleMedium)
            val loc = if (L.lang == "id") Locale("id") else Locale.getDefault()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..12).forEach { m ->
                    FilterChip(
                        selected = m == month,
                        onClick = { month = m },
                        label = { Text(java.time.Month.of(m).getDisplayName(TextStyle.SHORT_STANDALONE, loc)) },
                    )
                }
            }
            OutlinedButton(
                onClick = { share(context, YearPrint.monthImage(context, YearMonth.of(year, month), engine), "image/png", caption) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Image, null)
                Text("  " + L.t("Bagikan gambar bulan ini", "Share this month"))
            }
        }
    }
}
