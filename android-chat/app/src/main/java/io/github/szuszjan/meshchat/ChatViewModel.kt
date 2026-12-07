package io.github.szuszjan.meshchat

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.security.SecureRandom
import java.util.UUID

class ChatViewModel(app: Application) : AndroidViewModel(app) {
    val identity: Identity
    val wifi = WifiTransport(app)
    val ble = BleTransport(app)

    private val transports = mapOf(Via.WIFI to wifi as Transport, Via.BLE to ble as Transport)
    private val known = MutableStateFlow<Map<String, String>>(emptyMap())
    private val seen = HashSet<String>()
    private var started = false

    val messages = MutableStateFlow<List<ChatMessage>>(emptyList())

    val peers: StateFlow<List<Peer>> = combine(wifi.peers, ble.peers, known) { w, b, k ->
        (w.keys + b.keys + k.keys).distinct().map { uid ->
            Peer(uid, w[uid]?.name ?: b[uid]?.name ?: k[uid] ?: uid, uid in w, uid in b)
        }.sortedBy { it.name.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        val prefs = app.getSharedPreferences("meshchat", 0)
        val uid = prefs.getString("uid", null) ?: ByteArray(4).also { SecureRandom().nextBytes(it) }
            .joinToString("") { "%02x".format(it) }.also { prefs.edit().putString("uid", it).apply() }
        val name = prefs.getString("name", null) ?: (Build.MODEL ?: "Android").take(16)
        identity = Identity(uid, name)
    }

    fun start() {
        if (started) return
        started = true
        transports.forEach { (via, t) -> t.start(identity) { p -> onIncoming(via, p) } }
    }

    override fun onCleared() { transports.values.forEach { it.stop() } }

    private fun onIncoming(via: Via, p: Wire.Packet) {
        synchronized(seen) { if (!seen.add(p.id)) return }
        known.update { it + (p.uid to p.name) }
        messages.update { it + ChatMessage(p.id, p.uid, p.text, p.ts, mine = false, via = via) }
    }

    fun send(peerUid: String, via: Via, text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        val id = UUID.randomUUID().toString()
        val ts = System.currentTimeMillis()
        messages.update { it + ChatMessage(id, peerUid, t, ts, mine = true, via = via) }
        viewModelScope.launch {
            val res = transports.getValue(via).send(peerUid, Wire.encode(identity, id, t, ts))
            if (res.isFailure) messages.update { l -> l.map { if (it.id == id) it.copy(failed = true) else it } }
        }
    }
}
