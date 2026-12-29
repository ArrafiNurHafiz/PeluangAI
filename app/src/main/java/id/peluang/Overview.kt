package id.peluang

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONObject

private val actions = mapOf(
    "incident" to ("Tinjau insiden" to Page.Orders), "recover" to ("Cari pengganti" to Page.Orders),
    "inspect" to ("Periksa hasil" to Page.Orders), "revise" to ("Perbaiki hasil" to Page.Orders),
    "due" to ("Cek progres" to Page.Orders), "overdue" to ("Lewat tenggat" to Page.Orders),
    "offer" to ("Tinjau harga baru" to Page.Proposals), "decide" to ("Tinjau pembagian" to Page.Proposals),
    "confirm" to ("Periksa sebelum konfirmasi" to Page.Proposals), "deadline" to ("Cek minat penyedia" to Page.Requests),
)

@Composable
internal fun Overview(model: AppModel) {
    var data by remember(model.revision) { mutableStateOf<JSONObject?>(null) }
    var expanded by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf(false) }
    Load(model) { data = it.get("overview") }
    val summary = data
    if (summary == null) {
        if (model.busy) Hint("Memeriksa pesanan…")
        else Secondary("Muat ulang ringkasan") { model.refresh() }
        return
    }
    val alerts = summary.rows("alerts")
    if (alerts.isNotEmpty()) {
        AccentPanel("Perlu ditinjau · ${alerts.size}") {
            alerts.forEachIndexed { index, alert ->
                if (!expanded && index >= 2) return@forEachIndexed
                val (label, page) = actions[alert.text("kind")] ?: return@forEachIndexed
                val id = alert.getLong("id")
                if (index > 0) HorizontalDivider()
                TextButton({ model.open(page, id) }, enabled = !model.busy, modifier = Modifier.fillMaxWidth(),
                    shape = controlShape, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("$label · #$id", style = MaterialTheme.typography.titleMedium)
                        Hint("${page.title} · ${wib(alert.text("due"))} WIB")
                    }
                    Glyph(Mark.Forward)
                }
            }
            if (alerts.size > 2) TextButton({ expanded = !expanded }) {
                Text(if (expanded) "Ringkas" else "Lihat ${alerts.size - 2} pengingat lainnya")
            }
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton({ report = !report }, modifier = Modifier.weight(1f)) {
            Text("Laporan pemenuhan", modifier = Modifier.weight(1f))
            Glyph(if (report) Mark.Down else Mark.Forward, size = 18.dp)
        }
        TextButton(model::refresh, enabled = !model.busy) { Text("Perbarui") }
    }
    if (!report) return
    val records = summary.rows("impact")
    if (records.isEmpty()) Hint("Belum ada hasil yang diterima. Laporan muncul sesudah pemeriksaan pemesan.")
    else {
        Hint(if (model.isDemo) "Data simulasi bersama. Bukan pendapatan nyata." else
            "Sejak awal · Nilai hasil yang diterima, bukan pembayaran atau laba.")
        for (row in records) {
            val unit = row.text("unit")
            val buyer = row.text("role") == "buyer"
            Block(if (buyer) "Sebagai pemesan" else "Sebagai penyedia") {
                Fact("Diterima", "${row.getLong("quantity")} $unit")
                Fact("Dari penggantian", "${row.getLong("recovered")} $unit")
                if (buyer) Fact("Penyedia", row.text("providers"))
                Fact("Nilai pekerjaan", rupiah(row.getLong("value_idr")))
                val timed = row.getLong("timed")
                if (timed > 0) Fact("Diserahkan tepat waktu", "${row.getLong("on_time")} dari $timed $unit tercatat")
            }
        }
    }
}
