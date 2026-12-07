package io.github.szuszjan.meshchat

import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

enum class Via(val label: String) { WIFI("Wi-Fi"), BLE("BLE") }

data class Identity(val uid: String, val name: String)

/** Peer widziany przez jeden transport. */
data class PeerInfo(val uid: String, val name: String)

/** Peer po scaleniu transportów: ta sama osoba może być osiągalna przez Wi-Fi i BLE. */
data class Peer(val uid: String, val name: String, val wifi: Boolean, val ble: Boolean)

data class ChatMessage(
    val id: String,
    val peerUid: String,
    val text: String,
    val ts: Long,
    val mine: Boolean,
    val via: Via,
    val failed: Boolean = false,
)

/** Format wiadomości po kablu/eterze: jedna linia JSON, UTF-8. */
object Wire {
    data class Packet(val uid: String, val name: String, val id: String, val text: String, val ts: Long)

    fun encode(self: Identity, id: String, text: String, ts: Long): String =
        JSONObject().put("u", self.uid).put("n", self.name).put("i", id).put("t", text).put("ts", ts).toString()

    fun decode(s: String): Packet? = runCatching {
        val o = JSONObject(s)
        Packet(o.getString("u"), o.getString("n"), o.getString("i"), o.getString("t"), o.optLong("ts", System.currentTimeMillis()))
    }.getOrNull()
}

interface Transport {
    val via: Via
    val peers: StateFlow<Map<String, PeerInfo>>
    val status: StateFlow<String>
    fun start(self: Identity, onPacket: (Wire.Packet) -> Unit)
    fun stop()
    suspend fun send(peerUid: String, payload: String): Result<Unit>
}
