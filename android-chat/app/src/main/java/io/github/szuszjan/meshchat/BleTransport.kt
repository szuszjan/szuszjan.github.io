package io.github.szuszjan.meshchat

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Czat przez BLE. Każde urządzenie jest jednocześnie:
 *  - peryferium: reklamuje usługę SERVICE (+ uid i nazwę w scan response) i ma serwer GATT z jedną
 *    charakterystyką RX (zapis),
 *  - centralą: skanuje, a przy wysyłaniu łączy się, zapisuje wiadomość we fragmentach i rozłącza.
 * Fragment = [flaga][bajty], flaga 1 = ostatni fragment. Rozmiar fragmentu wynika z MTU.
 */
@SuppressLint("MissingPermission")
class BleTransport(ctx: Context) : Transport {
    override val via = Via.BLE
    private val _peers = MutableStateFlow<Map<String, PeerInfo>>(emptyMap())
    override val peers: StateFlow<Map<String, PeerInfo>> = _peers
    private val _status = MutableStateFlow("BLE: wyłączone")
    override val status: StateFlow<String> = _status

    private val app = ctx.applicationContext
    private val mgr = app.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val devices = ConcurrentHashMap<String, BluetoothDevice>()
    private val lastSeen = ConcurrentHashMap<String, Long>()
    private val assembling = ConcurrentHashMap<String, ByteArrayOutputStream>()
    private val sendMutex = Mutex()

    private var scope: CoroutineScope? = null
    private var gattServer: BluetoothGattServer? = null
    private var advCb: AdvertiseCallback? = null
    private var scanCb: ScanCallback? = null

    companion object {
        val SERVICE: UUID = UUID.fromString("7c0f6a10-5b7e-4f4e-9d2a-3a6b1c0de001")
        val RX: UUID = UUID.fromString("7c0f6a10-5b7e-4f4e-9d2a-3a6b1c0de002")
        const val MFG_ID = 0xFFFF
        const val MAX_MESSAGE = 16 * 1024
        const val STALE_MS = 25_000L
    }

    override fun start(self: Identity, onPacket: (Wire.Packet) -> Unit) {
        if (scope != null) return
        val adapter = mgr.adapter
        if (adapter == null || !app.packageManager.hasSystemFeature("android.hardware.bluetooth_le")) {
            _status.value = "BLE: brak sprzętu"; return
        }
        if (!adapter.isEnabled) { _status.value = "BLE: włącz Bluetooth"; return }
        val sc = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            startServer(onPacket)
            startAdvertising(adapter, self)
            startScanning(adapter, self)
        } catch (e: SecurityException) {
            _status.value = "BLE: brak uprawnień"; runCatching { stop() }; return
        } catch (e: Exception) {
            _status.value = "BLE: błąd (${e.message})"; runCatching { stop() }; return
        }
        scope = sc
        sc.launch {
            while (true) {
                delay(5000)
                val now = System.currentTimeMillis()
                val gone = lastSeen.filterValues { now - it > STALE_MS }.keys
                if (gone.isNotEmpty()) {
                    gone.forEach { lastSeen.remove(it); devices.remove(it) }
                    _peers.update { it - gone }
                }
            }
        }
    }

    private fun startServer(onPacket: (Wire.Packet) -> Unit) {
        val cb = object : BluetoothGattServerCallback() {
            override fun onCharacteristicWriteRequest(
                device: BluetoothDevice, requestId: Int, characteristic: BluetoothGattCharacteristic,
                preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray?,
            ) {
                var status = BluetoothGatt.GATT_SUCCESS
                if (characteristic.uuid == RX && value != null && value.isNotEmpty()) {
                    val buf = assembling.getOrPut(device.address) { ByteArrayOutputStream() }
                    buf.write(value, 1, value.size - 1)
                    if (buf.size() > MAX_MESSAGE) {
                        assembling.remove(device.address); status = BluetoothGatt.GATT_FAILURE
                    } else if (value[0].toInt() == 1) {
                        assembling.remove(device.address)
                        Wire.decode(buf.toByteArray().toString(Charsets.UTF_8))?.let(onPacket)
                    }
                }
                if (responseNeeded) gattServer?.sendResponse(device, requestId, status, offset, value)
            }

            override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_DISCONNECTED) assembling.remove(device.address)
            }
        }
        val server = mgr.openGattServer(app, cb) ?: error("openGattServer zwrócił null")
        val service = BluetoothGattService(SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        service.addCharacteristic(
            BluetoothGattCharacteristic(
                RX,
                BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
                BluetoothGattCharacteristic.PERMISSION_WRITE,
            )
        )
        server.addService(service)
        gattServer = server
    }

    private fun startAdvertising(adapter: BluetoothAdapter, self: Identity) {
        val adv = adapter.bluetoothLeAdvertiser ?: error("brak advertisera (telefon nie wspiera?)")
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(true).setTimeout(0).build()
        val data = AdvertiseData.Builder().setIncludeDeviceName(false).addServiceUuid(ParcelUuid(SERVICE)).build()
        val resp = AdvertiseData.Builder().setIncludeDeviceName(false)
            .addManufacturerData(MFG_ID, manufacturerPayload(self)).build()
        val cb = object : AdvertiseCallback() {
            override fun onStartSuccess(s: AdvertiseSettings) { _status.value = "BLE: aktywne" }
            override fun onStartFailure(code: Int) { _status.value = "BLE: reklamowanie nieudane ($code)" }
        }
        advCb = cb
        adv.startAdvertising(settings, data, resp, cb)
    }

    /** 4 bajty uid + nazwa UTF-8 (maks. 16 bajtów, ucinana na granicy znaku). */
    private fun manufacturerPayload(self: Identity): ByteArray {
        val uid = ByteArray(4) { i -> self.uid.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        var name = self.name
        while (name.toByteArray(Charsets.UTF_8).size > 16) name = name.dropLast(1)
        return uid + name.toByteArray(Charsets.UTF_8)
    }

    private fun startScanning(adapter: BluetoothAdapter, self: Identity) {
        val scanner = adapter.bluetoothLeScanner ?: error("brak skanera")
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(SERVICE)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        val cb = object : ScanCallback() {
            override fun onScanResult(type: Int, r: ScanResult) {
                val m = r.scanRecord?.getManufacturerSpecificData(MFG_ID) ?: return
                if (m.size < 4) return
                val uid = m.take(4).joinToString("") { "%02x".format(it) }
                if (uid == self.uid) return
                val name = m.copyOfRange(4, m.size).toString(Charsets.UTF_8).ifBlank { uid }
                devices[uid] = r.device
                lastSeen[uid] = System.currentTimeMillis()
                _peers.update { it + (uid to PeerInfo(uid, name)) }
            }
            override fun onScanFailed(code: Int) { _status.value = "BLE: skanowanie nieudane ($code)" }
        }
        scanCb = cb
        scanner.startScan(listOf(filter), settings, cb)
    }

    override fun stop() {
        scanCb?.let { runCatching { mgr.adapter?.bluetoothLeScanner?.stopScan(it) } }
        advCb?.let { runCatching { mgr.adapter?.bluetoothLeAdvertiser?.stopAdvertising(it) } }
        runCatching { gattServer?.close() }
        scanCb = null; advCb = null; gattServer = null
        scope?.cancel(); scope = null
        devices.clear(); lastSeen.clear(); assembling.clear()
        _peers.value = emptyMap()
        _status.value = "BLE: wyłączone"
    }

    override suspend fun send(peerUid: String, payload: String): Result<Unit> = sendMutex.withLock {
        withContext(Dispatchers.Main) { // callbacki GATT i tak przychodzą z wątku binder; Main tylko dla connectGatt
            runCatching {
                val dev = devices[peerUid] ?: error("Brak urządzenia BLE w zasięgu")
                val data = payload.toByteArray(Charsets.UTF_8)
                require(data.size <= MAX_MESSAGE) { "Wiadomość za długa dla BLE" }
                val session = GattSession(app, dev)
                try {
                    session.connect()
                    session.writeAll(data)
                } finally {
                    session.close()
                }
            }
        }
    }

    private sealed interface Ev {
        data class Conn(val ok: Boolean) : Ev
        data class Mtu(val mtu: Int) : Ev
        data class Svc(val ok: Boolean) : Ev
        data class Wr(val ok: Boolean) : Ev
    }

    /** Jednorazowa sesja klienta GATT: connect -> MTU -> discover -> zapisy -> disconnect. */
    private class GattSession(val ctx: Context, val dev: BluetoothDevice) {
        private val events = Channel<Ev>(Channel.UNLIMITED)
        private var gatt: BluetoothGatt? = null
        private var rx: BluetoothGattCharacteristic? = null
        private var mtu = 23

        private val cb = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                events.trySend(Ev.Conn(status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED))
            }
            override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
                events.trySend(Ev.Mtu(if (status == BluetoothGatt.GATT_SUCCESS) mtu else 23))
            }
            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                events.trySend(Ev.Svc(status == BluetoothGatt.GATT_SUCCESS))
            }
            override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
                events.trySend(Ev.Wr(status == BluetoothGatt.GATT_SUCCESS))
            }
        }

        private suspend inline fun <reified T : Ev> await(): T {
            while (true) {
                val e = withTimeout(8000) { events.receive() }
                if (e is T) return e
                if (e is Ev.Conn && !e.ok) error("Rozłączono")
            }
        }

        suspend fun connect() {
            val g = dev.connectGatt(ctx, false, cb, BluetoothDevice.TRANSPORT_LE)
            gatt = g
            check(await<Ev.Conn>().ok) { "Nie udało się połączyć" }
            if (g.requestMtu(185)) mtu = await<Ev.Mtu>().mtu
            check(g.discoverServices()) { "discoverServices odrzucone" }
            check(await<Ev.Svc>().ok) { "Błąd wykrywania usług" }
            rx = g.getService(SERVICE)?.getCharacteristic(RX) ?: error("Urządzenie nie ma usługi czatu")
        }

        @Suppress("DEPRECATION")
        suspend fun writeAll(data: ByteArray) {
            val g = gatt!!
            val ch = rx!!
            val chunk = (mtu - 4).coerceAtLeast(1)
            var off = 0
            do {
                val end = minOf(off + chunk, data.size)
                val last = end >= data.size
                val value = byteArrayOf(if (last) 1 else 0) + data.copyOfRange(off, end)
                val started = if (Build.VERSION.SDK_INT >= 33) {
                    g.writeCharacteristic(ch, value, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothStatusCodes.SUCCESS
                } else {
                    ch.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                    ch.value = value
                    g.writeCharacteristic(ch)
                }
                check(started) { "Zapis odrzucony" }
                check(await<Ev.Wr>().ok) { "Błąd zapisu" }
                off = end
            } while (!last)
        }

        fun close() {
            runCatching { gatt?.disconnect() }
            runCatching { gatt?.close() }
        }
    }
}
