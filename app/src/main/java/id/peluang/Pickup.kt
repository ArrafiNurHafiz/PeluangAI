package id.peluang

import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import org.json.JSONObject
import java.util.Locale
import kotlin.math.*

internal data class Point(val lat: Double, val lon: Double) {
    fun distance(other: Point): Double {
        val dLat = Math.toRadians(other.lat - lat) / 2
        val dLon = Math.toRadians(other.lon - lon) / 2
        val a = sin(dLat).pow(2) + cos(Math.toRadians(lat)) * cos(Math.toRadians(other.lat)) * sin(dLon).pow(2)
        return 12742 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}

internal fun point(text: String): Point? {
    val parts = text.split(',', limit = 3)
    if (parts.size != 2) return null
    val lat = parts[0].trim().toDoubleOrNull() ?: return null
    val lon = parts[1].trim().toDoubleOrNull() ?: return null
    return if (lat in -90.0..90.0 && lon in -180.0..180.0) Point(lat, lon) else null
}

internal data class Route(val stops: List<Int>, val km: Double, val originalKm: Double)

// Keep origin and destination fixed. Only reverse a segment if its two new edges are shorter.
internal fun planRoute(start: Point, pickup: List<Point>, end: Point): Route {
    val stops = pickup.indices.toMutableList()
    fun at(i: Int) = when (i) { -1 -> start; stops.size -> end; else -> pickup[stops[i]] }
    fun distance() = (0..stops.size).sumOf { at(it - 1).distance(at(it)) }
    val original = distance()
    for (pass in 1..min(8, stops.size)) {
        var improved = false
        for (i in stops.indices) for (j in i + 1 until stops.size) {
            val before = at(i - 1).distance(at(i)) + at(j).distance(at(j + 1))
            val after = at(i - 1).distance(at(j)) + at(i).distance(at(j + 1))
            if (after + 1e-8 < before) {
                stops.subList(i, j + 1).reverse()
                improved = true
            }
        }
        if (!improved) break
    }
    return Route(stops, distance(), original)
}

@Composable
internal fun Pickup(order: JSONObject, tasks: List<JSONObject>) {
    val unit = order.text("unit")
    if (!order.getBoolean("is_owner") || unit.equals("hari", true) || unit.equals("sesi", true)) return
    val amounts = remember(tasks) {
        val totals = linkedMapOf<Long, Long>()
        for (task in tasks) {
            val status = task.text("status")
            if ((status == "assigned" || status == "revision") && task.text("stage") != "in_transit") {
                val id = task.getLong("provider_id")
                totals[id] = (totals[id] ?: 0L) + task.getLong("quantity")
            }
        }
        totals
    }
    if (amounts.isEmpty()) return
    val providers = remember(amounts) { amounts.keys.toList() }
    var open by remember(providers) { mutableStateOf(false) }
    Block("Penjemputan dari ${providers.size} penyedia") {
        if (!open) {
            Secondary("Rencanakan penjemputan") { open = true }
            return@Block
        }
        Hint("Gunakan titik yang disetujui mitra. Koordinat hanya di layar ini, tanpa GPS atau pengiriman ke server.")
        var consent by remember(providers) { mutableStateOf(false) }
        Toggle("Saya mendapat izin menggunakan titik ini", consent) { consent = it }
        if (consent) {
            Heading("Titik pengambilan")
            Hint("Tempel lintang, bujur. Contoh: -7.81, 110.37")
            val fields = remember(providers) { List(providers.size + 2) { mutableStateOf("") } }
            var result by remember(providers) { mutableStateOf<Route?>(null) }
            var invalid by remember { mutableStateOf(false) }
            fields.forEachIndexed { i, field ->
                val label = when (i) {
                    0 -> "Berangkat"
                    fields.lastIndex -> "Tujuan acara"
                    else -> "Penyedia #${providers[i - 1]}"
                }
                Field(label, field.value) { field.value = it; result = null }
                if (invalid && point(field.value) == null) {
                    Text("Isi lintang −90 sampai 90 dan bujur −180 sampai 180, dipisahkan koma.",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Action("Bandingkan jarak", fields.all { it.value.isNotBlank() }) {
                val points = fields.mapNotNull { point(it.value) }
                invalid = points.size != fields.size
                if (!invalid) result = planRoute(points.first(), points.subList(1, points.lastIndex), points.last())
            }
            result?.let { route ->
                fun km(value: Double) = String.format(Locale.forLanguageTag("id-ID"), "%.2f km", value)
                HorizontalDivider()
                Heading("Urutan pengambilan")
                Fact("Urutan awal", km(route.originalKm))
                Fact("Saran urutan", km(route.km))
                Hint("Jarak garis lurus sampai tujuan, bukan jarak jalan atau waktu tempuh. Periksa rute sebelum berangkat.")
                for ((n, i) in route.stops.withIndex()) {
                    val id = providers[i]
                    Fact("${n + 1}. Penyedia #$id", "${amounts.getValue(id)} $unit")
                }
            }
        }
        Secondary("Tutup dan hapus titik") { open = false }
    }
}
