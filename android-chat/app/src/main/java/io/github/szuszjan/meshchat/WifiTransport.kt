package io.github.szuszjan.meshchat

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Czat w sieci lokalnej (ten sam router/hotspot): wykrywanie przez mDNS (NsdManager),
 * wiadomości przez zwykłe gniazda TCP (jedna wiadomość = jedno połączenie, writeUTF).
 */
class WifiTransport(ctx: Context) : Transport {
    override val via = Via.WIFI
    private val _peers = MutableStateFlow<Map<String, PeerInfo>>(emptyMap())
    override val peers: StateFlow<Map<String, PeerInfo>> = _peers
    private val _status = MutableStateFlow("Wi-Fi: wyłączone")
    override val status: StateFlow<String> = _status

    private val nsd = ctx.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val targets = ConcurrentHashMap<String, InetSocketAddress>()
    private val resolveQueue = Channel<NsdServiceInfo>(Channel.UNLIMITED)
    private var scope: CoroutineScope? = null
    private var server: ServerSocket? = null
    private var regListener: NsdManager.RegistrationListener? = null
    private var discListener: NsdManager.DiscoveryListener? = null

    private companion object {
        const val TYPE = "_meshchat._tcp."
        const val PREFIX = "mc-"
    }

    override fun start(self: Identity, onPacket: (Wire.Packet) -> Unit) {
        if (scope != null) return
        val sc = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = sc
        val ss = runCatching { ServerSocket(0) }.getOrElse { _status.value = "Wi-Fi: błąd gniazda (${it.message})"; return }
        server = ss

        sc.launch {
            while (true) {
                val s = runCatching { ss.accept() }.getOrNull() ?: break
                launch { handle(s, onPacket) }
            }
        }

        val info = NsdServiceInfo().apply {
            serviceName = PREFIX + self.uid
            serviceType = TYPE
            port = ss.localPort
            setAttribute("n", self.name)
        }
        regListener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(i: NsdServiceInfo) { _status.value = "Wi-Fi: aktywne (port ${ss.localPort})" }
            override fun onRegistrationFailed(i: NsdServiceInfo, code: Int) { _status.value = "Wi-Fi: rejestracja nieudana ($code)" }
            override fun onServiceUnregistered(i: NsdServiceInfo) {}
            override fun onUnregistrationFailed(i: NsdServiceInfo, code: Int) {}
        }
        nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, regListener)

        discListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onStartDiscoveryFailed(t: String, code: Int) { _status.value = "Wi-Fi: wyszukiwanie nieudane ($code)" }
            override fun onStopDiscoveryFailed(t: String, code: Int) {}
            override fun onServiceFound(i: NsdServiceInfo) {
                val uid = uidOf(i)
                if (uid != null && uid != self.uid) resolveQueue.trySend(i)
            }
            override fun onServiceLost(i: NsdServiceInfo) {
                val uid = uidOf(i) ?: return
                targets.remove(uid)
                _peers.update { it - uid }
            }
        }
        nsd.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, discListener)

        // NsdManager pozwala rozwiązywać tylko jedną usługę naraz, więc kolejka.
        sc.launch {
            for (found in resolveQueue) {
                val r = withTimeoutOrNull(5000) { resolve(found) } ?: continue
                val uid = uidOf(r) ?: continue
                val host = r.host ?: continue
                targets[uid] = InetSocketAddress(host, r.port)
                val name = r.attributes["n"]?.toString(Charsets.UTF_8)?.ifBlank { null } ?: uid
                _peers.update { it + (uid to PeerInfo(uid, name)) }
            }
        }
    }

    private fun uidOf(i: NsdServiceInfo): String? =
        i.serviceName?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)?.substringBefore(' ')

    @Suppress("DEPRECATION")
    private suspend fun resolve(i: NsdServiceInfo): NsdServiceInfo? = suspendCancellableCoroutine { c ->
        nsd.resolveService(i, object : NsdManager.ResolveListener {
            override fun onResolveFailed(s: NsdServiceInfo, code: Int) { if (c.isActive) c.resume(null) }
            override fun onServiceResolved(s: NsdServiceInfo) { if (c.isActive) c.resume(s) }
        })
    }

    private fun handle(s: Socket, onPacket: (Wire.Packet) -> Unit) {
        runCatching {
            s.soTimeout = 10_000
            DataInputStream(s.getInputStream().buffered()).use { input ->
                Wire.decode(input.readUTF())?.let(onPacket)
            }
        }
        runCatching { s.close() }
    }

    override fun stop() {
        regListener?.let { runCatching { nsd.unregisterService(it) } }
        discListener?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        regListener = null; discListener = null
        runCatching { server?.close() }
        server = null
        scope?.cancel(); scope = null
        targets.clear(); _peers.value = emptyMap()
        _status.value = "Wi-Fi: wyłączone"
    }

    override suspend fun send(peerUid: String, payload: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val addr = targets[peerUid] ?: error("Brak adresu Wi-Fi tego urządzenia")
            Socket().use { s ->
                s.connect(addr, 3000)
                DataOutputStream(s.getOutputStream()).apply { writeUTF(payload); flush() }
                Unit
            }
        }
    }
}
