package io.github.szuszjan.rarelab

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Jedno demo = jeden ekran z rzadko używanym API. */
data class Demo(
    val id: String,
    val category: String,
    val title: String,
    val api: String,
    val desc: String,
    val minSdk: Int = 26,
    val content: @Composable () -> Unit,
)

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** Wywołuje blok i zamienia wynik / wyjątek na tekst – większość API tu jest opcjonalna. */
inline fun s(block: () -> Any?): String = try {
    when (val v = block()) {
        null -> "–"
        is Boolean -> if (v) "tak" else "nie"
        is FloatArray -> v.joinToString(", ")
        is IntArray -> v.joinToString(", ")
        is LongArray -> v.joinToString(", ")
        is Array<*> -> v.joinToString(", ")
        is Float -> "%.3f".format(v)
        else -> v.toString()
    }
} catch (t: Throwable) {
    "– (${t.javaClass.simpleName})"
}

fun now(): String = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

@Composable
fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
fun Mono(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 18.sp)
}

@Composable
fun Section(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 8.dp),
    )
}

/** Wiersze "klucz → wartość"; klucz zaczynający się od "## " to nagłówek sekcji. */
@Composable
fun KV(rows: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { (k, v) ->
            if (k.startsWith("## ")) {
                Section(k.removePrefix("## "))
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        k,
                        Modifier.weight(0.45f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        v,
                        Modifier.weight(0.55f),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                    )
                }
            }
        }
    }
}

/** Ekran z tabelą informacji, opcjonalnie odświeżany co [autoRefreshMs]. */
@Composable
fun InfoPage(
    autoRefreshMs: Long = 0,
    intro: String? = null,
    build: (Context) -> List<Pair<String, String>>,
) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    if (autoRefreshMs > 0) {
        LaunchedEffect(Unit) {
            while (true) {
                delay(autoRefreshMs)
                tick++
            }
        }
    }
    val rows = remember(tick) {
        try {
            build(ctx)
        } catch (t: Throwable) {
            listOf("Błąd" to (t.javaClass.simpleName + ": " + t.message))
        }
    }
    Page {
        if (intro != null) Text(intro, style = MaterialTheme.typography.bodyMedium)
        KV(rows)
        if (autoRefreshMs == 0L) OutlinedButton(onClick = { tick++ }) { Text("Odśwież") }
    }
}

@Composable
fun rememberSensorValues(type: Int, delay: Int = SensorManager.SENSOR_DELAY_UI): State<FloatArray?> {
    val ctx = LocalContext.current
    val state = remember(type) { mutableStateOf<FloatArray?>(null) }
    DisposableEffect(type) {
        val sm = ctx.getSystemService(SensorManager::class.java)
        val sensor = sm.getDefaultSensor(type)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                state.value = e.values.clone()
            }

            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (sensor != null) sm.registerListener(l, sensor, delay)
        onDispose { sm.unregisterListener(l) }
    }
    return state
}

fun Context.hasSensor(type: Int): Boolean =
    getSystemService(SensorManager::class.java).getDefaultSensor(type) != null
