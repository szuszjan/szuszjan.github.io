package io.github.szuszjan.rarelab.demos

import android.app.KeyguardManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.display.DisplayManager
import android.hardware.input.InputManager
import android.hardware.ConsumerIrManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.os.storage.StorageManager
import android.os.storage.StorageManager.UUID_DEFAULT
import android.app.usage.StorageStatsManager
import android.provider.MediaStore
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import android.text.format.Formatter
import android.view.Display
import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.szuszjan.rarelab.Demo
import io.github.szuszjan.rarelab.InfoPage
import io.github.szuszjan.rarelab.KV
import io.github.szuszjan.rarelab.Mono
import io.github.szuszjan.rarelab.Page
import io.github.szuszjan.rarelab.s
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKeyFactory

val hardwareDemos = listOf(
    Demo(
        "vibration", "Sprzęt", "Haptyka: kompozycje wibracji",
        "VibrationEffect.startComposition() · PRIMITIVE_* · createPredefined()",
        "Gotowe efekty systemowe, prymitywy haptyczne składane w sekwencję i falę z kontrolą amplitudy. Telefon pokaże, które prymitywy obsługuje.",
        minSdk = 30,
    ) { Vibration() },
    Demo(
        "torch", "Sprzęt", "Latarka z regulacją jasności",
        "CameraManager.turnOnTorchWithStrengthLevel() · TorchCallback",
        "Włączanie latarki bez uprawnienia do kamery, a na Androidzie 13+ także z wybranym poziomem jasności.",
    ) { Torch() },
    Demo(
        "camera", "Sprzęt", "Parametry aparatów (Camera2)",
        "CameraCharacteristics · getPhysicalCameraIds() · SENSOR_INFO_*",
        "Rozmiar matrycy, ogniskowe, przysłony, ISO, czasy naświetlania, poziom sprzętowy i fizyczne kamery ukryte za logiczną. Bez uprawnienia do kamery.",
    ) { CameraInfo() },
    Demo(
        "battery", "Sprzęt", "Bateria: prąd, energia, temperatura",
        "BatteryManager.getLongProperty() · BATTERY_PROPERTY_* · EXTRA_TEMPERATURE",
        "Chwilowy pobór prądu, licznik ładunku, energia, napięcie, cykle i czas do pełnego naładowania. Odświeża się co 2 s.",
    ) { Battery() },
    Demo(
        "thermal", "Sprzęt", "Termika i tryby zasilania",
        "PowerManager.getCurrentThermalStatus() · getThermalHeadroom() · isDeviceIdleMode",
        "Czy telefon się grzeje i jak blisko jest throttlingu, plus Doze, oszczędzanie energii i Low Power Standby.",
        minSdk = 29,
    ) { Thermal() },
    Demo(
        "radios", "Sprzęt", "Możliwości radiowe: Wi-Fi 6/7, BLE, NFC",
        "WifiManager.isWifiStandardSupported() · BluetoothAdapter.isLe2MPhySupported() · NfcAdapter",
        "Jakie standardy Wi-Fi, pasma, funkcje Bluetooth LE i NFC wspiera sprzęt, a także parametry aktywnej sieci.",
        minSdk = 30,
    ) { Radios() },
    Demo(
        "features", "Sprzęt", "Wszystkie flagi sprzętowe i systemowe",
        "PackageManager.getSystemAvailableFeatures()",
        "Kilkaset cech deklarowanych przez producenta: od UWB i barometru po Vulkan i tryb VR. Z wyszukiwarką.",
    ) { Features() },
    Demo(
        "audio_dev", "Sprzęt", "Urządzenia audio, mikrofony, spatializer",
        "AudioManager.getDevices() · getMicrophones() · getSpatializer()",
        "Wszystkie wejścia i wyjścia audio, fizyczne położenie mikrofonów na obudowie, opóźnienia i dźwięk przestrzenny.",
    ) { AudioDevices() },
    Demo(
        "display", "Sprzęt", "Tryby ekranu: Hz, HDR, gamut",
        "Display.getSupportedModes() · getHdrCapabilities() · isWideColorGamut",
        "Wszystkie rozdzielczości i częstotliwości odświeżania, obsługiwane formaty HDR i luminancja.",
    ) { DisplayInfo() },
    Demo(
        "input_dev", "Sprzęt", "Urządzenia wejściowe",
        "InputDevice.getDeviceIds() · getMotionRanges() · getLightsManager()",
        "Ekran dotykowy, klawiatury, myszy, pady: źródła, zakresy osi, wibracje, diody i bateria padów.",
    ) { InputDevices() },
    Demo(
        "storage", "Sprzęt", "Pamięć masowa i wolumeny",
        "StorageManager.getStorageVolumes() · StorageStatsManager · MediaStore.getExternalVolumeNames()",
        "Wolumeny, całkowite i wolne miejsce, limit pamięci podręcznej i wersja bazy MediaStore.",
    ) { Storage() },
    Demo(
        "keystore", "Sprzęt", "Klucze w TEE i StrongBox",
        "KeyGenParameterSpec.setIsStrongBoxBacked() · KeyInfo.getSecurityLevel() · BiometricManager",
        "Wygeneruj klucz AES i sprawdź, czy naprawdę leży w sprzętowym module bezpieczeństwa. Plus status biometrii.",
        minSdk = 30,
    ) { Keystore() },
)

// ───────────────────────── wibracje ─────────────────────────

@Suppress("DEPRECATION")
private fun defaultVibrator(ctx: Context): Vibrator =
    if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(VibratorManager::class.java).defaultVibrator
    else ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator

@Composable
private fun Vibration() {
    val ctx = LocalContext.current
    val vib: Vibrator = remember { defaultVibrator(ctx) }
    val prim = listOf(
        "CLICK" to VibrationEffect.Composition.PRIMITIVE_CLICK,
        "THUD" to VibrationEffect.Composition.PRIMITIVE_THUD,
        "SPIN" to VibrationEffect.Composition.PRIMITIVE_SPIN,
        "QUICK_RISE" to VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
        "SLOW_RISE" to VibrationEffect.Composition.PRIMITIVE_SLOW_RISE,
        "QUICK_FALL" to VibrationEffect.Composition.PRIMITIVE_QUICK_FALL,
        "TICK" to VibrationEffect.Composition.PRIMITIVE_TICK,
        "LOW_TICK" to VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
    )
    Page {
        KV(
            listOf("Wibrator" to s { vib.hasVibrator() }, "Kontrola amplitudy" to s { vib.hasAmplitudeControl() }) +
                prim.map { (n, id) -> "prymityw $n" to s { vib.areAllPrimitivesSupported(id) } },
        )
        Text("Efekty predefiniowane", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "TICK" to VibrationEffect.EFFECT_TICK,
                "CLICK" to VibrationEffect.EFFECT_CLICK,
                "DOUBLE" to VibrationEffect.EFFECT_DOUBLE_CLICK,
                "HEAVY" to VibrationEffect.EFFECT_HEAVY_CLICK,
            ).forEach { (n, id) ->
                OutlinedButton(onClick = { vib.vibrate(VibrationEffect.createPredefined(id)) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) { Text(n) }
            }
        }
        Text("Własne", style = MaterialTheme.typography.titleSmall)
        Button(onClick = {
            vib.vibrate(
                VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_SLOW_RISE, 1f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_FALL, 0.8f, 50)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 1f, 120)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.6f, 60)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1f, 150)
                    .compose(),
            )
        }) { Text("Kompozycja: narastanie → tik tik → thud") }
        Button(onClick = {
            vib.vibrate(
                VibrationEffect.createWaveform(
                    longArrayOf(0, 60, 40, 120, 40, 240, 40, 120, 40, 60),
                    intArrayOf(0, 60, 0, 120, 0, 255, 0, 120, 0, 60),
                    -1,
                ),
            )
        }) { Text("Fala z amplitudą (crescendo)") }
        OutlinedButton(onClick = { vib.cancel() }) { Text("Stop") }
    }
}

// ───────────────────────── latarka ─────────────────────────

@Composable
private fun Torch() {
    val ctx = LocalContext.current
    val cm = remember { ctx.getSystemService(CameraManager::class.java) }
    val camId = remember {
        try {
            cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        } catch (t: Throwable) {
            null
        }
    }
    val maxLevel = remember {
        if (camId != null && Build.VERSION.SDK_INT >= 33) {
            cm.getCameraCharacteristics(camId).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
        } else 1
    }
    var level by remember { mutableIntStateOf(maxLevel) }
    var on by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val cb = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId == camId) on = enabled
            }
        }
        cm.registerTorchCallback(cb, null)
        onDispose {
            cm.unregisterTorchCallback(cb)
            try {
                if (camId != null) cm.setTorchMode(camId, false)
            } catch (_: Throwable) {
            }
        }
    }
    Page {
        if (camId == null) {
            Text("Brak latarki w tym urządzeniu.")
        } else {
            KV(listOf("Kamera z lampą" to camId, "Maks. poziom jasności" to maxLevel.toString(), "Stan" to if (on) "WŁĄCZONA" else "wyłączona"))
            if (maxLevel > 1) {
                Text("Poziom: $level / $maxLevel")
                Slider(
                    value = level.toFloat(),
                    onValueChange = { level = it.toInt() },
                    valueRange = 1f..maxLevel.toFloat(),
                    steps = (maxLevel - 2).coerceAtLeast(0),
                )
            } else {
                Text("Regulacja jasności niedostępna (wymaga API 33 i wsparcia sprzętu).", style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = {
                try {
                    if (on) cm.setTorchMode(camId, false)
                    else if (Build.VERSION.SDK_INT >= 33 && maxLevel > 1) cm.turnOnTorchWithStrengthLevel(camId, level)
                    else cm.setTorchMode(camId, true)
                } catch (_: Throwable) {
                }
            }) { Text(if (on) "Wyłącz" else "Włącz") }
        }
    }
}

// ───────────────────────── kamery ─────────────────────────

@Composable
private fun CameraInfo() {
    InfoPage { ctx ->
        val cm = ctx.getSystemService(CameraManager::class.java)
        val rows = mutableListOf<Pair<String, String>>()
        for (id in cm.cameraIdList) {
            val c = cm.getCameraCharacteristics(id)
            fun <T> g(k: CameraCharacteristics.Key<T>): String = s { c.get(k) }
            rows += "## Kamera $id" to ""
            rows += "kierunek" to when (c.get(CameraCharacteristics.LENS_FACING)) {
                CameraCharacteristics.LENS_FACING_FRONT -> "przód"
                CameraCharacteristics.LENS_FACING_BACK -> "tył"
                CameraCharacteristics.LENS_FACING_EXTERNAL -> "zewnętrzna"
                else -> "?"
            }
            rows += "poziom sprzętowy" to when (c.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)) {
                0 -> "LIMITED"; 1 -> "FULL"; 2 -> "LEGACY"; 3 -> "LEVEL_3"; 4 -> "EXTERNAL"; else -> "?"
            }
            rows += "fizyczne kamery" to s { c.physicalCameraIds.ifEmpty { null } }
            rows += "matryca (mm)" to g(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
            rows += "piksele" to g(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
            rows += "ogniskowe (mm)" to g(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            rows += "przysłony" to g(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)
            rows += "min. odl. ostrzenia (1/m)" to g(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
            rows += "zakres ISO" to g(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
            rows += "czas naświetlania (ns)" to g(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
            rows += "stabilizacja optyczna" to g(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
            rows += "zoom cyfrowy maks." to g(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM)
            rows += "możliwości" to s {
                c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.map {
                    when (it) {
                        1 -> "MANUAL_SENSOR"; 2 -> "MANUAL_POST"; 3 -> "RAW"; 6 -> "BURST"
                        9 -> "DEPTH"; 11 -> "LOGICAL_MULTI"; 12 -> "MONOCHROME"; 16 -> "ULTRA_HDR?"
                        else -> "cap$it"
                    }
                }
            }
        }
        rows
    }
}

// ───────────────────────── bateria ─────────────────────────

@Composable
private fun Battery() {
    InfoPage(autoRefreshMs = 2000) { ctx ->
        val bm = ctx.getSystemService(BatteryManager::class.java)
        val i: Intent? = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        listOf(
            "## Z BatteryManager" to "",
            "poziom" to s { "${bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)} %" },
            "prąd chwilowy" to s { "${bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)} µA" },
            "prąd średni" to s { "${bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)} µA" },
            "licznik ładunku" to s { "${bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)} µAh" },
            "energia" to s { "${bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER)} nWh" },
            "ładuje się" to s { bm.isCharging },
            "do naładowania" to s {
                val t = bm.computeChargeTimeRemaining()
                if (t < 0) "nieznany" else "${t / 60000} min"
            },
            "## Z sticky intentu" to "",
            "temperatura" to s { "${i!!.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f} °C" },
            "napięcie" to s { "${i!!.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)} mV" },
            "technologia" to s { i!!.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) },
            "zdrowie" to s {
                when (i!!.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
                    BatteryManager.BATTERY_HEALTH_GOOD -> "dobre"
                    BatteryManager.BATTERY_HEALTH_OVERHEAT -> "przegrzana"
                    BatteryManager.BATTERY_HEALTH_COLD -> "zimna"
                    BatteryManager.BATTERY_HEALTH_DEAD -> "martwa"
                    BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "przepięcie"
                    else -> "nieznane"
                }
            },
            "źródło zasilania" to s {
                when (i!!.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
                    0 -> "bateria"
                    BatteryManager.BATTERY_PLUGGED_AC -> "AC"
                    BatteryManager.BATTERY_PLUGGED_USB -> "USB"
                    BatteryManager.BATTERY_PLUGGED_WIRELESS -> "bezprzewodowo"
                    else -> "inne"
                }
            },
            "liczba cykli (API 34)" to s { if (Build.VERSION.SDK_INT >= 34) i!!.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1) else null },
        )
    }
}

// ───────────────────────── termika ─────────────────────────

@Composable
private fun Thermal() {
    InfoPage(autoRefreshMs = 1500, intro = "Obciąż telefon (np. grą) i patrz jak rośnie status i headroom.") { ctx ->
        val pm = ctx.getSystemService(PowerManager::class.java)
        val names = listOf("NONE", "LIGHT", "MODERATE", "SEVERE", "CRITICAL", "EMERGENCY", "SHUTDOWN")
        listOf(
            "status termiczny" to s { names.getOrElse(pm.currentThermalStatus) { "?" } },
            "headroom (+10 s)" to s { pm.getThermalHeadroom(10).let { if (it.isNaN()) "niedostępny" else "%.2f (1.0 = throttling)".format(it) } },
            "tryb oszczędzania" to s { pm.isPowerSaveMode },
            "Doze (deep idle)" to s { pm.isDeviceIdleMode },
            "Doze lekki" to s { if (Build.VERSION.SDK_INT >= 33) pm.isDeviceLightIdleMode else null },
            "ekran aktywny" to s { pm.isInteractive },
            "wyłączona optymalizacja baterii" to s { pm.isIgnoringBatteryOptimizations(ctx.packageName) },
            "Sustained Performance" to s { pm.isSustainedPerformanceModeSupported },
            "Low Power Standby" to s { if (Build.VERSION.SDK_INT >= 33) pm.isLowPowerStandbyEnabled else null },
            "oszczędzanie lokalizacji" to s { pm.locationPowerSaveMode },
            "reboot userspace" to s { pm.isRebootingUserspaceSupported },
        )
    }
}

// ───────────────────────── radia ─────────────────────────

@Composable
private fun Radios() {
    InfoPage { ctx ->
        val wifi = ctx.applicationContext.getSystemService(WifiManager::class.java)
        val bt = ctx.getSystemService(BluetoothManager::class.java)?.adapter
        val nfc = NfcAdapter.getDefaultAdapter(ctx)
        val pm = ctx.packageManager
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        listOf(
            "## Wi-Fi" to "",
            "802.11n (Wi-Fi 4)" to s { wifi.isWifiStandardSupported(ScanResult.WIFI_STANDARD_11N) },
            "802.11ac (Wi-Fi 5)" to s { wifi.isWifiStandardSupported(ScanResult.WIFI_STANDARD_11AC) },
            "802.11ax (Wi-Fi 6)" to s { wifi.isWifiStandardSupported(ScanResult.WIFI_STANDARD_11AX) },
            "802.11be (Wi-Fi 7)" to s { wifi.isWifiStandardSupported(ScanResult.WIFI_STANDARD_11BE) },
            "pasmo 5 GHz" to s { wifi.is5GHzBandSupported },
            "pasmo 6 GHz" to s { wifi.is6GHzBandSupported },
            "WPA3-SAE" to s { wifi.isWpa3SaeSupported },
            "WPA3 Suite-B" to s { wifi.isWpa3SuiteBSupported },
            "Enhanced Open (OWE)" to s { wifi.isEnhancedOpenSupported },
            "Easy Connect (DPP)" to s { wifi.isEasyConnectSupported },
            "STA + AP naraz" to s { wifi.isStaApConcurrencySupported },
            "TDLS" to s { wifi.isTdlsSupported },
            "RTT do AP" to s { wifi.isDeviceToApRttSupported },
            "## Bluetooth LE" to "",
            "adapter" to if (bt == null) "brak" else "jest",
            "PHY 2M" to s { bt!!.isLe2MPhySupported },
            "PHY Coded (daleki zasięg)" to s { bt!!.isLeCodedPhySupported },
            "rozszerzone rozgłaszanie" to s { bt!!.isLeExtendedAdvertisingSupported },
            "okresowe rozgłaszanie" to s { bt!!.isLePeriodicAdvertisingSupported },
            "max. dane rozgłaszania" to s { bt!!.leMaximumAdvertisingDataLength },
            "LE Audio (API 33)" to s { if (Build.VERSION.SDK_INT >= 33) bt!!.isLeAudioSupported == BluetoothStatusFeature.SUPPORTED else null },
            "## NFC" to "",
            "NFC" to if (nfc == null) "brak" else if (nfc.isEnabled) "włączone" else "wyłączone",
            "Secure NFC" to s { nfc!!.isSecureNfcSupported },
            "## Inne radia (feature flags)" to "",
            "UWB" to pm.hasSystemFeature("android.hardware.uwb").toString(),
            "Wi-Fi Aware" to pm.hasSystemFeature(PackageManager.FEATURE_WIFI_AWARE).toString(),
            "Wi-Fi RTT" to pm.hasSystemFeature(PackageManager.FEATURE_WIFI_RTT).toString(),
            "Wi-Fi Direct" to pm.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT).toString(),
            "Thread" to pm.hasSystemFeature("android.hardware.thread_network").toString(),
            "nadajnik IR" to s { ctx.getSystemService(ConsumerIrManager::class.java)!!.hasIrEmitter() },
            "## Aktywna sieć" to "",
            "downstream" to s { "${caps!!.linkDownstreamBandwidthKbps / 1000} Mb/s" },
            "upstream" to s { "${caps!!.linkUpstreamBandwidthKbps / 1000} Mb/s" },
            "bez limitu transferu" to s { caps!!.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) },
            "zwalidowana (internet działa)" to s { caps!!.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) },
            "VPN" to s { caps!!.hasTransport(NetworkCapabilities.TRANSPORT_VPN) },
            "oszczędzanie danych" to s {
                when (cm.restrictBackgroundStatus) {
                    ConnectivityManager.RESTRICT_BACKGROUND_STATUS_DISABLED -> "wyłączone"
                    ConnectivityManager.RESTRICT_BACKGROUND_STATUS_WHITELISTED -> "włączone, aplikacja na białej liście"
                    ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED -> "włączone"
                    else -> "?"
                }
            },
        )
    }
}

private object BluetoothStatusFeature {
    const val SUPPORTED = 10 // BluetoothStatusCodes.FEATURE_SUPPORTED
}

// ───────────────────────── flagi sprzętowe ─────────────────────────

@Composable
private fun Features() {
    val ctx = LocalContext.current
    val all = remember {
        ctx.packageManager.systemAvailableFeatures
            .map { (it.name ?: "OpenGL ES 0x" + Integer.toHexString(it.reqGlEsVersion)) to it.version }
            .sortedBy { it.first }
    }
    var q by remember { mutableStateOf("") }
    val shown = all.filter { it.first.contains(q, ignoreCase = true) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedTextField(
            value = q,
            onValueChange = { q = it },
            label = { Text("Filtr (np. uwb, vulkan, sensor)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        Text("${shown.size} / ${all.size}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 4.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(shown) { (n, v) -> Mono(if (v != 0) "$n  (v$v)" else n) }
        }
    }
}

// ───────────────────────── audio ─────────────────────────

private fun audioTypeName(t: Int) = when (t) {
    1 -> "earpiece"; 2 -> "głośnik"; 3 -> "słuchawki z mikr."; 4 -> "słuchawki"; 5 -> "line analog"
    6 -> "line digital"; 7 -> "BT SCO"; 8 -> "BT A2DP"; 9 -> "HDMI"; 10 -> "HDMI ARC"; 11 -> "USB"
    12 -> "USB accessory"; 13 -> "dock"; 14 -> "FM"; 15 -> "mikrofon"; 16 -> "FM tuner"; 17 -> "TV tuner"
    18 -> "telefonia"; 19 -> "aux"; 20 -> "IP"; 21 -> "bus"; 22 -> "USB headset"; 23 -> "aparat słuchowy"
    24 -> "głośnik (safe)"; 25 -> "remote submix"; 26 -> "BLE headset"; 27 -> "BLE speaker"
    29 -> "HDMI eARC"; 30 -> "BLE broadcast"
    else -> "typ $t"
}

@Composable
private fun AudioDevices() {
    InfoPage(autoRefreshMs = 3000) { ctx ->
        val am = ctx.getSystemService(AudioManager::class.java)
        val rows = mutableListOf<Pair<String, String>>()
        rows += "## Parametry wyjścia" to ""
        rows += "częstotliwość natywna" to s { am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE) + " Hz" }
        rows += "ramki na bufor" to s { am.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER) }
        rows += "low latency" to ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_AUDIO_LOW_LATENCY).toString()
        rows += "pro audio" to ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_AUDIO_PRO).toString()
        rows += "MIDI" to ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_MIDI).toString()
        rows += "źródło UNPROCESSED" to s { am.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) }
        rows += "haptyka w audio" to s { AudioManager.isHapticPlaybackSupported() }
        rows += "## Dźwięk przestrzenny (API 32)" to ""
        if (Build.VERSION.SDK_INT >= 32) {
            val sp = am.spatializer
            rows += "dostępny" to s { sp.isAvailable }
            rows += "włączony" to s { sp.isEnabled }
            rows += "poziom immersji" to s { sp.immersiveAudioLevel }
            rows += "head tracking" to s { sp.isHeadTrackerAvailable }
        } else rows += "–" to "wymaga API 32"
        rows += "## Mikrofony (fizyczne)" to ""
        try {
            am.microphones.forEachIndexed { i, m ->
                val p = m.position
                rows += "mikrofon $i" to "${m.description}\nlokalizacja=${m.location} poz=(${p.x},${p.y},${p.z}) cm\nczułość=${m.sensitivity} dB  SPL ${m.minSpl}–${m.maxSpl}"
            }
        } catch (t: Throwable) {
            rows += "błąd" to t.javaClass.simpleName
        }
        rows += "## Urządzenia" to ""
        am.getDevices(AudioManager.GET_DEVICES_ALL).forEach { d ->
            rows += "${audioTypeName(d.type)} ${if (d.isSink) "OUT" else "IN"}" to
                "${d.productName} #${d.id}" + s { d.sampleRates.takeIf { it.isNotEmpty() }?.let { "\n" + it.joinToString("/") + " Hz" } ?: "" }
        }
        rows
    }
}

// ───────────────────────── ekran ─────────────────────────

@Composable
private fun DisplayInfo() {
    InfoPage { ctx ->
        val dm = ctx.getSystemService(DisplayManager::class.java)
        val d = dm.getDisplay(Display.DEFAULT_DISPLAY)
        val rows = mutableListOf<Pair<String, String>>()
        rows += "nazwa" to d.name
        rows += "aktualny tryb" to s { d.mode.let { "${it.physicalWidth}×${it.physicalHeight} @ ${"%.2f".format(it.refreshRate)} Hz" } }
        rows += "alternatywne częstotliwości" to s { d.mode.alternativeRefreshRates }
        rows += "szeroki gamut" to s { d.isWideColorGamut }
        rows += "HDR" to s { d.isHdr }
        @Suppress("DEPRECATION")
        run {
            rows += "formaty HDR" to s {
                d.hdrCapabilities.supportedHdrTypes.map {
                    when (it) { 1 -> "Dolby Vision"; 2 -> "HDR10"; 3 -> "HLG"; 4 -> "HDR10+"; else -> "typ$it" }
                }
            }
            rows += "luminancja max/avg/min" to s {
                d.hdrCapabilities.let { "${it.desiredMaxLuminance} / ${it.desiredMaxAverageLuminance} / ${it.desiredMinLuminance} nit" }
            }
        }
        rows += "preferowany gamut" to s { d.preferredWideGamutColorSpace?.name }
        rows += "minimal post-processing (gry)" to s { d.isMinimalPostProcessingSupported }
        rows += "opóźnienie prezentacji" to s { "${d.presentationDeadlineNanos / 1000} µs" }
        rows += "offset vsync aplikacji" to s { "${d.appVsyncOffsetNanos / 1000} µs" }
        rows += "liczba ekranów" to dm.displays.size.toString()
        rows += "## Obsługiwane tryby" to ""
        d.supportedModes.sortedWith(compareBy({ -it.physicalWidth }, { -it.refreshRate })).forEach {
            rows += "tryb ${it.modeId}" to "${it.physicalWidth}×${it.physicalHeight} @ ${"%.2f".format(it.refreshRate)} Hz"
        }
        rows
    }
}

// ───────────────────────── wejście ─────────────────────────

@Composable
private fun InputDevices() {
    InfoPage { _ ->
        val rows = mutableListOf<Pair<String, String>>()
        val srcs = listOf(
            InputDevice.SOURCE_KEYBOARD to "klawiatura", InputDevice.SOURCE_TOUCHSCREEN to "ekran dotykowy",
            InputDevice.SOURCE_MOUSE to "mysz", InputDevice.SOURCE_STYLUS to "rysik", InputDevice.SOURCE_TOUCHPAD to "touchpad",
            InputDevice.SOURCE_TRACKBALL to "trackball", InputDevice.SOURCE_JOYSTICK to "joystick",
            InputDevice.SOURCE_GAMEPAD to "gamepad", InputDevice.SOURCE_DPAD to "dpad", InputDevice.SOURCE_SENSOR to "sensor",
        )
        InputDevice.getDeviceIds().toList().mapNotNull { InputDevice.getDevice(it) }.forEach { d ->
            rows += "## ${d.name}  (#${d.id})" to ""
            rows += "źródła" to srcs.filter { d.supportsSource(it.first) }.joinToString { it.second }
            rows += "vendor:product" to "%04x:%04x".format(d.vendorId, d.productId)
            rows += "wirtualne / mikrofon" to "${d.isVirtual} / ${d.hasMicrophone()}"
            if (Build.VERSION.SDK_INT >= 31) {
                rows += "wibratory" to s { d.vibratorManager.vibratorIds.size }
                rows += "diody (lights)" to s { d.lightsManager.lights.size }
                rows += "bateria" to s { d.batteryState.let { if (it.isPresent) "${(it.capacity * 100).toInt()}%" else "brak" } }
            }
            d.motionRanges.take(8).forEach {
                rows += "oś ${MotionEvent.axisToString(it.axis)}" to "${it.min} … ${it.max} (rozdz. ${it.resolution})"
            }
        }
        rows
    }
}

// ───────────────────────── pamięć ─────────────────────────

@Composable
private fun Storage() {
    InfoPage { ctx ->
        val sm = ctx.getSystemService(StorageManager::class.java)
        val ss = ctx.getSystemService(StorageStatsManager::class.java)
        fun fs(b: Long) = Formatter.formatFileSize(ctx, b)
        val rows = mutableListOf<Pair<String, String>>()
        rows += "## Całość (StorageStatsManager)" to ""
        rows += "pojemność" to s { fs(ss.getTotalBytes(UUID_DEFAULT)) }
        rows += "wolne" to s { fs(ss.getFreeBytes(UUID_DEFAULT)) }
        rows += "do zaalokowania (z czyszczeniem cache)" to s { fs(sm.getAllocatableBytes(UUID_DEFAULT)) }
        rows += "limit cache aplikacji" to s { fs(sm.getCacheQuotaBytes(UUID_DEFAULT)) }
        rows += "rozmiar cache (wszystkie apki)" to s { fs(sm.getCacheSizeBytes(UUID_DEFAULT)) }
        rows += "## StatFs katalogu aplikacji" to ""
        val st = StatFs(ctx.filesDir.path)
        rows += "rozmiar bloku" to "${st.blockSizeLong} B"
        rows += "bloki: wolne / razem" to "${st.availableBlocksLong} / ${st.blockCountLong}"
        rows += "## Wolumeny" to ""
        sm.storageVolumes.forEach { v ->
            rows += "## ${v.getDescription(ctx)}" to ""
            rows += "główny / wymienny / emulowany" to "${v.isPrimary} / ${v.isRemovable} / ${v.isEmulated}"
            rows += "stan" to v.state
            rows += "UUID" to (v.uuid ?: "–")
            rows += "katalog" to s { v.directory?.path }
            rows += "nazwa w MediaStore" to s { v.mediaStoreVolumeName }
        }
        rows += "## Inne" to ""
        rows += "emulowane zewn." to s { Environment.isExternalStorageEmulated() }
        rows += "getExternalFilesDirs" to s { ctx.getExternalFilesDirs(null).filterNotNull().joinToString("\n") { it.path } }
        rows += "MediaStore: wolumeny" to s { MediaStore.getExternalVolumeNames(ctx) }
        rows += "MediaStore: wersja" to s { MediaStore.getVersion(ctx) }
        rows += "MediaStore: generacja" to s { MediaStore.getGeneration(ctx, MediaStore.VOLUME_EXTERNAL_PRIMARY) }
        rows
    }
}

// ───────────────────────── keystore ─────────────────────────

@Composable
private fun Keystore() {
    val ctx = LocalContext.current
    var result by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    fun generate(strongBox: Boolean) {
        val alias = if (strongBox) "rare_demo_sb" else "rare_demo_tee"
        result = try {
            val b = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
            if (strongBox) b.setIsStrongBoxBacked(true)
            val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            kg.init(b.build())
            val key = kg.generateKey()
            val info = SecretKeyFactory.getInstance(key.algorithm, "AndroidKeyStore").getKeySpec(key, KeyInfo::class.java) as KeyInfo
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
            listOf(
                "żądany StrongBox" to strongBox.toString(),
                "poziom bezpieczeństwa" to when (info.securityLevel) {
                    KeyProperties.SECURITY_LEVEL_SOFTWARE -> "SOFTWARE"
                    KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT -> "TRUSTED_ENVIRONMENT (TEE)"
                    KeyProperties.SECURITY_LEVEL_STRONGBOX -> "STRONGBOX"
                    else -> "?"
                },
                "wymaga uwierzytelnienia" to info.isUserAuthenticationRequired.toString(),
                "rozmiar klucza" to "${info.keySize} bit",
            )
        } catch (t: Throwable) {
            listOf("błąd" to "${t.javaClass.simpleName}: ${t.message}")
        }
    }

    Page {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { generate(false) }) { Text("Klucz w TEE") }
            Button(onClick = { generate(true) }) { Text("Klucz w StrongBox") }
        }
        if (result.isNotEmpty()) KV(result)
        val pm = ctx.packageManager
        val bio = ctx.getSystemService(BiometricManager::class.java)
        fun can(a: Int) = s {
            when (bio.canAuthenticate(a)) {
                BiometricManager.BIOMETRIC_SUCCESS -> "gotowa"
                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> "brak zapisanych danych"
                BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> "brak sprzętu"
                BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> "sprzęt niedostępny"
                else -> "kod ${bio.canAuthenticate(a)}"
            }
        }
        KV(
            listOf(
                "## Sprzęt i biometria" to "",
                "StrongBox w telefonie" to pm.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE).toString(),
                "linie papilarne" to pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT).toString(),
                "twarz" to pm.hasSystemFeature("android.hardware.biometrics.face").toString(),
                "tęczówka" to pm.hasSystemFeature("android.hardware.biometrics.iris").toString(),
                "biometria STRONG" to can(BiometricManager.Authenticators.BIOMETRIC_STRONG),
                "biometria WEAK" to can(BiometricManager.Authenticators.BIOMETRIC_WEAK),
                "blokada ekranu ustawiona" to s { ctx.getSystemService(KeyguardManager::class.java).isDeviceSecure },
            ),
        )
    }
}
