package io.github.szuszjan.rarelab.demos

import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.PointF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Rational
import android.view.FrameMetrics
import android.view.MotionEvent
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.view.textclassifier.TextClassificationManager
import android.view.textclassifier.TextLinks
import android.widget.TextView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.szuszjan.rarelab.Demo
import io.github.szuszjan.rarelab.InfoPage
import io.github.szuszjan.rarelab.KV
import io.github.szuszjan.rarelab.Mono
import io.github.szuszjan.rarelab.Page
import io.github.szuszjan.rarelab.findActivity
import io.github.szuszjan.rarelab.s
import java.util.Date
import java.util.Locale
import android.graphics.Color as AColor

val uiDemos = listOf(
    Demo(
        "textclf", "Grafika, tekst i wejście", "Inteligentne rozpoznawanie tekstu",
        "TextClassificationManager · TextClassifier.generateLinks() · TextLinks",
        "To samo, co robi „Smart Linkify” w menu zaznaczania: system sam wykrywa telefony, adresy, e-maile, daty, loty i IBAN-y w zwykłym tekście. Wyniki zależą od modeli na telefonie.",
        minSdk = 28,
    ) { TextClassifierDemo() },
    Demo(
        "icu", "Grafika, tekst i wejście", "ICU: liczby, listy, jednostki, liczba mnoga",
        "android.icu.text.CompactDecimalFormat · NumberFormat · ListFormatter · MeasureFormat · PluralRules · Transliterator",
        "Biblioteka ICU jest wbudowana w Androida. Liczby w skrócie i w obcych systemach cyfr, poprawne listy, jednostki, reguły liczby mnogiej i transliteracja pism.",
        minSdk = 24,
    ) { IcuDemo() },
    Demo(
        "calendars", "Grafika, tekst i wejście", "Dzisiaj w kalendarzach świata",
        "android.icu.text.DateFormat · ULocale(\"pl@calendar=hebrew\")",
        "Dzisiejsza data w kalendarzach: hebrajskim, islamskim, chińskim, japońskim, perskim, buddyjskim, koptyjskim, etiopskim i indyjskim.",
        minSdk = 24,
    ) { Calendars() },
    Demo(
        "fonts", "Grafika, tekst i wejście", "OpenType i czcionki zmienne",
        "TextStyle.fontFeatureSettings · TextView.setFontVariationSettings() · FontWeight(1..1000)",
        "Włączanie funkcji OpenType (tnum, smcp, frac…) i płynna zmiana grubości. Efekt zależy od czcionki systemowej telefonu.",
    ) { Fonts() },
    Demo(
        "glyphs", "Grafika, tekst i wejście", "Jakie emoji i pisma zna ten telefon?",
        "Paint.hasGlyph() · UCharacter.getUnicodeVersion()",
        "Sprawdza, czy czcionka systemowa ma glify dla emoji z kolejnych wersji Unicode i dla rzadkich pism (hieroglify, klinowe, runy).",
        minSdk = 24,
    ) { Glyphs() },
    Demo(
        "pointers", "Grafika, tekst i wejście", "Kursory myszy (21 typów)",
        "PointerIcon.getSystemIcon() · PointerIcon.create(bitmap) · Modifier.pointerHoverIcon",
        "Podłącz mysz, trackpad (lub użyj DeX / ChromeOS / emulatora) i najedź na kafelki. Ostatni ma kursor narysowany z bitmapy.",
        minSdk = 24,
    ) { Pointers() },
    Demo(
        "touch", "Grafika, tekst i wejście", "Inspektor dotyku i rysika",
        "MotionEvent: getToolType · getPressure · getTouchMajor · getClassification · getHistorySize",
        "Na żywo wszystko, co Android wie o dotyku: nacisk, rozmiar palca, typ narzędzia, orientacja, tilt rysika, klasyfikacja gestu, mysz i kółko.",
        minSdk = 29,
    ) { TouchInspector() },
    Demo(
        "insets", "Grafika, tekst i wejście", "Insety, wycięcia i zaokrąglone rogi",
        "WindowInsets.Type · getRoundedCorner() · DisplayCutout · WindowMetrics · Configuration",
        "Wszystkie rodzaje insetów, promienie rogów ekranu, wycięcie kamery, metryki okna i pełna konfiguracja (fontScale, uiMode, HDR…).",
        minSdk = 31,
    ) { Insets() },
    Demo(
        "window", "Grafika, tekst i wejście", "Sztuczki okna: jasność, PiP, HDR",
        "Window.setHideOverlayWindows() · enterPictureInPictureMode() · setColorMode() · preferredRefreshRate",
        "Jasność tylko dla tej aplikacji, blokada wygaszania, preferowane odświeżanie, ukrywanie nakładek innych aplikacji, tryb immersyjny i obraz w obrazie.",
        minSdk = 31,
    ) { WindowTricks() },
    Demo(
        "frames", "Grafika, tekst i wejście", "Mierniki klatek (jank)",
        "Window.addOnFrameMetricsAvailableListener() · FrameMetrics.TOTAL_DURATION",
        "Czasy renderowania każdej klatki w czasie rzeczywistym. Wstrzyknij opóźnienie i zobacz czerwony słupek ponad progiem 16,7 ms.",
        minSdk = 26,
    ) { Frames() },
)

// ───────────────────────── TextClassifier ─────────────────────────

@Composable
private fun TextClassifierDemo() {
    val ctx = LocalContext.current
    var text by remember {
        mutableStateOf(
            "Zadzwoń pod 600 123 456 lub napisz na jan.kowalski@example.com. Spotkanie: ul. Marszałkowska 1, " +
                "Warszawa, jutro o 17:30. Strona https://example.com, lot LO3910, IBAN PL61 1090 1014 0000 0712 1981 2874.",
        )
    }
    var rows by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    Page {
        OutlinedTextField(text, { text = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Tekst do analizy") })
        Button(enabled = !busy, onClick = {
            busy = true
            val main = Handler(Looper.getMainLooper())
            Thread {
                val result = try {
                    val tc = ctx.getSystemService(TextClassificationManager::class.java).textClassifier
                    val links = tc.generateLinks(TextLinks.Request.Builder(text).build())
                    listOf("klasyfikator" to tc.javaClass.simpleName, "znalezione fragmenty" to links.links.size.toString()) +
                        links.links.map { l ->
                            text.substring(l.start, l.end) to (0 until l.entityCount).joinToString { i ->
                                val e = l.getEntity(i)
                                "$e %.2f".format(l.getConfidenceScore(e))
                            }
                        }
                } catch (t: Throwable) {
                    listOf("błąd" to "${t.javaClass.simpleName}: ${t.message}")
                }
                main.post { rows = result; busy = false }
            }.start()
        }) { Text(if (busy) "Analizuję…" else "Analizuj") }
        if (rows.isNotEmpty()) KV(rows)
    }
}

// ───────────────────────── ICU ─────────────────────────

@Composable
private fun IcuDemo() {
    var tag by remember { mutableStateOf("pl") }
    var number by remember { mutableStateOf("1234567") }
    var translit by remember { mutableStateOf("Łódź, Żółć, Привіт світ, 東京タワー, ελληνικά") }
    val loc = Locale.forLanguageTag(tag)
    Page {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("pl", "en", "de", "ru", "ar", "ja").forEach { l ->
                FilterChip(selected = tag == l, onClick = { tag = l }, label = { Text(l) })
            }
        }
        OutlinedTextField(number, { number = it.filter { c -> c.isDigit() }.take(12) }, label = { Text("Liczba") }, singleLine = true)
        KV(
            listOf(
                "## Liczby i listy ($tag)" to "",
                "skrót (1,2 mln)" to s {
                    android.icu.text.CompactDecimalFormat.getInstance(loc, android.icu.text.CompactDecimalFormat.CompactStyle.SHORT).format(number.toLongOrNull() ?: 0L)
                },
                "pełny skrót" to s {
                    android.icu.text.CompactDecimalFormat.getInstance(loc, android.icu.text.CompactDecimalFormat.CompactStyle.LONG).format(number.toLongOrNull() ?: 0L)
                },
                "waluta (EUR)" to s {
                    android.icu.text.NumberFormat.getCurrencyInstance(loc).apply { currency = android.icu.util.Currency.getInstance("EUR") }.format(number.toLongOrNull() ?: 0L)
                },
                "cyfry arabskie (arab)" to s {
                    android.icu.text.NumberFormat.getInstance(android.icu.util.ULocale("$tag@numbers=arab")).format(number.toLongOrNull() ?: 0L)
                },
                "cyfry dewanagari (deva)" to s {
                    android.icu.text.NumberFormat.getInstance(android.icu.util.ULocale("$tag@numbers=deva")).format(number.toLongOrNull() ?: 0L)
                },
                "cyfry chińskie (hanidec)" to s {
                    android.icu.text.NumberFormat.getInstance(android.icu.util.ULocale("$tag@numbers=hanidec")).format(number.toLongOrNull() ?: 0L)
                },
                "lista" to s { android.icu.text.ListFormatter.getInstance(loc).format(listOf("jabłka", "gruszki", "śliwki")) },
                "## Jednostki" to "",
                "5,5 km" to s {
                    android.icu.text.MeasureFormat.getInstance(loc, android.icu.text.MeasureFormat.FormatWidth.WIDE)
                        .format(android.icu.util.Measure(5.5, android.icu.util.MeasureUnit.KILOMETER))
                },
                "90 km/h" to s {
                    android.icu.text.MeasureFormat.getInstance(loc, android.icu.text.MeasureFormat.FormatWidth.NARROW)
                        .format(android.icu.util.Measure(90, android.icu.util.MeasureUnit.KILOMETER_PER_HOUR))
                },
                "za 3 dni" to s {
                    android.icu.text.RelativeDateTimeFormatter.getInstance(loc).format(
                        3.0,
                        android.icu.text.RelativeDateTimeFormatter.Direction.NEXT,
                        android.icu.text.RelativeDateTimeFormatter.RelativeUnit.DAYS,
                    )
                },
                "2 godziny temu" to s {
                    android.icu.text.RelativeDateTimeFormatter.getInstance(loc).format(
                        2.0,
                        android.icu.text.RelativeDateTimeFormatter.Direction.LAST,
                        android.icu.text.RelativeDateTimeFormatter.RelativeUnit.HOURS,
                    )
                },
                "## Liczba mnoga: kategoria dla n" to "",
            ) + listOf(0, 1, 2, 5, 12, 22, 25, 1.5).map { n ->
                "n = $n" to s { android.icu.text.PluralRules.forLocale(loc).select(n.toDouble()) }
            },
        )
        OutlinedTextField(translit, { translit = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Tekst do transliteracji") })
        KV(
            listOf(
                "## Transliterator" to "",
                "do ASCII" to s { android.icu.text.Transliterator.getInstance("Any-Latin; Latin-ASCII").transliterate(translit) },
                "do łaciny" to s { android.icu.text.Transliterator.getInstance("Any-Latin").transliterate(translit) },
                "bez akcentów" to s { android.icu.text.Transliterator.getInstance("NFD; [:Nonspacing Mark:] Remove; NFC").transliterate(translit) },
                "nazwy znaków" to s { android.icu.text.Transliterator.getInstance("Any-Name").transliterate(translit.take(6)) },
                "wersja Unicode / ICU" to s { "${android.icu.lang.UCharacter.getUnicodeVersion()} / ${android.icu.util.VersionInfo.ICU_VERSION}" },
            ),
        )
    }
}

// ───────────────────────── kalendarze ─────────────────────────

@Composable
private fun Calendars() {
    InfoPage { _ ->
        val names = listOf(
            "gregorian" to "gregoriański", "hebrew" to "hebrajski", "islamic" to "islamski", "islamic-civil" to "islamski (cywilny)",
            "chinese" to "chiński", "japanese" to "japoński (ery)", "persian" to "perski", "buddhist" to "buddyjski",
            "coptic" to "koptyjski", "ethiopic" to "etiopski", "indian" to "indyjski", "roc" to "Republiki Chińskiej",
        )
        val d = Date()
        names.map { (id, label) ->
            label to s {
                android.icu.text.DateFormat.getDateInstance(
                    android.icu.text.DateFormat.FULL,
                    android.icu.util.ULocale("pl@calendar=$id"),
                ).format(d)
            }
        }
    }
}

// ───────────────────────── czcionki ─────────────────────────

@Composable
private fun Fonts() {
    val feats = listOf("tnum", "onum", "smcp", "c2sc", "frac", "liga", "ss01", "zero")
    var active by remember { mutableStateOf(setOf("tnum")) }
    var weight by remember { mutableFloatStateOf(400f) }
    var width by remember { mutableFloatStateOf(100f) }
    var varOk by remember { mutableStateOf<Boolean?>(null) }
    Page {
        Text("Funkcje OpenType", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            feats.take(4).forEach { f ->
                FilterChip(selected = f in active, onClick = { active = if (f in active) active - f else active + f }, label = { Text(f) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            feats.drop(4).forEach { f ->
                FilterChip(selected = f in active, onClick = { active = if (f in active) active - f else active + f }, label = { Text(f) })
            }
        }
        val style = TextStyle(fontSize = 26.sp, fontFeatureSettings = active.joinToString(", "))
        Text("1111 0000 8888\n1/2 3/4 ffi fl Hello World\n0123456789", style = style)
        Text("fontFeatureSettings = \"${active.joinToString(", ")}\"", style = MaterialTheme.typography.bodySmall)
        Text("Grubość (FontWeight 1–1000): ${weight.toInt()}", style = MaterialTheme.typography.titleSmall)
        Slider(weight, { weight = it }, valueRange = 1f..1000f)
        Text("Rotate Compose Text", fontSize = 34.sp, fontWeight = FontWeight(weight.toInt()))
        Text("Szerokość (oś 'wdth'): ${width.toInt()} – przez TextView.setFontVariationSettings", style = MaterialTheme.typography.titleSmall)
        Slider(width, { width = it }, valueRange = 25f..151f)
        val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
        AndroidView(
            factory = { c -> TextView(c).apply { textSize = 30f; text = "Variable Font Axes"; setTextColor(textColor) } },
            update = { tv ->
                varOk = tv.setFontVariationSettings("'wght' ${weight.toInt()}, 'wdth' ${width.toInt()}")
            },
        )
        Text(
            "Czcionka zmienna wspierana: ${varOk ?: "?"}. Jeśli „nie” lub nic się nie zmienia, systemowa czcionka tego telefonu nie ma osi zmiennych.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

// ───────────────────────── glify ─────────────────────────

@Composable
private fun Glyphs() {
    val paint = remember { Paint() }
    var custom by remember { mutableStateOf("🫨") }
    val tests = listOf(
        "Emoji 12.0 – ziewająca twarz" to "🥱", "Emoji 13.0 – łza radości z uśmiechem" to "🥲", "Emoji 13.1 – westchnienie (ZWJ)" to "😮‍💨",
        "Emoji 14.0 – roztapiająca się twarz" to "🫠", "Emoji 15.0 – trzęsąca się twarz" to "🫨", "Emoji 15.1 – kiwanie głową (ZWJ)" to "🙂‍↔️",
        "Emoji 16.0 – twarz z workami pod oczami" to "🫩", "Emoji 16.0 – odcisk palca" to "🫆",
        "Hieroglify egipskie" to "𓂀", "Pismo klinowe" to "𒀀", "Runy" to "ᚠᚢᚦ", "Jawajskie" to "ꦲꦤꦕꦫꦏ", "Multiocular O" to "ꙮ",
    )
    Page {
        KV(listOf("Unicode w ICU" to s { android.icu.lang.UCharacter.getUnicodeVersion().toString() }, "Android API" to Build.VERSION.SDK_INT.toString()))
        OutlinedTextField(custom, { custom = it }, label = { Text("Własny znak do sprawdzenia") }, singleLine = true)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(custom, fontSize = 32.sp)
            Text(if (paint.hasGlyph(custom)) "ma glif ✓" else "BRAK glifu ✗")
        }
        tests.forEach { (label, g) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(g, fontSize = 28.sp, modifier = Modifier.size(64.dp))
                Column {
                    Text(label, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (paint.hasGlyph(g)) "hasGlyph = true" else "hasGlyph = false (tofu)",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (paint.hasGlyph(g)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

// ───────────────────────── kursory ─────────────────────────

@Composable
private fun Pointers() {
    val ctx = LocalContext.current
    val types = listOf(
        "ARROW" to android.view.PointerIcon.TYPE_ARROW, "CONTEXT_MENU" to android.view.PointerIcon.TYPE_CONTEXT_MENU,
        "HAND" to android.view.PointerIcon.TYPE_HAND, "HELP" to android.view.PointerIcon.TYPE_HELP,
        "WAIT" to android.view.PointerIcon.TYPE_WAIT, "CELL" to android.view.PointerIcon.TYPE_CELL,
        "CROSSHAIR" to android.view.PointerIcon.TYPE_CROSSHAIR, "TEXT" to android.view.PointerIcon.TYPE_TEXT,
        "VERTICAL_TEXT" to android.view.PointerIcon.TYPE_VERTICAL_TEXT, "ALIAS" to android.view.PointerIcon.TYPE_ALIAS,
        "COPY" to android.view.PointerIcon.TYPE_COPY, "NO_DROP" to android.view.PointerIcon.TYPE_NO_DROP,
        "ALL_SCROLL" to android.view.PointerIcon.TYPE_ALL_SCROLL, "H_DOUBLE_ARROW" to android.view.PointerIcon.TYPE_HORIZONTAL_DOUBLE_ARROW,
        "V_DOUBLE_ARROW" to android.view.PointerIcon.TYPE_VERTICAL_DOUBLE_ARROW,
        "TOP_RIGHT_DIAG" to android.view.PointerIcon.TYPE_TOP_RIGHT_DIAGONAL_DOUBLE_ARROW,
        "TOP_LEFT_DIAG" to android.view.PointerIcon.TYPE_TOP_LEFT_DIAGONAL_DOUBLE_ARROW,
        "ZOOM_IN" to android.view.PointerIcon.TYPE_ZOOM_IN, "ZOOM_OUT" to android.view.PointerIcon.TYPE_ZOOM_OUT,
        "GRAB" to android.view.PointerIcon.TYPE_GRAB, "GRABBING" to android.view.PointerIcon.TYPE_GRABBING,
    )
    val custom = remember {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = AColor.rgb(255, 87, 34)
        c.drawCircle(32f, 32f, 28f, p)
        p.color = AColor.WHITE
        c.drawCircle(32f, 32f, 10f, p)
        android.view.PointerIcon.create(bmp, 32f, 32f)
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(types) { (name, type) ->
            Box(
                Modifier
                    .height(64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .pointerHoverIcon(PointerIcon(android.view.PointerIcon.getSystemIcon(ctx, type))),
                contentAlignment = Alignment.Center,
            ) { Text(name, fontSize = 12.sp) }
        }
        item {
            Box(
                Modifier
                    .height(64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.tertiaryContainer)
                    .pointerHoverIcon(PointerIcon(custom)),
                contentAlignment = Alignment.Center,
            ) { Text("WŁASNY (bitmapa)", fontSize = 12.sp) }
        }
    }
}

// ───────────────────────── dotyk ─────────────────────────

private class TouchPadView(ctx: Context, val report: (String) -> Unit) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pts = mutableMapOf<Int, Triple<Float, Float, Float>>() // x, y, promień
    private val trail = ArrayList<PointF>()

    private fun toolName(t: Int) = when (t) {
        MotionEvent.TOOL_TYPE_FINGER -> "palec"
        MotionEvent.TOOL_TYPE_STYLUS -> "rysik"
        MotionEvent.TOOL_TYPE_MOUSE -> "mysz"
        MotionEvent.TOOL_TYPE_ERASER -> "gumka"
        else -> "typ $t"
    }

    private fun describe(e: MotionEvent): String {
        val sb = StringBuilder()
        sb.append("${MotionEvent.actionToString(e.action)}  wskaźniki=${e.pointerCount}  historia=${e.historySize}\n")
        sb.append("klasyfikacja=${when (e.classification) {
            MotionEvent.CLASSIFICATION_AMBIGUOUS_GESTURE -> "AMBIGUOUS"
            MotionEvent.CLASSIFICATION_DEEP_PRESS -> "DEEP_PRESS"
            else -> "NONE"
        }}  przyciski=${e.buttonState}\n")
        for (i in 0 until e.pointerCount) {
            sb.append(
                "#${e.getPointerId(i)} ${toolName(e.getToolType(i))}: nacisk=%.2f rozmiar=%.2f major=%.0f minor=%.0f orient=%.2f tilt=%.2f dist=%.2f\n".format(
                    e.getPressure(i), e.getSize(i), e.getTouchMajor(i), e.getTouchMinor(i), e.getOrientation(i),
                    e.getAxisValue(MotionEvent.AXIS_TILT, i), e.getAxisValue(MotionEvent.AXIS_DISTANCE, i),
                ),
            )
        }
        val v = e.getAxisValue(MotionEvent.AXIS_VSCROLL)
        val h = e.getAxisValue(MotionEvent.AXIS_HSCROLL)
        if (v != 0f || h != 0f) sb.append("kółko: pion=$v poziom=$h\n")
        return sb.toString()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        pts.clear()
        if (e.actionMasked != MotionEvent.ACTION_UP && e.actionMasked != MotionEvent.ACTION_CANCEL) {
            for (i in 0 until e.pointerCount) pts[e.getPointerId(i)] = Triple(e.getX(i), e.getY(i), 20f + e.getTouchMajor(i) / 2)
            trail.add(PointF(e.x, e.y))
            if (trail.size > 120) trail.removeAt(0)
        } else trail.clear()
        report(describe(e))
        invalidate()
        return true
    }

    override fun onGenericMotionEvent(e: MotionEvent): Boolean {
        report(describe(e))
        return true
    }

    override fun onDraw(c: AndroidCanvas) {
        paint.style = Paint.Style.FILL
        paint.color = AColor.argb(40, 128, 128, 128)
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.color = AColor.argb(120, 255, 87, 34)
        trail.forEach { c.drawCircle(it.x, it.y, 6f, paint) }
        paint.color = AColor.argb(160, 33, 150, 243)
        pts.values.forEach { (x, y, r) -> c.drawCircle(x, y, r, paint) }
    }
}

@Composable
private fun TouchInspector() {
    var info by remember { mutableStateOf("Dotknij pola. Spróbuj dwoma palcami, rysikiem, myszą (kółko).") }
    Page {
        AndroidView(factory = { TouchPadView(it) { t -> info = t } }, modifier = Modifier.fillMaxWidth().height(260.dp))
        Mono(info)
    }
}

// ───────────────────────── insety ─────────────────────────

@Composable
private fun Insets() {
    val view = LocalView.current
    InfoPage { ctx ->
        val wi = view.rootWindowInsets
        val rows = mutableListOf<Pair<String, String>>()
        rows += "## Insety okna" to ""
        if (wi != null) {
            val types = listOf(
                "statusBars" to android.view.WindowInsets.Type.statusBars(),
                "navigationBars" to android.view.WindowInsets.Type.navigationBars(),
                "captionBar" to android.view.WindowInsets.Type.captionBar(),
                "ime" to android.view.WindowInsets.Type.ime(),
                "systemGestures" to android.view.WindowInsets.Type.systemGestures(),
                "mandatorySystemGestures" to android.view.WindowInsets.Type.mandatorySystemGestures(),
                "tappableElement" to android.view.WindowInsets.Type.tappableElement(),
                "displayCutout" to android.view.WindowInsets.Type.displayCutout(),
            )
            types.forEach { (n, t) -> rows += n to s { wi.getInsets(t).toString() } }
            rows += "klawiatura widoczna" to s { wi.isVisible(android.view.WindowInsets.Type.ime()) }
            rows += "## Zaokrąglone rogi (px)" to ""
            listOf("lewy górny" to 0, "prawy górny" to 1, "prawy dolny" to 2, "lewy dolny" to 3).forEach { (n, p) ->
                rows += n to s { wi.getRoundedCorner(p)?.radius }
            }
            rows += "## Wycięcie" to ""
            rows += "prostokąty" to s { wi.displayCutout?.boundingRects?.map { it.toShortString() } ?: "brak" }
            rows += "safe insets T/B/L/R" to s { wi.displayCutout?.let { "${it.safeInsetTop}/${it.safeInsetBottom}/${it.safeInsetLeft}/${it.safeInsetRight}" } ?: "–" }
        } else rows += "insety" to "jeszcze niedostępne – odśwież"
        val wm = ctx.getSystemService(WindowManager::class.java)
        rows += "## WindowMetrics" to ""
        rows += "obecne okno" to s { wm.currentWindowMetrics.bounds.toShortString() }
        rows += "maksymalne" to s { wm.maximumWindowMetrics.bounds.toShortString() }
        val cfg = ctx.resources.configuration
        val dm = ctx.resources.displayMetrics
        rows += "## Configuration" to ""
        rows += "szerokość × wysokość (dp)" to "${cfg.screenWidthDp} × ${cfg.screenHeightDp}"
        rows += "smallestScreenWidthDp" to cfg.smallestScreenWidthDp.toString()
        rows += "gęstość" to "${cfg.densityDpi} dpi (xdpi=%.1f ydpi=%.1f)".format(dm.xdpi, dm.ydpi)
        rows += "fontScale" to cfg.fontScale.toString()
        rows += "pogrubienie czcionki (API 31)" to s { cfg.fontWeightAdjustment }
        rows += "ekran okrągły" to cfg.isScreenRound.toString()
        rows += "ekran HDR" to cfg.isScreenHdr.toString()
        rows += "szeroki gamut" to cfg.isScreenWideColorGamut.toString()
        rows += "tryb nocny" to ((cfg.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES).toString()
        rows += "klawiatura sprzętowa" to cfg.keyboard.toString()
        rows += "nawigacja" to cfg.navigation.toString()
        rows += "kierunek tekstu" to if (cfg.layoutDirection == View.LAYOUT_DIRECTION_RTL) "RTL" else "LTR"
        rows += "języki" to cfg.locales.toLanguageTags()
        rows
    }
}

// ───────────────────────── sztuczki okna ─────────────────────────

@Composable
private fun WindowTricks() {
    val ctx = LocalContext.current
    val act = ctx.findActivity()
    val window = act?.window
    var brightness by remember { mutableFloatStateOf(-1f) }
    var keepOn by remember { mutableStateOf(false) }
    var hideOverlays by remember { mutableStateOf(false) }
    var immersive by remember { mutableStateOf(false) }
    var showLocked by remember { mutableStateOf(false) }
    var refresh by remember { mutableFloatStateOf(0f) }
    val rates = remember {
        ctx.display?.supportedModes?.map { it.refreshRate }?.distinct()?.sorted() ?: emptyList()
    }
    DisposableEffect(Unit) {
        onDispose {
            window?.let { w ->
                w.attributes = w.attributes.also { it.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE; it.preferredRefreshRate = 0f }
                w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                w.setHideOverlayWindows(false)
                w.insetsController?.show(android.view.WindowInsets.Type.systemBars())
            }
            act?.setShowWhenLocked(false)
        }
    }
    Page {
        Text("Jasność okna (tylko ta aplikacja): ${if (brightness < 0) "systemowa" else "%.0f%%".format(brightness * 100)}")
        Slider(value = if (brightness < 0) 0.5f else brightness, onValueChange = {
            brightness = it
            window?.let { w -> w.attributes = w.attributes.also { a -> a.screenBrightness = it } }
        })
        OutlinedButton(onClick = {
            brightness = -1f
            window?.let { w -> w.attributes = w.attributes.also { it.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
        }) { Text("Wróć do jasności systemowej") }
        SwitchRow("Nie wygaszaj ekranu (FLAG_KEEP_SCREEN_ON)", keepOn) {
            keepOn = it
            if (it) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        SwitchRow("Ukryj nakładki innych aplikacji (setHideOverlayWindows)", hideOverlays) {
            hideOverlays = it
            window?.setHideOverlayWindows(it)
        }
        SwitchRow("Tryb immersyjny (insetsController.hide)", immersive) {
            immersive = it
            val ic = window?.insetsController
            if (it) {
                ic?.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                ic?.hide(android.view.WindowInsets.Type.systemBars())
            } else ic?.show(android.view.WindowInsets.Type.systemBars())
        }
        SwitchRow("Pokaż nad ekranem blokady (setShowWhenLocked)", showLocked) {
            showLocked = it
            act?.setShowWhenLocked(it)
        }
        if (rates.isNotEmpty()) {
            Text("Preferowane odświeżanie: ${if (refresh == 0f) "systemowe" else "%.0f Hz".format(refresh)}")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (listOf(0f) + rates).forEach { r ->
                    FilterChip(selected = refresh == r, onClick = {
                        refresh = r
                        window?.let { w -> w.attributes = w.attributes.also { a -> a.preferredRefreshRate = r } }
                    }, label = { Text(if (r == 0f) "auto" else "%.0f".format(r)) })
                }
            }
        }
        Button(onClick = {
            act?.enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(3, 4)).build())
        }) { Text("Obraz w obrazie (PiP)") }
        Text(
            "PiP zmniejsza całą aplikację do pływającego okienka. Ukryte nakładki działają tylko, gdy inne aplikacje je rysują.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked, onChange)
    }
}

// ───────────────────────── frame metrics ─────────────────────────

@Composable
private fun Frames() {
    val ctx = LocalContext.current
    val window = ctx.findActivity()?.window
    val data = remember { ArrayDeque<Float>() }
    var snapshot by remember { mutableStateOf<List<Float>>(emptyList()) }
    var detail by remember { mutableStateOf("") }
    val holder = remember { arrayOf("") }
    DisposableEffect(window) {
        val l = Window.OnFrameMetricsAvailableListener { _, fm, _ ->
            data.addLast(fm.getMetric(FrameMetrics.TOTAL_DURATION) / 1e6f)
            if (data.size > 90) data.removeFirst()
            holder[0] = "layout %.1f ms  draw %.1f ms  sync %.1f ms  swap %.1f ms".format(
                fm.getMetric(FrameMetrics.LAYOUT_MEASURE_DURATION) / 1e6f,
                fm.getMetric(FrameMetrics.DRAW_DURATION) / 1e6f,
                fm.getMetric(FrameMetrics.SYNC_DURATION) / 1e6f,
                fm.getMetric(FrameMetrics.SWAP_BUFFERS_DURATION) / 1e6f,
            ) + if (Build.VERSION.SDK_INT >= 31) "  GPU %.1f ms".format(fm.getMetric(FrameMetrics.GPU_DURATION) / 1e6f) else ""
        }
        window?.addOnFrameMetricsAvailableListener(l, Handler(Looper.getMainLooper()))
        onDispose { window?.removeOnFrameMetricsAvailableListener(l) }
    }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(250)
            snapshot = data.toList()
            detail = holder[0]
        }
    }
    val spin by rememberInfiniteTransition(label = "spin").animateFloat(0f, 360f, infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart), label = "a")
    val bad = MaterialTheme.colorScheme.error
    val good = MaterialTheme.colorScheme.primary
    val line = MaterialTheme.colorScheme.outline
    Page {
        Box(Modifier.size(48.dp).align(Alignment.CenterHorizontally)) {
            Canvas(Modifier.fillMaxSize()) {
                drawArc(good, spin, 270f, false, style = Stroke(10f))
            }
        }
        Canvas(Modifier.fillMaxWidth().height(160.dp)) {
            val bw = size.width / 90f
            val max = 50f
            snapshot.forEachIndexed { i, ms ->
                val h = (ms / max).coerceAtMost(1f) * size.height
                drawRect(if (ms > 16.7f) bad else good, Offset(i * bw, size.height - h), Size(bw - 1f, h))
            }
            val y = size.height - 16.7f / max * size.height
            drawLine(line, Offset(0f, y), Offset(size.width, y), 2f)
        }
        val last = snapshot.lastOrNull()
        KV(
            listOf(
                "ostatnia klatka" to (last?.let { "%.1f ms".format(it) } ?: "–"),
                "średnia (90 klatek)" to (if (snapshot.isEmpty()) "–" else "%.1f ms".format(snapshot.average())),
                "wolne klatki (>16,7 ms)" to "${snapshot.count { it > 16.7f }} / ${snapshot.size}",
            ),
        )
        Mono(detail)
        Button(onClick = { Thread.sleep(80) }) { Text("Wstrzyknij jank (sleep 80 ms w wątku UI)") }
        Text("Linia pozioma = 16,7 ms (próg 60 Hz). Na ekranie 120 Hz próg to 8,3 ms.", style = MaterialTheme.typography.bodySmall)
    }
}
