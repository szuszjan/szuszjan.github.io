package io.github.szuszjan.rarelab.demos

import android.Manifest
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.app.LocaleManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.StatusBarManager
import android.app.role.RoleManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.drawable.Icon
import android.net.Uri
import android.net.TrafficStats
import android.os.Build
import android.os.Debug
import android.os.LocaleList
import android.os.PersistableBundle
import android.os.Process
import android.os.StrictMode
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.szuszjan.rarelab.Demo
import io.github.szuszjan.rarelab.InfoPage
import io.github.szuszjan.rarelab.KV
import io.github.szuszjan.rarelab.MainActivity
import io.github.szuszjan.rarelab.Mono
import io.github.szuszjan.rarelab.Page
import io.github.szuszjan.rarelab.R
import io.github.szuszjan.rarelab.RareTileService
import io.github.szuszjan.rarelab.now
import io.github.szuszjan.rarelab.s
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.function.Consumer
import android.graphics.Color as AColor

val systemDemos = listOf(
    Demo(
        "clip", "System", "Schowek z flagą „wrażliwe”",
        "ClipDescription.EXTRA_IS_SENSITIVE · ClipboardManager.addPrimaryClipChangedListener",
        "Skopiuj PIN tak, żeby Android 13+ ukrył go w podglądzie schowka i w sugestiach klawiatury.",
        minSdk = 24,
    ) { Clipboard() },
    Demo(
        "shortcuts", "System", "Skróty na ekranie głównym",
        "ShortcutManager.requestPinShortcut() · setDynamicShortcuts() · Icon.createWithAdaptiveBitmap",
        "Przypnij ikonę, która otwiera konkretne demo (np. barometr) jednym dotknięciem z launchera, oraz dodaj dynamiczne skróty (długie przytrzymanie ikony aplikacji).",
        minSdk = 26,
    ) { Shortcuts() },
    Demo(
        "tile", "System", "Kafelek Szybkich ustawień",
        "TileService · StatusBarManager.requestAddTileService()",
        "Aplikacja prosi system o dodanie własnego kafelka do panelu szybkich ustawień. Kafelek liczy kliknięcia i zmienia stan.",
        minSdk = 33,
    ) { Tile() },
    Demo(
        "notif", "System", "Powiadomienie-stoper i stan powiadomień",
        "Notification.Builder.setChronometerCountDown() · setTimeoutAfter() · NotificationManager.getActiveNotifications()",
        "Powiadomienie z odliczaniem w dół, które samo znika po 30 s. Plus pełny stan: Nie przeszkadzać, bąbelki, pełnoekranowe intencje.",
        minSdk = 26,
    ) { Notifications() },
    Demo(
        "locale", "System", "Język per aplikacja",
        "LocaleManager.setApplicationLocales() · locale-config",
        "Zmień język tylko tej aplikacji bez dotykania języka systemu. Arabski przełącza cały układ na RTL.",
        minSdk = 33,
    ) { PerAppLocale() },
    Demo(
        "roles", "System", "Role systemowe (domyślne aplikacje)",
        "RoleManager.isRoleAvailable() · isRoleHeld() · createRequestRoleIntent()",
        "Które role systemu istnieją na telefonie i czy ta aplikacja którąś pełni. Możesz poprosić o rolę przeglądarki.",
        minSdk = 29,
    ) { Roles() },
    Demo(
        "settings", "System", "Ukryte wartości ustawień",
        "Settings.Global / System / Secure.getString()",
        "Czytelne bez uprawnień wartości: licznik restartów, nazwa urządzenia, skale animacji, tryb opcji programisty, rozmiar czcionki i wiele innych.",
    ) { SettingsValues() },
    Demo(
        "process", "System", "Proces, ART, pamięć i powody śmierci",
        "Debug.getRuntimeStats() · ApplicationExitInfo · Debug.MemoryInfo.getMemoryStats()",
        "Statystyki garbage collectora ART, szczegółowa pamięć procesu, historia zakończeń tej aplikacji (kto i dlaczego ją zabił) i ruch sieciowy UID.",
        minSdk = 30,
    ) { ProcessInfo() },
    Demo(
        "strict", "System", "StrictMode z listenerem naruszeń",
        "StrictMode.ThreadPolicy.Builder.penaltyListener() · noteSlowCall()",
        "Celowo łamie zasady na wątku UI (dysk, sieć, wolne wywołanie) i pokazuje naruszenia przechwycone przez listener zamiast logu.",
        minSdk = 28,
    ) { Strict() },
    Demo(
        "process_text", "System", "Akcja w menu zaznaczania innych aplikacji",
        "Intent.ACTION_PROCESS_TEXT · EXTRA_PROCESS_TEXT_READONLY",
        "Ta aplikacja dodaje do menu zaznaczania tekstu (w przeglądarce, notatkach, SMS) pozycję „Rare Lab: odwróć / policz”.",
        minSdk = 23,
    ) { ProcessText() },
    Demo(
        "panels", "System", "Panele systemowe i głębokie linki do ustawień",
        "Settings.Panel.ACTION_INTERNET_CONNECTIVITY · ACTION_VOLUME · ACTION_NIGHT_DISPLAY_SETTINGS",
        "Małe panele systemowe wysuwane z dołu (Internet, głośność, NFC, Wi-Fi) bez opuszczania aplikacji oraz skróty do ukrytych ekranów ustawień.",
        minSdk = 29,
    ) { Panels() },
    Demo(
        "picker", "System", "Photo Picker bez uprawnień",
        "ActivityResultContracts.PickMultipleVisualMedia · MediaStore.getPickImagesMaxLimit()",
        "Systemowy wybieracz zdjęć i wideo: aplikacja dostaje tylko wybrane pliki, bez żadnego uprawnienia do galerii. Drugi przycisk filtruje tylko GIF-y.",
        minSdk = 28,
    ) { Picker() },
    Demo(
        "sysinfo", "System", "Build, partycje i właściwości systemu",
        "Build.SOC_MODEL · getFingerprintedPartitions() · MEDIA_PERFORMANCE_CLASS · getprop",
        "Model SoC, klasa wydajności multimediów, łatka bezpieczeństwa, odciski palców partycji, status Treble, A/B i verified boot.",
        minSdk = 29,
    ) { SysInfo() },
)

// ───────────────────────── schowek ─────────────────────────

@Composable
private fun Clipboard() {
    val ctx = LocalContext.current
    val cb = remember { ctx.getSystemService(ClipboardManager::class.java) }
    var pin by remember { mutableStateOf("4821-9930") }
    val log = remember { mutableStateListOf<String>() }
    DisposableEffect(Unit) {
        val l = ClipboardManager.OnPrimaryClipChangedListener {
            val d = cb.primaryClipDescription
            log.add(0, "${now()}  zmiana schowka: ${d?.label} ${d?.let { "[" + (0 until it.mimeTypeCount).joinToString { i -> it.getMimeType(i) } + "]" }}")
        }
        cb.addPrimaryClipChangedListener(l)
        onDispose { cb.removePrimaryClipChangedListener(l) }
    }
    Page {
        OutlinedTextField(pin, { pin = it }, label = { Text("Tajny tekst") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val clip = ClipData.newPlainText("pin", pin)
                clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
                cb.setPrimaryClip(clip)
            }) { Text("Kopiuj jako wrażliwe") }
            OutlinedButton(onClick = { cb.setPrimaryClip(ClipData.newPlainText("zwykły", pin)) }) { Text("Kopiuj zwykle") }
        }
        Text(
            "Na Androidzie 13+ po skopiowaniu pojawia się podgląd w rogu ekranu. Przy fladze wrażliwe treść jest zamaskowana. Kopiowanie wywołuje listener poniżej.",
            style = MaterialTheme.typography.bodySmall,
        )
        KV(
            listOf(
                "ma klip" to cb.hasPrimaryClip().toString(),
                "etykieta" to s { cb.primaryClipDescription?.label },
                "timestamp klipu" to s { cb.primaryClipDescription?.timestamp?.let { java.util.Date(it) } },
            ),
        )
        log.forEach { Mono(it) }
    }
}

// ───────────────────────── skróty ─────────────────────────

private fun emojiBitmap(text: String, bg: Int): Bitmap {
    val bmp = Bitmap.createBitmap(216, 216, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    c.drawColor(bg)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.textSize = 90f
    p.textAlign = Paint.Align.CENTER
    c.drawText(text, 108f, 108f - (p.ascent() + p.descent()) / 2, p)
    return bmp
}

@Composable
private fun Shortcuts() {
    val ctx = LocalContext.current
    val sm = remember { ctx.getSystemService(ShortcutManager::class.java) }
    var tick by remember { mutableIntStateOf(0) }
    fun info(id: String, label: String, emoji: String, demo: String, color: Int) =
        ShortcutInfo.Builder(ctx, id)
            .setShortLabel(label)
            .setLongLabel("Rare Lab: $label")
            .setIcon(Icon.createWithAdaptiveBitmap(emojiBitmap(emoji, color)))
            .setIntent(Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra("demo", demo))
            .build()
    Page {
        val rows = remember(tick) {
            listOf(
                "przypinanie obsługiwane" to s { sm.isRequestPinShortcutSupported },
                "limit na aktywność" to s { sm.maxShortcutCountPerActivity },
                "dynamiczne" to s { sm.dynamicShortcuts.size },
                "przypięte" to s { sm.pinnedShortcuts.size },
                "limit czasu wywołań aktywny" to s { sm.isRateLimitingActive },
            )
        }
        KV(rows)
        Button(onClick = {
            sm.requestPinShortcut(info("pin_baro", "Barometr", "🌡️", "barometer", AColor.rgb(255, 224, 130)), null)
        }) { Text("Przypnij: Barometr") }
        Button(onClick = {
            sm.requestPinShortcut(info("pin_haptic", "Haptyka", "📳", "vibration", AColor.rgb(179, 229, 252)), null)
        }) { Text("Przypnij: Haptyka") }
        Button(onClick = {
            sm.setDynamicShortcuts(listOf(
                info("dyn_compass", "Kompas", "🧭", "compass", AColor.rgb(200, 230, 201)),
                info("dyn_synth", "Theremin", "🎹", "synth", AColor.rgb(248, 187, 208)),
                info("dyn_agsl", "Shader", "🌈", "agsl", AColor.rgb(209, 196, 233)),
            ))
            tick++
        }) { Text("Ustaw 3 dynamiczne skróty (przytrzymaj ikonę apki)") }
        OutlinedButton(onClick = { sm.removeAllDynamicShortcuts(); tick++ }) { Text("Usuń dynamiczne") }
    }
}

// ───────────────────────── kafelek ─────────────────────────

@Composable
private fun Tile() {
    val ctx = LocalContext.current
    var result by remember { mutableStateOf("–") }
    Page {
        Button(onClick = {
            val sbm = ctx.getSystemService(StatusBarManager::class.java)
            sbm.requestAddTileService(
                ComponentName(ctx, RareTileService::class.java),
                "Rare Lab",
                Icon.createWithResource(ctx, R.drawable.ic_tile),
                ctx.mainExecutor,
                Consumer<Int> { r ->
                    result = when (r) {
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "dodano ($r)"
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "już był ($r)"
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> "odmówiono ($r)"
                        else -> "błąd ($r)"
                    }
                },
            )
        }) { Text("Poproś o dodanie kafelka") }
        KV(listOf("wynik" to result))
        Text(
            "Po dodaniu rozwiń panel szybkich ustawień. Kafelek zmienia stan po dotknięciu i pokazuje licznik w podtytule.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

// ───────────────────────── powiadomienia ─────────────────────────

@Composable
private fun Notifications() {
    val ctx = LocalContext.current
    val nm = remember { ctx.getSystemService(NotificationManager::class.java) }
    var tick by remember { mutableIntStateOf(0) }
    fun post() {
        nm.createNotificationChannel(NotificationChannel("rare_timer", "Odliczanie", NotificationManager.IMPORTANCE_DEFAULT))
        val pi = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(ctx, "rare_timer")
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle("Odliczanie")
            .setContentText("To powiadomienie zniknie samo za 30 sekund")
            .setWhen(System.currentTimeMillis() + 30_000)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setTimeoutAfter(30_000)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .build()
        nm.notify(42, n)
        tick++
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) post() else Toast.makeText(ctx, "Brak zgody na powiadomienia", Toast.LENGTH_SHORT).show()
    }
    Page {
        Button(onClick = {
            if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                perm.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else post()
        }) { Text("Wyślij odliczanie 30 s") }
        OutlinedButton(onClick = { nm.cancel(42); tick++ }) { Text("Anuluj") }
        val rows = remember(tick) {
            listOf(
                "powiadomienia włączone" to s { nm.areNotificationsEnabled() },
                "aktywne od tej aplikacji" to s { nm.activeNotifications.size },
                "Nie przeszkadzać (filtr)" to s {
                    when (nm.currentInterruptionFilter) {
                        NotificationManager.INTERRUPTION_FILTER_ALL -> "wszystkie"
                        NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "tylko priorytetowe"
                        NotificationManager.INTERRUPTION_FILTER_NONE -> "cisza"
                        NotificationManager.INTERRUPTION_FILTER_ALARMS -> "tylko alarmy"
                        else -> "?"
                    }
                },
                "bąbelki dozwolone" to s { nm.areBubblesAllowed() },
                "pełnoekranowe intencje (API 34)" to s { if (Build.VERSION.SDK_INT >= 34) nm.canUseFullScreenIntent() else null },
                "dostęp do polityki DND" to s { nm.isNotificationPolicyAccessGranted },
                "kanały" to s { nm.notificationChannels.size },
            )
        }
        KV(rows)
    }
}

// ───────────────────────── język per aplikacja ─────────────────────────

@Composable
private fun PerAppLocale() {
    val ctx = LocalContext.current
    val lm = remember { ctx.getSystemService(LocaleManager::class.java) }
    Page {
        Text(stringResource(R.string.hello_locale), style = MaterialTheme.typography.headlineSmall)
        KV(
            listOf(
                "język aplikacji" to s { lm.applicationLocales.toLanguageTags().ifEmpty { "(systemowy)" } },
                "języki systemu" to s { lm.systemLocales.toLanguageTags() },
                "efektywny" to ctx.resources.configuration.locales[0].toLanguageTag(),
            ),
        )
        listOf("en" to "English", "pl" to "Polski", "de" to "Deutsch", "ja" to "日本語", "ar" to "العربية (RTL)").forEach { (tag, name) ->
            OutlinedButton(onClick = { lm.applicationLocales = LocaleList.forLanguageTags(tag) }, modifier = Modifier.fillMaxWidth()) { Text(name) }
        }
        Button(onClick = { lm.applicationLocales = LocaleList.getEmptyLocaleList() }, modifier = Modifier.fillMaxWidth()) { Text("Wróć do języka systemu") }
    }
}

// ───────────────────────── role ─────────────────────────

@Composable
private fun Roles() {
    val ctx = LocalContext.current
    val rm = remember { ctx.getSystemService(RoleManager::class.java) }
    var tick by remember { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { tick++ }
    val roles = listOf(
        "Asystent" to RoleManager.ROLE_ASSISTANT, "Przeglądarka" to RoleManager.ROLE_BROWSER, "Dialer" to RoleManager.ROLE_DIALER,
        "SMS" to RoleManager.ROLE_SMS, "Ekran główny" to RoleManager.ROLE_HOME, "Awaryjna" to RoleManager.ROLE_EMERGENCY,
        "Przekierowanie połączeń" to RoleManager.ROLE_CALL_REDIRECTION, "Filtr połączeń" to RoleManager.ROLE_CALL_SCREENING,
    )
    Page {
        val rows = remember(tick) {
            roles.map { (n, r) -> n to "dostępna=${s { rm.isRoleAvailable(r) }}  moja=${s { rm.isRoleHeld(r) }}" }
        }
        KV(rows)
        Button(onClick = {
            try {
                launcher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_BROWSER))
            } catch (t: Throwable) {
                Toast.makeText(ctx, t.javaClass.simpleName, Toast.LENGTH_SHORT).show()
            }
        }) { Text("Poproś o rolę: Przeglądarka") }
    }
}

// ───────────────────────── ustawienia ─────────────────────────

@Composable
private fun SettingsValues() {
    InfoPage { ctx ->
        val cr = ctx.contentResolver
        fun g(k: String) = s { Settings.Global.getString(cr, k) }
        fun sy(k: String) = s { Settings.System.getString(cr, k) }
        fun se(k: String) = s { Settings.Secure.getString(cr, k) }
        listOf(
            "## Global" to "",
            "device_name" to g("device_name"),
            "boot_count" to g("boot_count"),
            "airplane_mode_on" to g("airplane_mode_on"),
            "adb_enabled" to g("adb_enabled"),
            "development_settings_enabled" to g("development_settings_enabled"),
            "animator_duration_scale" to g("animator_duration_scale"),
            "transition_animation_scale" to g("transition_animation_scale"),
            "window_animation_scale" to g("window_animation_scale"),
            "auto_time" to g("auto_time"),
            "auto_time_zone" to g("auto_time_zone"),
            "zen_mode" to g("zen_mode"),
            "low_power" to g("low_power"),
            "always_finish_activities" to g("always_finish_activities"),
            "## System" to "",
            "screen_brightness" to sy("screen_brightness"),
            "screen_brightness_mode (1=auto)" to sy("screen_brightness_mode"),
            "screen_off_timeout (ms)" to sy("screen_off_timeout"),
            "font_scale" to sy("font_scale"),
            "accelerometer_rotation" to sy("accelerometer_rotation"),
            "haptic_feedback_enabled" to sy("haptic_feedback_enabled"),
            "show_touches" to sy("show_touches"),
            "pointer_location" to sy("pointer_location"),
            "time_12_24" to sy("time_12_24"),
            "## Secure" to "",
            "default_input_method" to se("default_input_method"),
            "ui_night_mode" to se("ui_night_mode"),
            "long_press_timeout" to se("long_press_timeout"),
            "high_text_contrast_enabled" to se("high_text_contrast_enabled"),
            "accessibility_display_inversion_enabled" to se("accessibility_display_inversion_enabled"),
            "enabled_accessibility_services" to se("enabled_accessibility_services"),
            "tts_default_synth" to se("tts_default_synth"),
        )
    }
}

// ───────────────────────── proces ─────────────────────────

private fun exitReason(r: Int) = when (r) {
    ApplicationExitInfo.REASON_ANR -> "ANR"
    ApplicationExitInfo.REASON_CRASH -> "CRASH"
    ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
    ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY_DIED"
    ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE_USAGE"
    ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
    ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INITIALIZATION_FAILURE"
    ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
    ApplicationExitInfo.REASON_OTHER -> "OTHER"
    ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION_CHANGE"
    ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
    ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
    ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
    else -> "UNKNOWN($r)"
}

@Composable
private fun ProcessInfo() {
    InfoPage(autoRefreshMs = 2000) { ctx ->
        val am = ctx.getSystemService(ActivityManager::class.java)
        val rows = mutableListOf<Pair<String, String>>()
        rows += "## Proces" to ""
        rows += "pid / tid / uid" to "${Process.myPid()} / ${Process.myTid()} / ${Process.myUid()}"
        rows += "64-bitowy" to s { Process.is64Bit() }
        rows += "zaizolowany" to s { Process.isIsolated() }
        rows += "start (elapsedRealtime)" to s { "${Process.getStartElapsedRealtime()} ms" }
        rows += "czas CPU procesu" to s { "${Process.getElapsedCpuTime()} ms" }
        rows += "czas CPU wątku UI" to s { "${Debug.threadCpuTimeNanos() / 1_000_000} ms" }
        rows += "debugger" to Debug.isDebuggerConnected().toString()
        rows += "binder: wysłane / odebrane" to s { "${Debug.getBinderSentTransactions()} / ${Debug.getBinderReceivedTransactions()}" }
        rows += "## ActivityManager" to ""
        rows += "klasa pamięci / large" to "${am.memoryClass} MB / ${am.largeMemoryClass} MB"
        rows += "low-RAM device" to am.isLowRamDevice.toString()
        rows += "ograniczenia w tle" to s { am.isBackgroundRestricted }
        rows += "raportowanie zabić LMK" to s { am.isLowMemoryKillReportSupported }
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        rows += "RAM wolny / razem" to "${mi.availMem shr 20} / ${mi.totalMem shr 20} MB (próg ${mi.threshold shr 20})"
        rows += "## Pamięć procesu (Debug.MemoryInfo)" to ""
        val dmi = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }
        dmi.memoryStats.toSortedMap().forEach { (k, v) -> rows += k.removePrefix("summary.") to "$v kB" }
        rows += "natywny heap" to "${Debug.getNativeHeapAllocatedSize() shr 10} / ${Debug.getNativeHeapSize() shr 10} kB"
        rows += "## Garbage Collector ART" to ""
        Debug.getRuntimeStats().toSortedMap().filterKeys { it.startsWith("art.gc.") }.forEach { (k, v) -> rows += k.removePrefix("art.gc.") to v }
        rows += "## Ruch sieciowy tej aplikacji (TrafficStats)" to ""
        rows += "odebrane" to s { "${TrafficStats.getUidRxBytes(Process.myUid()) / 1024} kB" }
        rows += "wysłane" to s { "${TrafficStats.getUidTxBytes(Process.myUid()) / 1024} kB" }
        rows += "## Dlaczego proces umierał (ApplicationExitInfo)" to ""
        val exits = am.getHistoricalProcessExitReasons(ctx.packageName, 0, 8)
        if (exits.isEmpty()) rows += "brak" to "(proces jeszcze nie był zabity, uruchom ponownie po wymuszeniu zatrzymania)"
        exits.forEach {
            rows += java.text.SimpleDateFormat("dd.MM HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date(it.timestamp)) to
                "${exitReason(it.reason)} · ${it.description ?: ""} · importance ${it.importance}"
        }
        rows
    }
}

// ───────────────────────── StrictMode ─────────────────────────

@Composable
private fun Strict() {
    val ctx = LocalContext.current
    val log = remember { mutableStateListOf<String>() }
    fun withPolicy(block: () -> Unit) {
        val old = StrictMode.getThreadPolicy()
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectAll()
                .penaltyListener(ctx.mainExecutor, StrictMode.OnThreadViolationListener { v ->
                    log.add(0, "${now()}  ${v.javaClass.simpleName}")
                })
                .build(),
        )
        try {
            block()
        } catch (_: Throwable) {
        } finally {
            StrictMode.setThreadPolicy(old)
        }
    }
    Page {
        Button(onClick = {
            withPolicy { File(ctx.filesDir, "strict.txt").also { it.writeText("x"); it.readText() } }
        }) { Text("Dysk na wątku UI") }
        Button(onClick = {
            withPolicy { Socket().use { it.connect(InetSocketAddress("127.0.0.1", 9), 50) } }
        }) { Text("Sieć na wątku UI") }
        Button(onClick = {
            withPolicy { StrictMode.noteSlowCall("moje wolne wywołanie"); Thread.sleep(5) }
        }) { Text("noteSlowCall()") }
        Text(
            "Każde naruszenie przychodzi do callbacku jako obiekt Violation (z pełnym stack trace), a nie jako wpis w logcat.",
            style = MaterialTheme.typography.bodySmall,
        )
        log.forEach { Mono(it) }
    }
}

// ───────────────────────── process text ─────────────────────────

@Composable
private fun ProcessText() {
    var t by remember { mutableStateOf("Zaznacz mnie długim dotknięciem i poszukaj w menu pozycji „Rare Lab: odwróć / policz”.") }
    Page {
        Text(
            "To samo menu pojawi się w każdej innej aplikacji z zaznaczalnym tekstem. W polu edytowalnym zaznaczenie zostanie zamienione na odwrócone; w tekście tylko do odczytu zobaczysz toast ze statystykami.",
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedTextField(t, { t = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Pole edytowalne") })
        androidx.compose.foundation.text.selection.SelectionContainer {
            Text("Tekst tylko do odczytu: zaznacz fragment, aby zobaczyć statystyki.", style = MaterialTheme.typography.bodyLarge)
        }
    }
}

// ───────────────────────── panele ─────────────────────────

@Composable
private fun Panels() {
    val ctx = LocalContext.current
    fun go(action: String) {
        try {
            ctx.startActivity(Intent(action))
        } catch (t: Throwable) {
            Toast.makeText(ctx, "Niedostępne: ${t.javaClass.simpleName}", Toast.LENGTH_SHORT).show()
        }
    }
    Page {
        Text("Panele wysuwane z dołu", style = MaterialTheme.typography.titleSmall)
        listOf(
            "Internet" to Settings.Panel.ACTION_INTERNET_CONNECTIVITY,
            "Głośność" to Settings.Panel.ACTION_VOLUME,
            "NFC (API 30)" to Settings.Panel.ACTION_NFC,
            "Wi-Fi (API 30)" to Settings.Panel.ACTION_WIFI,
        ).forEach { (n, a) -> Button(onClick = { go(a) }, modifier = Modifier.fillMaxWidth()) { Text(n) } }
        Text("Rzadko używane ekrany ustawień", style = MaterialTheme.typography.titleSmall)
        listOf(
            "Podświetlenie nocne" to Settings.ACTION_NIGHT_DISPLAY_SETTINGS,
            "Wygaszacz ekranu (Dream)" to Settings.ACTION_DREAM_SETTINGS,
            "Cast / przesyłanie ekranu" to Settings.ACTION_CAST_SETTINGS,
            "Klawiatura sprzętowa" to Settings.ACTION_HARD_KEYBOARD_SETTINGS,
            "Użycie danych" to Settings.ACTION_DATA_USAGE_SETTINGS,
            "Oszczędzanie baterii" to Settings.ACTION_BATTERY_SAVER_SETTINGS,
            "Płatności NFC" to Settings.ACTION_NFC_PAYMENT_SETTINGS,
            "Dostępność" to Settings.ACTION_ACCESSIBILITY_SETTINGS,
        ).forEach { (n, a) -> OutlinedButton(onClick = { go(a) }, modifier = Modifier.fillMaxWidth()) { Text(n) } }
    }
}

// ───────────────────────── photo picker ─────────────────────────

@Composable
private fun Picker() {
    val ctx = LocalContext.current
    var uris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var thumb by remember { mutableStateOf<Bitmap?>(null) }
    val multi = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { uris = it }
    val gif = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uris = listOfNotNull(it) }
    LaunchedEffect(uris) {
        thumb = withContext(Dispatchers.IO) {
            uris.firstOrNull()?.let {
                try {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, it)) { dec, _, _ ->
                        dec.setTargetSampleSize(4)
                        dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                } catch (_: Throwable) {
                    null
                }
            }
        }
    }
    Page {
        KV(
            listOf(
                "photo picker dostępny" to s { ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(ctx) },
                "limit systemu" to s { android.provider.MediaStore.getPickImagesMaxLimit() },
            ),
        )
        Button(onClick = {
            multi.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
        }) { Text("Wybierz do 5 zdjęć/wideo") }
        OutlinedButton(onClick = {
            gif.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.SingleMimeType("image/gif")))
        }) { Text("Wybierz tylko GIF") }
        thumb?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().height(200.dp)) }
        uris.forEach {
            Mono(
                "${ctx.contentResolver.getType(it)}  ${s { ctx.contentResolver.openFileDescriptor(it, "r")!!.use { fd -> fd.statSize / 1024 } }} kB\n$it",
            )
        }
    }
}

// ───────────────────────── system info ─────────────────────────

private fun getprop(key: String): String = try {
    val p = ProcessBuilder("getprop", key).redirectErrorStream(true).start()
    p.inputStream.bufferedReader().readText().trim().ifEmpty { "(puste / brak dostępu)" }
} catch (t: Throwable) {
    "– (${t.javaClass.simpleName})"
}

@Composable
private fun SysInfo() {
    InfoPage { _ ->
        val rows = mutableListOf<Pair<String, String>>()
        rows += "## Urządzenie" to ""
        rows += "producent / marka / model" to "${Build.MANUFACTURER} / ${Build.BRAND} / ${Build.MODEL}"
        rows += "device / product / board" to "${Build.DEVICE} / ${Build.PRODUCT} / ${Build.BOARD}"
        rows += "hardware" to Build.HARDWARE
        rows += "SoC (API 31)" to s { "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" }
        rows += "SKU / ODM SKU" to s { "${Build.SKU} / ${Build.ODM_SKU}" }
        rows += "ABI" to Build.SUPPORTED_ABIS.joinToString()
        rows += "bootloader" to Build.BOOTLOADER
        rows += "radio" to s { Build.getRadioVersion() }
        rows += "## System" to ""
        rows += "wersja / API" to "${Build.VERSION.RELEASE_OR_CODENAME} / ${Build.VERSION.SDK_INT}"
        rows += "łatka bezpieczeństwa" to Build.VERSION.SECURITY_PATCH
        rows += "pierwsze API urządzenia" to s { Build.VERSION.DEVICE_INITIAL_SDK_INT }
        rows += "klasa wydajności multimediów" to s { Build.VERSION.MEDIA_PERFORMANCE_CLASS }
        rows += "incremental" to Build.VERSION.INCREMENTAL
        rows += "typ / tagi" to "${Build.TYPE} / ${Build.TAGS}"
        rows += "data budowy" to java.util.Date(Build.TIME).toString()
        rows += "jądro" to "${System.getProperty("os.version")} (${System.getProperty("os.arch")})"
        rows += "fingerprint" to Build.FINGERPRINT
        rows += "## Odciski partycji (API 29)" to ""
        s { Build.getFingerprintedPartitions().forEach { rows += it.name to it.fingerprint } }
        rows += "## Właściwości (getprop)" to ""
        listOf(
            "ro.product.first_api_level", "ro.treble.enabled", "ro.build.ab_update", "ro.virtual_ab.enabled",
            "ro.boot.verifiedbootstate", "ro.boot.flash.locked", "ro.crypto.state", "ro.crypto.type", "ro.kernel.qemu",
        ).forEach { rows += it to getprop(it) }
        rows
    }
}
