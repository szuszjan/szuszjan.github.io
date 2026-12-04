# Rare Android Lab

Aplikacja na Androida (Kotlin + Jetpack Compose) z **48 małymi demami rzadko używanych API i funkcji Androida**. Mobilny odpowiednik [Web Lab](../lab/). Każde demo to osobny ekran: jedne czytają ukryte parametry sprzętu, inne pozwalają coś wypróbować (haptyka, shader AGSL, theremin, kafelek Szybkich ustawień, skróty, StrictMode…).

- `minSdk` 26, `targetSdk` 35. Demo wymagające nowszego Androida są na liście przyciemnione i pokazują, jakiego API potrzebują.
- Prawie nic nie wymaga uprawnień (wibracje, powiadomienia 13+ i ukrywanie nakładek są w manifeście, reszta działa bez zgód).
- Skróty z ekranu głównego otwierają konkretne demo (`Intent` z extra `demo=<id>`).

## Instalacja

APK (debug, podpisany kluczem debug) buduje GitHub Actions (`.github/workflows/android-lab.yml`):

- po scaleniu do `main` powstaje release **android-latest** z plikiem `rare-android-lab.apk`. Pobierz go na telefonie i zainstaluj (włącz „instaluj z nieznanych źródeł”),
- każdy push zmieniający `android-lab/` zostawia APK w artefaktach uruchomienia workflow.

## Budowanie lokalnie

```bash
cd android-lab
./gradlew :app:assembleDebug     # wymaga JDK 17 i Android SDK (platforma 35)
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Albo otwórz katalog `android-lab/` w Android Studio.

## Lista demo

### Czujniki

| Demo | API | Min. Android API |
|---|---|---|
| Barometr i wysokość | `Sensor.TYPE_PRESSURE · SensorManager.getAltitude()` | 26 |
| Światło i zbliżeniowy | `TYPE_LIGHT · TYPE_PROXIMITY · Sensor.getMaximumRange()` | 26 |
| Kompas z wektora rotacji | `TYPE_ROTATION_VECTOR · getRotationMatrixFromVector() · getOrientation()` | 26 |
| Wszystkie czujniki telefonu | `SensorManager.getSensorList(TYPE_ALL) · Sensor.getReportingMode()` | 26 |
| Czujniki wyzwalane (one-shot) | `TriggerEventListener · requestTriggerSensor() · TYPE_SIGNIFICANT_MOTION` | 26 |

### Sprzęt

| Demo | API | Min. Android API |
|---|---|---|
| Haptyka: kompozycje wibracji | `VibrationEffect.startComposition() · PRIMITIVE_* · createPredefined()` | 30 |
| Latarka z regulacją jasności | `CameraManager.turnOnTorchWithStrengthLevel() · TorchCallback` | 26 |
| Parametry aparatów (Camera2) | `CameraCharacteristics · getPhysicalCameraIds() · SENSOR_INFO_*` | 26 |
| Bateria: prąd, energia, temperatura | `BatteryManager.getLongProperty() · BATTERY_PROPERTY_* · EXTRA_TEMPERATURE` | 26 |
| Termika i tryby zasilania | `PowerManager.getCurrentThermalStatus() · getThermalHeadroom() · isDeviceIdleMode` | 29 |
| Możliwości radiowe: Wi-Fi 6/7, BLE, NFC | `WifiManager.isWifiStandardSupported() · BluetoothAdapter.isLe2MPhySupported() · NfcAdapter` | 30 |
| Wszystkie flagi sprzętowe i systemowe | `PackageManager.getSystemAvailableFeatures()` | 26 |
| Urządzenia audio, mikrofony, spatializer | `AudioManager.getDevices() · getMicrophones() · getSpatializer()` | 26 |
| Tryby ekranu: Hz, HDR, gamut | `Display.getSupportedModes() · getHdrCapabilities() · isWideColorGamut` | 26 |
| Urządzenia wejściowe | `InputDevice.getDeviceIds() · getMotionRanges() · getLightsManager()` | 26 |
| Pamięć masowa i wolumeny | `StorageManager.getStorageVolumes() · StorageStatsManager · MediaStore.getExternalVolumeNames()` | 26 |
| Klucze w TEE i StrongBox | `KeyGenParameterSpec.setIsStrongBoxBacked() · KeyInfo.getSecurityLevel() · BiometricManager` | 30 |

### Multimedia

| Demo | API | Min. Android API |
|---|---|---|
| Kodeki wideo i audio w układzie | `MediaCodecList(ALL_CODECS) · MediaCodecInfo.isHardwareAccelerated()` | 26 |
| DRM: Widevine L1/L3, HDCP | `MediaDrm · isCryptoSchemeSupported() · getConnectedHdcpLevel()` | 28 |
| Silniki TTS i rozpoznawanie mowy | `TextToSpeech.getEngines() · getVoices() · SpeechRecognizer.isOnDeviceRecognitionAvailable()` | 26 |
| Tony DTMF i sygnały telefoniczne | `ToneGenerator · TONE_DTMF_* · TONE_SUP_* · TONE_CDMA_*` | 26 |
| Theremin na AudioTrack (low latency) | `AudioTrack.Builder().setPerformanceMode(LOW_LATENCY) · ENCODING_PCM_FLOAT` | 26 |
| Formaty obrazu: WebP / PNG / JPEG | `Bitmap.CompressFormat.WEBP_LOSSY / WEBP_LOSSLESS · ImageDecoder` | 30 |
| Przestrzenie barw: Display P3, BT.2020 | `android.graphics.ColorSpace · Color.convert() · Window.setColorMode()` | 26 |
| Shader AGSL na GPU | `android.graphics.RuntimeShader · ShaderBrush · setFloatUniform()` | 33 |

### Grafika, tekst i wejście

| Demo | API | Min. Android API |
|---|---|---|
| Inteligentne rozpoznawanie tekstu | `TextClassificationManager · TextClassifier.generateLinks() · TextLinks` | 28 |
| ICU: liczby, listy, jednostki, liczba mnoga | `android.icu.text.CompactDecimalFormat · NumberFormat · ListFormatter · MeasureFormat · PluralRules · Transliterator` | 24 |
| Dzisiaj w kalendarzach świata | `android.icu.text.DateFormat · ULocale("pl@calendar=hebrew")` | 24 |
| OpenType i czcionki zmienne | `TextStyle.fontFeatureSettings · TextView.setFontVariationSettings() · FontWeight(1..1000)` | 26 |
| Jakie emoji i pisma zna ten telefon? | `Paint.hasGlyph() · UCharacter.getUnicodeVersion()` | 24 |
| Kursory myszy (21 typów) | `PointerIcon.getSystemIcon() · PointerIcon.create(bitmap) · Modifier.pointerHoverIcon` | 24 |
| Inspektor dotyku i rysika | `MotionEvent: getToolType · getPressure · getTouchMajor · getClassification · getHistorySize` | 29 |
| Insety, wycięcia i zaokrąglone rogi | `WindowInsets.Type · getRoundedCorner() · DisplayCutout · WindowMetrics · Configuration` | 31 |
| Sztuczki okna: jasność, PiP, HDR | `Window.setHideOverlayWindows() · enterPictureInPictureMode() · setColorMode() · preferredRefreshRate` | 31 |
| Mierniki klatek (jank) | `Window.addOnFrameMetricsAvailableListener() · FrameMetrics.TOTAL_DURATION` | 26 |

### System

| Demo | API | Min. Android API |
|---|---|---|
| Schowek z flagą „wrażliwe” | `ClipDescription.EXTRA_IS_SENSITIVE · ClipboardManager.addPrimaryClipChangedListener` | 24 |
| Skróty na ekranie głównym | `ShortcutManager.requestPinShortcut() · setDynamicShortcuts() · Icon.createWithAdaptiveBitmap` | 26 |
| Kafelek Szybkich ustawień | `TileService · StatusBarManager.requestAddTileService()` | 33 |
| Powiadomienie-stoper i stan powiadomień | `Notification.Builder.setChronometerCountDown() · setTimeoutAfter() · NotificationManager.getActiveNotifications()` | 26 |
| Język per aplikacja | `LocaleManager.setApplicationLocales() · locale-config` | 33 |
| Role systemowe (domyślne aplikacje) | `RoleManager.isRoleAvailable() · isRoleHeld() · createRequestRoleIntent()` | 29 |
| Ukryte wartości ustawień | `Settings.Global / System / Secure.getString()` | 26 |
| Proces, ART, pamięć i powody śmierci | `Debug.getRuntimeStats() · ApplicationExitInfo · Debug.MemoryInfo.getMemoryStats()` | 30 |
| StrictMode z listenerem naruszeń | `StrictMode.ThreadPolicy.Builder.penaltyListener() · noteSlowCall()` | 28 |
| Akcja w menu zaznaczania innych aplikacji | `Intent.ACTION_PROCESS_TEXT · EXTRA_PROCESS_TEXT_READONLY` | 23 |
| Panele systemowe i głębokie linki do ustawień | `Settings.Panel.ACTION_INTERNET_CONNECTIVITY · ACTION_VOLUME · ACTION_NIGHT_DISPLAY_SETTINGS` | 29 |
| Photo Picker bez uprawnień | `ActivityResultContracts.PickMultipleVisualMedia · MediaStore.getPickImagesMaxLimit()` | 28 |
| Build, partycje i właściwości systemu | `Build.SOC_MODEL · getFingerprintedPartitions() · MEDIA_PERFORMANCE_CLASS · getprop` | 29 |

## Struktura

- `app/src/main/java/.../Registry.kt` – lista wszystkich demo i kategorie,
- `app/src/main/java/.../demos/` – demo pogrupowane po kategoriach (jedna funkcja `@Composable` na demo),
- `ProcessTextActivity` – akcja w menu zaznaczania tekstu w innych aplikacjach,
- `RareTileService` – kafelek Szybkich ustawień.

Aby dodać demo: dopisz `Demo(id, kategoria, tytuł, api, opis) { TwojeDemo() }` do jednej z list w `demos/`.
