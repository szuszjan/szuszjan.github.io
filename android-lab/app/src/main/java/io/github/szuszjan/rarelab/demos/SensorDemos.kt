package io.github.szuszjan.rarelab.demos

import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.TriggerEvent
import android.hardware.TriggerEventListener
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.szuszjan.rarelab.Demo
import io.github.szuszjan.rarelab.InfoPage
import io.github.szuszjan.rarelab.KV
import io.github.szuszjan.rarelab.Mono
import io.github.szuszjan.rarelab.Page
import io.github.szuszjan.rarelab.hasSensor
import io.github.szuszjan.rarelab.now
import io.github.szuszjan.rarelab.rememberSensorValues
import kotlin.math.sqrt

val sensorDemos = listOf(
    Demo(
        "barometer", "Czujniki", "Barometr i wysokość",
        "Sensor.TYPE_PRESSURE · SensorManager.getAltitude()",
        "Ciśnienie atmosferyczne i wysokość. Ustaw punkt zero, zejdź piętro niżej i zobacz różnicę w metrach.",
    ) { Barometer() },
    Demo(
        "light_prox", "Czujniki", "Światło i zbliżeniowy",
        "TYPE_LIGHT · TYPE_PROXIMITY · Sensor.getMaximumRange()",
        "Natężenie światła w luksach oraz odległość od czujnika zbliżeniowego (często tylko 0 / max).",
    ) { LightProximity() },
    Demo(
        "compass", "Czujniki", "Kompas z wektora rotacji",
        "TYPE_ROTATION_VECTOR · getRotationMatrixFromVector() · getOrientation()",
        "Fuzja czujników z systemu zamiast ręcznego liczenia z magnetometru i akcelerometru. Plus siła pola magnetycznego.",
    ) { Compass() },
    Demo(
        "sensor_list", "Czujniki", "Wszystkie czujniki telefonu",
        "SensorManager.getSensorList(TYPE_ALL) · Sensor.getReportingMode()",
        "Pełna lista czujników z producentem, zasięgiem, rozdzielczością, poborem prądu i trybem raportowania.",
    ) { SensorList() },
    Demo(
        "trigger", "Czujniki", "Czujniki wyzwalane (one-shot)",
        "TriggerEventListener · requestTriggerSensor() · TYPE_SIGNIFICANT_MOTION",
        "Czujniki pracujące sprzętowo, bez budzenia procesora: istotny ruch, wykrycie ruchu i bezruchu. Po zdarzeniu trzeba je uzbroić ponownie.",
    ) { TriggerSensors() },
)

@Composable
private fun Barometer() {
    val v by rememberSensorValues(Sensor.TYPE_PRESSURE)
    var baseline by remember { mutableStateOf<Float?>(null) }
    val has = LocalContext.current.hasSensor(Sensor.TYPE_PRESSURE)
    Page {
        if (!has) {
            Text("Ten telefon nie ma barometru.")
        } else {
            val p = v?.get(0)
            Text(
                if (p == null) "Czekam na dane…" else "%.2f hPa".format(p),
                style = MaterialTheme.typography.displaySmall,
            )
            if (p != null) {
                KV(
                    listOf(
                        "Wysokość (atmosfera std.)" to "%.1f m".format(
                            SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, p),
                        ),
                        "Względem punktu zero" to (baseline?.let { "%.2f m".format(SensorManager.getAltitude(it, p)) } ?: "–"),
                    ),
                )
                Button(onClick = { baseline = p }) { Text("Ustaw punkt zero tutaj") }
            }
        }
    }
}

@Composable
private fun LightProximity() {
    val ctx = LocalContext.current
    val light by rememberSensorValues(Sensor.TYPE_LIGHT)
    val prox by rememberSensorValues(Sensor.TYPE_PROXIMITY)
    val sm = ctx.getSystemService(SensorManager::class.java)
    val maxRange = sm.getDefaultSensor(Sensor.TYPE_PROXIMITY)?.maximumRange
    Page {
        KV(
            listOf(
                "Światło" to (light?.let { "%.1f lx".format(it[0]) } ?: "brak danych / czujnika"),
                "Zbliżeniowy" to (prox?.let { "%.1f cm".format(it[0]) } ?: "brak danych / czujnika"),
                "Zasięg zbliżeniowego" to (maxRange?.let { "%.1f cm".format(it) } ?: "–"),
                "Przy uchu?" to (prox?.let { if (maxRange != null && it[0] < maxRange) "TAK" else "nie" } ?: "–"),
            ),
        )
        Text("Zasłoń górną część ekranu dłonią i obserwuj wartości.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Compass() {
    val rv by rememberSensorValues(Sensor.TYPE_ROTATION_VECTOR)
    val mag by rememberSensorValues(Sensor.TYPE_MAGNETIC_FIELD)
    val azimuth: Float? = rv?.let {
        val r = FloatArray(9)
        val o = FloatArray(3)
        SensorManager.getRotationMatrixFromVector(r, it)
        SensorManager.getOrientation(r, o)
        Math.toDegrees(o[0].toDouble()).toFloat()
    }
    val field = mag?.let { sqrt(it[0] * it[0] + it[1] * it[1] + it[2] * it[2]) }
    val needle = MaterialTheme.colorScheme.error
    val ring = MaterialTheme.colorScheme.outline
    val tail = MaterialTheme.colorScheme.onSurface
    Page {
        Canvas(Modifier.size(240.dp).align(Alignment.CenterHorizontally)) {
            val c = center
            val r = size.minDimension / 2 - 8f
            drawCircle(ring, r, c, style = Stroke(4f))
            rotate(-(azimuth ?: 0f), c) {
                val n = Path().apply {
                    moveTo(c.x, c.y - r)
                    lineTo(c.x - 18f, c.y)
                    lineTo(c.x + 18f, c.y)
                    close()
                }
                drawPath(n, needle)
                val s = Path().apply {
                    moveTo(c.x, c.y + r)
                    lineTo(c.x - 18f, c.y)
                    lineTo(c.x + 18f, c.y)
                    close()
                }
                drawPath(s, tail)
            }
            drawCircle(Color.Gray, 6f, Offset(c.x, c.y))
        }
        KV(
            listOf(
                "Azymut" to (azimuth?.let { "%.0f°".format((it + 360) % 360) } ?: "brak danych"),
                "Pole magnetyczne" to (field?.let { "%.1f µT".format(it) } ?: "brak danych"),
            ),
        )
        Text("Czerwona strzałka wskazuje północ magnetyczną (telefon trzymaj poziomo).", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SensorList() {
    InfoPage { ctx ->
        val sm = ctx.getSystemService(SensorManager::class.java)
        val list = sm.getSensorList(Sensor.TYPE_ALL)
        val rows = mutableListOf("Liczba czujników" to list.size.toString())
        list.forEach { sn ->
            rows += "## ${sn.name}" to ""
            rows += "typ" to "${sn.stringType} (${sn.type})"
            rows += "producent" to "${sn.vendor} v${sn.version}"
            rows += "zakres / rozdz." to "${sn.maximumRange} / ${sn.resolution}"
            rows += "pobór prądu" to "${sn.power} mA"
            rows += "min. opóźnienie" to "${sn.minDelay} µs"
            rows += "raportowanie" to when (sn.reportingMode) {
                Sensor.REPORTING_MODE_CONTINUOUS -> "ciągłe"
                Sensor.REPORTING_MODE_ON_CHANGE -> "przy zmianie"
                Sensor.REPORTING_MODE_ONE_SHOT -> "jednorazowe"
                Sensor.REPORTING_MODE_SPECIAL_TRIGGER -> "specjalny trigger"
                else -> "?"
            }
            rows += "wake-up / dynamiczny" to "${sn.isWakeUpSensor} / ${sn.isDynamicSensor}"
        }
        rows
    }
}

@Composable
private fun TriggerSensors() {
    val ctx = LocalContext.current
    val sm = remember { ctx.getSystemService(SensorManager::class.java) }
    val log = remember { mutableStateListOf<String>() }
    val armed = remember { mutableMapOf<Int, TriggerEventListener>() }
    val main = remember { Handler(Looper.getMainLooper()) }
    val types = listOf(
        Sensor.TYPE_SIGNIFICANT_MOTION to "Istotny ruch (spacer)",
        Sensor.TYPE_MOTION_DETECT to "Wykrycie ruchu",
        Sensor.TYPE_STATIONARY_DETECT to "Wykrycie bezruchu",
    )
    DisposableEffect(Unit) {
        onDispose {
            armed.forEach { (t, l) -> sm.getDefaultSensor(t)?.let { sm.cancelTriggerSensor(l, it) } }
        }
    }
    Page {
        types.forEach { (type, name) ->
            val sensor = sm.getDefaultSensor(type)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(name)
                    Text(sensor?.name ?: "brak czujnika", style = MaterialTheme.typography.bodySmall)
                }
                Button(enabled = sensor != null, onClick = {
                    val l = object : TriggerEventListener() {
                        override fun onTrigger(event: TriggerEvent) {
                            main.post { log.add(0, "${now()}  $name – wyzwolono") }
                        }
                    }
                    armed[type] = l
                    if (sm.requestTriggerSensor(l, sensor)) log.add(0, "${now()}  uzbrojono: $name")
                }) { Text("Uzbrój") }
            }
        }
        Text("Wyzwolenie jest jednorazowe – po zdarzeniu naciśnij „Uzbrój” ponownie.", style = MaterialTheme.typography.bodySmall)
        log.forEach { Mono(it) }
    }
}
