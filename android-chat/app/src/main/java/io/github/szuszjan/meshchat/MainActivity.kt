package io.github.szuszjan.meshchat

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private val vm: ChatViewModel by viewModels()

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.start() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val needed = if (Build.VERSION.SDK_INT >= 31) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT)
        } else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        permissions.launch(needed)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize().systemBarsPadding().imePadding()) { App(vm) } } }
    }
}

@Composable
private fun App(vm: ChatViewModel) {
    val peers by vm.peers.collectAsState()
    val messages by vm.messages.collectAsState()
    val wifiStatus by vm.wifi.status.collectAsState()
    val bleStatus by vm.ble.status.collectAsState()
    var open by remember { mutableStateOf<String?>(null) }
    BackHandler(open != null) { open = null }

    val peer = peers.firstOrNull { it.uid == open }
    if (peer != null) {
        ChatScreen(peer, messages.filter { it.peerUid == peer.uid }, onBack = { open = null }) { via, text -> vm.send(peer.uid, via, text) }
    } else {
        PeerList(vm.identity, peers, wifiStatus, bleStatus) { open = it }
    }
}

@Composable
private fun PeerList(me: Identity, peers: List<Peer>, wifi: String, ble: String, onOpen: (String) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("MeshChat", style = MaterialTheme.typography.headlineMedium)
        Text("Ty: ${me.name} (${me.uid})", style = MaterialTheme.typography.bodySmall)
        Text(wifi, style = MaterialTheme.typography.bodySmall)
        Text(ble, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(12.dp))
        if (peers.isEmpty()) {
            Text("Szukam urządzeń w pobliżu… Uruchom aplikację na drugim telefonie (ta sama sieć Wi-Fi lub zasięg BLE).")
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(peers, key = { it.uid }) { p ->
                Card(Modifier.fillMaxWidth().clickable { onOpen(p.uid) }) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.titleMedium)
                            Text(p.uid, style = MaterialTheme.typography.bodySmall)
                        }
                        if (p.wifi) AssistChip(onClick = {}, label = { Text("Wi-Fi") })
                        Spacer(Modifier.width(4.dp))
                        if (p.ble) AssistChip(onClick = {}, label = { Text("BLE") })
                        if (!p.wifi && !p.ble) Text("poza zasięgiem", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatScreen(peer: Peer, msgs: List<ChatMessage>, onBack: () -> Unit, onSend: (Via, String) -> Unit) {
    var via by remember(peer.uid) { mutableStateOf(if (peer.wifi || !peer.ble) Via.WIFI else Via.BLE) }
    var text by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    LaunchedEffect(msgs.size) { if (msgs.isNotEmpty()) list.animateScrollToItem(msgs.lastIndex) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Wróć") }
            Text(peer.name, style = MaterialTheme.typography.titleLarge)
        }
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Wyślij przez:", Modifier.align(Alignment.CenterVertically))
            FilterChip(selected = via == Via.WIFI, onClick = { via = Via.WIFI }, label = { Text("Wi-Fi") }, enabled = peer.wifi)
            FilterChip(selected = via == Via.BLE, onClick = { via = Via.BLE }, label = { Text("BLE") }, enabled = peer.ble)
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(12.dp), state = list, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(msgs, key = { it.id }) { m ->
                Box(Modifier.fillMaxWidth(), contentAlignment = if (m.mine) Alignment.CenterEnd else Alignment.CenterStart) {
                    Column(
                        Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (m.mine) Color(0xFFD7EEF2) else Color(0xFFEDEDED)).padding(10.dp)
                    ) {
                        Text(m.text)
                        Text(
                            m.via.label + if (m.failed) " · nie wysłano" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (m.failed) Color(0xFFB00020) else Color.Gray,
                        )
                    }
                }
            }
        }
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(text, { text = it }, Modifier.weight(1f), placeholder = { Text("Wiadomość") }, maxLines = 4)
            Spacer(Modifier.width(8.dp))
            Button(onClick = { onSend(via, text); text = "" }, enabled = text.isNotBlank()) { Text("Wyślij") }
        }
    }
}
