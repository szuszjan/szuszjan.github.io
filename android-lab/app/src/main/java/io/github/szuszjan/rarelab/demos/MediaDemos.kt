package io.github.szuszjan.rarelab.demos

import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaDrm
import android.media.ToneGenerator
import android.os.Build
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.szuszjan.rarelab.Demo
import io.github.szuszjan.rarelab.InfoPage
import io.github.szuszjan.rarelab.KV
import io.github.szuszjan.rarelab.Mono
import io.github.szuszjan.rarelab.Page
import io.github.szuszjan.rarelab.findActivity
import io.github.szuszjan.rarelab.s
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import android.graphics.Color as AColor

val mediaDemos = listOf(
    Demo(
        "codecs", "Multimedia", "Kodeki wideo i audio w układzie",
        "MediaCodecList(ALL_CODECS) · MediaCodecInfo.isHardwareAccelerated()",
        "Które kodeki (AV1, HEVC, VP9…) ma sprzętowo, a które tylko programowo. Pełna lista z filtrem.",
    ) { Codecs() },
    Demo(
        "drm", "Multimedia", "DRM: Widevine L1/L3, HDCP",
        "MediaDrm · isCryptoSchemeSupported() · getConnectedHdcpLevel()",
        "Jakie schematy DRM wspiera telefon, jaki poziom Widevine (L1 = HD w Netflixie) i jaki poziom HDCP ma podłączony ekran.",
        minSdk = 28,
    ) { Drm() },
    Demo(
        "tts", "Multimedia", "Silniki TTS i rozpoznawanie mowy",
        "TextToSpeech.getEngines() · getVoices() · SpeechRecognizer.isOnDeviceRecognitionAvailable()",
        "Zainstalowane silniki syntezy mowy, liczba głosów, wypowiedzenie tekstu w wybranym języku oraz dostępność rozpoznawania offline.",
    ) { Tts() },
    Demo(
        "dtmf", "Multimedia", "Tony DTMF i sygnały telefoniczne",
        "ToneGenerator · TONE_DTMF_* · TONE_SUP_* · TONE_CDMA_*",
        "Klawiatura generująca prawdziwe tony DTMF (też A–D, których nie ma w telefonach) i sygnały centrali: wolne, zajęte, oczekiwanie.",
    ) { Dtmf() },
    Demo(
        "synth", "Multimedia", "Theremin na AudioTrack (low latency)",
        "AudioTrack.Builder().setPerformanceMode(LOW_LATENCY) · ENCODING_PCM_FLOAT",
        "Przesuwaj palcem po polu: poziomo wysokość, pionowo głośność. Synteza w czasie rzeczywistym na ścieżce o niskim opóźnieniu.",
    ) { Synth() },
    Demo(
        "imgfmt", "Multimedia", "Formaty obrazu: WebP / PNG / JPEG",
        "Bitmap.CompressFormat.WEBP_LOSSY / WEBP_LOSSLESS · ImageDecoder",
        "Ten sam obraz zakodowany różnymi formatami: rozmiar pliku, czas kodowania i dekodowania przez ImageDecoder.",
        minSdk = 30,
    ) { ImageFormats() },
    Demo(
        "colorspace", "Multimedia", "Przestrzenie barw: Display P3, BT.2020",
        "android.graphics.ColorSpace · Color.convert() · Window.setColorMode()",
        "Porównanie czerwieni sRGB i Display P3, konwersje między przestrzeniami (liczby ujemne = poza gamutem) oraz włączenie trybu szerokiego gamutu.",
    ) { ColorSpacesDemo() },
    Demo(
        "agsl", "Multimedia", "Shader AGSL na GPU",
        "android.graphics.RuntimeShader · ShaderBrush · setFloatUniform()",
        "Animowana plazma napisana w AGSL (język shaderów Androida) i uruchomiona jako pędzel w Compose. Suwak zmienia gęstość wzoru.",
        minSdk = 33,
    ) { Agsl() },
)

// ───────────────────────── kodeki ─────────────────────────

@Composable
private fun Codecs() {
    val all = remember { MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.toList() }
    var q by remember { mutableStateOf("") }
    val shown = all.filter { c ->
        q.isBlank() || c.name.contains(q, true) || c.supportedTypes.any { it.contains(q, true) }
    }
    val mimes = listOf(
        "video/av01" to "AV1", "video/hevc" to "HEVC / H.265", "video/avc" to "H.264", "video/x-vnd.on2.vp9" to "VP9",
        "video/dolby-vision" to "Dolby Vision", "audio/opus" to "Opus", "audio/flac" to "FLAC", "audio/eac3" to "E-AC-3",
        "audio/ac4" to "AC-4", "image/vnd.android.heic" to "HEIC",
    )
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            KV(
                mimes.flatMap { (m, name) ->
                    val dec = all.filter { !it.isEncoder && it.supportedTypes.any { t -> t.equals(m, true) } }
                    val enc = all.filter { it.isEncoder && it.supportedTypes.any { t -> t.equals(m, true) } }
                    listOf(
                        name to "dekodery ${dec.size} (sprzętowe ${dec.count { it.isHardwareAccelerated }}), " +
                            "enkodery ${enc.size} (sprzętowe ${enc.count { it.isHardwareAccelerated }})",
                    )
                },
            )
        }
        item {
            OutlinedTextField(q, { q = it }, label = { Text("Filtr (np. av01, google, c2.qti)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("${shown.size} / ${all.size} kodeków", style = MaterialTheme.typography.bodySmall)
        }
        items(shown) { c ->
            Column {
                Mono(c.name)
                Text(
                    (if (c.isEncoder) "encoder" else "decoder") +
                        "  HW=${c.isHardwareAccelerated} SW=${c.isSoftwareOnly} vendor=${c.isVendor}\n" +
                        c.supportedTypes.joinToString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ───────────────────────── DRM ─────────────────────────

@Composable
private fun Drm() {
    InfoPage { _ ->
        val schemes = listOf(
            "Widevine" to "edef8ba9-79d6-4ace-a3c8-27dcd51d21ed",
            "ClearKey" to "e2719d58-a985-b3c9-781a-b030af78d30e",
            "PlayReady" to "9a04f079-9840-4286-ab92-e65be0885f95",
        )
        val rows = mutableListOf<Pair<String, String>>()
        schemes.forEach { (name, id) ->
            val uuid = UUID.fromString(id)
            rows += "## $name" to ""
            val supported = MediaDrm.isCryptoSchemeSupported(uuid)
            rows += "obsługiwany" to supported.toString()
            if (supported) {
                val drm = MediaDrm(uuid)
                try {
                    fun p(k: String) = s { drm.getPropertyString(k) }
                    rows += "dostawca / wersja" to "${p(MediaDrm.PROPERTY_VENDOR)} / ${p(MediaDrm.PROPERTY_VERSION)}"
                    rows += "poziom bezpieczeństwa" to p("securityLevel")
                    rows += "system ID" to p("systemId")
                    rows += "HDCP: podłączony / max" to s { "${drm.connectedHdcpLevel} / ${drm.maxHdcpLevel}  (2=1.x, 3=2.0, 4=2.1, 5=2.2, 6=2.3)" }
                    rows += "sesje: otwarte / max" to s { "${drm.openSessionCount} / ${drm.maxSessionCount}" }
                    rows += "OEMCrypto API" to p("oemCryptoApiVersion")
                } finally {
                    drm.close()
                }
            }
        }
        rows
    }
}

// ───────────────────────── TTS ─────────────────────────

@Composable
private fun Tts() {
    val ctx = LocalContext.current
    var ready by remember { mutableStateOf(false) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var text by remember { mutableStateOf("Cześć! Tu mówi silnik syntezy mowy Androida.") }
    var lang by remember { mutableStateOf("pl-PL") }
    var rate by remember { mutableFloatStateOf(1f) }
    var pitch by remember { mutableFloatStateOf(1f) }
    DisposableEffect(Unit) {
        val t = TextToSpeech(ctx) { status -> ready = status == TextToSpeech.SUCCESS }
        tts = t
        onDispose {
            t.stop()
            t.shutdown()
        }
    }
    Page {
        val t = tts
        if (!ready || t == null) {
            Text("Inicjalizacja silnika TTS… (jeśli to trwa: brak zainstalowanego silnika)")
        } else {
            val voices = remember(ready) { s { t.voices.size } }
            KV(
                listOf(
                    "domyślny silnik" to s { t.defaultEngine },
                    "silniki" to s { t.engines.joinToString { it.label } },
                    "liczba głosów" to voices,
                    "mowa offline (on-device)" to s { SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx) },
                    "rozpoznawanie mowy" to s { SpeechRecognizer.isRecognitionAvailable(ctx) },
                    "dostępność $lang" to s {
                        when (t.isLanguageAvailable(Locale.forLanguageTag(lang))) {
                            TextToSpeech.LANG_AVAILABLE -> "język"
                            TextToSpeech.LANG_COUNTRY_AVAILABLE -> "język + kraj"
                            TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE -> "język + kraj + wariant"
                            TextToSpeech.LANG_MISSING_DATA -> "brak danych głosu"
                            else -> "nieobsługiwany"
                        }
                    },
                ),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("pl-PL", "en-US", "de-DE", "ja-JP", "fr-FR").forEach { l ->
                    OutlinedButton(onClick = { lang = l }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text(l) }
                }
            }
            OutlinedTextField(text, { text = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Tekst") })
            Text("Tempo %.1f".format(rate))
            Slider(rate, { rate = it }, valueRange = 0.3f..2.5f)
            Text("Wysokość %.1f".format(pitch))
            Slider(pitch, { pitch = it }, valueRange = 0.3f..2f)
            Button(onClick = {
                t.language = Locale.forLanguageTag(lang)
                t.setSpeechRate(rate)
                t.setPitch(pitch)
                t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "demo")
            }) { Text("Powiedz") }
        }
    }
}

// ───────────────────────── DTMF ─────────────────────────

@Composable
private fun Dtmf() {
    val tg = remember { ToneGenerator(AudioManager.STREAM_DTMF, 80) }
    DisposableEffect(Unit) { onDispose { tg.release() } }
    val keys = listOf(
        listOf("1" to 1, "2" to 2, "3" to 3, "A" to ToneGenerator.TONE_DTMF_A),
        listOf("4" to 4, "5" to 5, "6" to 6, "B" to ToneGenerator.TONE_DTMF_B),
        listOf("7" to 7, "8" to 8, "9" to 9, "C" to ToneGenerator.TONE_DTMF_C),
        listOf("*" to ToneGenerator.TONE_DTMF_S, "0" to 0, "#" to ToneGenerator.TONE_DTMF_P, "D" to ToneGenerator.TONE_DTMF_D),
    )
    Page {
        keys.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (label, tone) ->
                    Button(onClick = { tg.startTone(tone, 180) }, modifier = Modifier.weight(1f)) { Text(label) }
                }
            }
        }
        Text("Sygnały centrali", style = MaterialTheme.typography.titleSmall)
        listOf(
            "Wolny (dial)" to ToneGenerator.TONE_SUP_DIAL,
            "Zajęty" to ToneGenerator.TONE_SUP_BUSY,
            "Dzwonienie (ringback)" to ToneGenerator.TONE_SUP_RINGTONE,
            "Połączenie oczekujące" to ToneGenerator.TONE_SUP_CALL_WAITING,
            "Potwierdzenie" to ToneGenerator.TONE_PROP_ACK,
            "Odmowa" to ToneGenerator.TONE_PROP_NACK,
            "Alarm CDMA (SOS)" to ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK,
        ).forEach { (n, t) ->
            OutlinedButton(onClick = { tg.startTone(t, 1200) }, modifier = Modifier.fillMaxWidth()) { Text(n) }
        }
        OutlinedButton(onClick = { tg.stopTone() }) { Text("Stop") }
    }
}

// ───────────────────────── synteza ─────────────────────────

private class SynthEngine {
    @Volatile var freq = 440.0
    @Volatile var amp = 0f
    @Volatile private var run = false
    private var thread: Thread? = null
    var track: AudioTrack? = null

    fun start() {
        val rate = 48000
        val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(minBuf)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = t
        t.play()
        run = true
        thread = Thread {
            val buf = FloatArray(240)
            var phase = 0.0
            var a = 0f
            while (run) {
                val inc = 2 * PI * freq / rate
                val target = amp
                for (i in buf.indices) {
                    a += (target - a) * 0.003f
                    buf[i] = (sin(phase) * a).toFloat()
                    phase += inc
                    if (phase > 2 * PI) phase -= 2 * PI
                }
                t.write(buf, 0, buf.size, AudioTrack.WRITE_BLOCKING)
            }
        }.also { it.start() }
    }

    fun stop() {
        run = false
        thread?.join(500)
        track?.run {
            try {
                stop()
            } catch (_: Throwable) {
            }
            release()
        }
        track = null
    }
}

@Composable
private fun Synth() {
    val engine = remember { SynthEngine() }
    var hz by remember { mutableIntStateOf(0) }
    var info by remember { mutableStateOf("") }
    DisposableEffect(Unit) {
        engine.start()
        onDispose { engine.stop() }
    }
    LaunchedEffect(Unit) {
        while (true) {
            val t = engine.track
            if (t != null) {
                info = "bufor ${t.bufferSizeInFrames} ramek (pojemność ${t.bufferCapacityInFrames})\n" +
                    "underruny ${t.underrunCount}, tryb wydajności ${t.performanceMode} (1 = LOW_LATENCY)\n" +
                    "częstotliwość ${t.sampleRate} Hz, kanały ${t.channelCount}"
            }
            delay(500)
        }
    }
    Page {
        Text(if (hz == 0) "Dotknij pola" else "$hz Hz", style = MaterialTheme.typography.displaySmall)
        Box(
            Modifier
                .fillMaxWidth()
                .height(280.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val p = ev.changes.first()
                            if (p.pressed) {
                                val fx = (p.position.x / size.width).coerceIn(0f, 1f)
                                val fy = (p.position.y / size.height).coerceIn(0f, 1f)
                                engine.freq = 110.0 * 2.0.pow(fx * 4.0)
                                engine.amp = (1f - fy) * 0.6f
                                hz = engine.freq.toInt()
                            } else {
                                engine.amp = 0f
                                hz = 0
                            }
                            ev.changes.forEach { it.consume() }
                        }
                    }
                },
        )
        Mono(info)
    }
}

// ───────────────────────── formaty obrazów ─────────────────────────

private fun testBitmap(): Bitmap {
    val bmp = Bitmap.createBitmap(768, 768, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.shader = LinearGradient(0f, 0f, 768f, 768f, AColor.rgb(255, 94, 98), AColor.rgb(72, 85, 255), Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, 768f, 768f, p)
    p.shader = null
    val rnd = java.util.Random(7)
    repeat(120) {
        p.color = AColor.argb(120, rnd.nextInt(256), rnd.nextInt(256), rnd.nextInt(256))
        c.drawCircle(rnd.nextFloat() * 768, rnd.nextFloat() * 768, 10f + rnd.nextFloat() * 70, p)
    }
    return bmp
}

@Composable
private fun ImageFormats() {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    Page {
        Button(enabled = !busy, onClick = {
            busy = true
            scope.launch {
                rows = withContext(Dispatchers.Default) {
                    val bmp = testBitmap()
                    val fmts = listOf(
                        Triple("PNG (bezstratny)", Bitmap.CompressFormat.PNG, 100),
                        Triple("JPEG q80", Bitmap.CompressFormat.JPEG, 80),
                        Triple("WebP lossy q80", Bitmap.CompressFormat.WEBP_LOSSY, 80),
                        Triple("WebP lossy q40", Bitmap.CompressFormat.WEBP_LOSSY, 40),
                        Triple("WebP lossless", Bitmap.CompressFormat.WEBP_LOSSLESS, 100),
                    )
                    fmts.map { (name, f, q) ->
                        try {
                            val out = ByteArrayOutputStream()
                            val t0 = System.nanoTime()
                            bmp.compress(f, q, out)
                            val t1 = System.nanoTime()
                            val bytes = out.toByteArray()
                            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes)))
                            val t2 = System.nanoTime()
                            name to "%d KB  | kodowanie %d ms | dekodowanie %d ms".format(bytes.size / 1024, (t1 - t0) / 1_000_000, (t2 - t1) / 1_000_000)
                        } catch (t: Throwable) {
                            name to "błąd: ${t.javaClass.simpleName}"
                        }
                    }
                }
                busy = false
            }
        }) { Text(if (busy) "Liczę…" else "Zakoduj obraz 768×768") }
        if (rows.isNotEmpty()) KV(rows)
    }
}

// ───────────────────────── przestrzenie barw ─────────────────────────

@Composable
private fun ColorSpacesDemo() {
    val ctx = LocalContext.current
    var mode by remember { mutableIntStateOf(ctx.findActivity()?.window?.colorMode ?: 0) }
    DisposableEffect(Unit) { onDispose { ctx.findActivity()?.window?.colorMode = ActivityInfo.COLOR_MODE_DEFAULT } }
    val srgb = ColorSpace.get(ColorSpace.Named.SRGB)
    val p3 = ColorSpace.get(ColorSpace.Named.DISPLAY_P3)
    val p3Red = AColor.valueOf(1f, 0f, 0f, 1f, p3).convert(srgb)
    val srgbRedInP3 = AColor.valueOf(1f, 0f, 0f, 1f, srgb).convert(p3)
    Page {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth().height(90.dp).background(Color(1f, 0f, 0f, 1f, ColorSpaces.Srgb)))
                Text("sRGB (1, 0, 0)")
            }
            Column(Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth().height(90.dp).background(Color(1f, 0f, 0f, 1f, ColorSpaces.DisplayP3)))
                Text("Display P3 (1, 0, 0)")
            }
        }
        Text(
            "Na ekranie z szerokim gamutem prawy kwadrat jest wyraźnie bardziej nasycony. Zwykle potrzebny jest tryb szerokiego gamutu okna:",
            style = MaterialTheme.typography.bodySmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { ctx.findActivity()?.window?.colorMode = ActivityInfo.COLOR_MODE_DEFAULT; mode = 0 }) { Text("DEFAULT") }
            OutlinedButton(onClick = { ctx.findActivity()?.window?.colorMode = ActivityInfo.COLOR_MODE_WIDE_COLOR_GAMUT; mode = 1 }) { Text("WIDE") }
            OutlinedButton(onClick = { ctx.findActivity()?.window?.colorMode = ActivityInfo.COLOR_MODE_HDR; mode = 2 }) { Text("HDR") }
        }
        KV(
            listOf(
                "tryb okna" to ctx.findActivity()?.window?.colorMode.toString() + " (wybrane: $mode)",
                "P3 (1,0,0) → sRGB" to "%.3f, %.3f, %.3f".format(p3Red.red(), p3Red.green(), p3Red.blue()),
                "sRGB (1,0,0) → P3" to "%.3f, %.3f, %.3f".format(srgbRedInP3.red(), srgbRedInP3.green(), srgbRedInP3.blue()),
                "## Wszystkie nazwane przestrzenie" to "",
            ) + ColorSpace.Named.values().map { n ->
                val cs = ColorSpace.get(n)
                n.name to "${cs.model} ${if (cs.isWideGamut) "wide" else ""} [${"%.2f".format(cs.getMinValue(0))}…${"%.2f".format(cs.getMaxValue(0))}]"
            },
        )
    }
}

// ───────────────────────── AGSL ─────────────────────────

private const val PLASMA = """
uniform float2 res;
uniform float t;
uniform float scale;
half4 main(float2 fc) {
    float2 p = (fc / res - 0.5) * float2(res.x / res.y, 1.0) * scale;
    float v = sin(p.x + t) + sin(p.y * 1.3 + t * 1.1) + sin((p.x + p.y) * 0.7 + t * 0.7) + sin(length(p) * 2.0 - t * 1.5);
    half3 c = half3(0.5 + 0.5 * sin(v), 0.5 + 0.5 * sin(v + 2.1), 0.5 + 0.5 * sin(v + 4.2));
    return half4(c, 1.0);
}
"""

@Composable
private fun Agsl() {
    var time by remember { mutableFloatStateOf(0f) }
    var scale by remember { mutableFloatStateOf(6f) }
    val shader = remember { RuntimeShader(PLASMA) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            androidx.compose.runtime.withFrameNanos { n ->
                if (last != 0L) time += (n - last) / 1e9f
                last = n
            }
        }
    }
    Page {
        Canvas(Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(16.dp))) {
            shader.setFloatUniform("res", size.width, size.height)
            shader.setFloatUniform("t", time)
            shader.setFloatUniform("scale", scale)
            drawRect(ShaderBrush(shader), size = Size(size.width, size.height))
        }
        Text("Gęstość wzoru: %.1f".format(scale))
        Slider(scale, { scale = it }, valueRange = 2f..20f)
        Mono(PLASMA.trim())
    }
}
