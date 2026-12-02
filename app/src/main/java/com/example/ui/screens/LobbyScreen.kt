package com.example.ui.screens

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.model.BluetoothPeer
import com.example.model.ConnectionMode
import com.example.model.GameType
import com.example.network.LanMultiplayerTransport
import com.example.ui.LudoLinkUiState
import com.example.ui.components.FloatingChatActionPill
import com.example.ui.components.RealTimeChatPanel
import com.example.ui.components.RealTimeChatSheet
import com.example.ui.components.toComposeColor
import com.example.ui.theme.CobaltCyan
import com.example.ui.theme.ElectricEmerald
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateOutline

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LobbyScreen(
    state: LudoLinkUiState,
    onBack: () -> Unit,
    onSelectGame: (GameType) -> Unit,
    onStartLanHost: () -> Unit,
    onJoinLanRoom: (String, Int) -> Unit,
    onStartBluetoothHost: () -> Unit,
    onScanBluetooth: () -> Unit,
    onJoinBluetoothPeer: (BluetoothPeer) -> Unit,
    onAddBot: () -> Unit,
    onAddPassPlayPlayer: () -> Unit,
    onRemovePlayer: (String) -> Unit,
    onUpdatePassPlayName: (String, String) -> Unit,
    onStartMatch: () -> Unit,
    onOpenChat: (Boolean) -> Unit,
    onSendChat: (String, Boolean) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var btPermissionGranted by remember {
        mutableStateOf(hasBluetoothPermissions(context))
    }
    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        btPermissionGranted = result.values.all { it }
    }

    val discoverableLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { }

    Scaffold(
        containerColor = ObsidianBg,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = state.connectionMode.title,
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${state.selectedGame.displayName} • Offline Mode",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricEmerald
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("lobby_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ObsidianBg,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        floatingActionButton = {
            // Compact screen uses floating chat pill -> bottom sheet
            BoxWithConstraints {
                if (maxWidth < 760.dp) {
                    FloatingChatActionPill(
                        unreadCount = state.unreadChatCount,
                        onClick = { onOpenChat(true) },
                        modifier = Modifier.navigationBarsPadding()
                    )
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isExpanded = maxWidth >= 760.dp

            if (isExpanded) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    LobbyControlsColumn(
                        state = state,
                        btPermissionGranted = btPermissionGranted,
                        onRequestBtPerms = {
                            btPermissionLauncher.launch(requiredBluetoothPermissions())
                        },
                        onMakeBtDiscoverable = {
                            val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                                putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
                            }
                            discoverableLauncher.launch(intent)
                        },
                        onSelectGame = onSelectGame,
                        onStartLanHost = onStartLanHost,
                        onJoinLanRoom = onJoinLanRoom,
                        onStartBluetoothHost = onStartBluetoothHost,
                        onScanBluetooth = onScanBluetooth,
                        onJoinBluetoothPeer = onJoinBluetoothPeer,
                        onAddBot = onAddBot,
                        onAddPassPlayPlayer = onAddPassPlayPlayer,
                        onRemovePlayer = onRemovePlayer,
                        onUpdatePassPlayName = onUpdatePassPlayName,
                        onStartMatch = onStartMatch,
                        modifier = Modifier
                            .weight(1.1f)
                            .fillMaxHeight()
                    )
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .weight(0.9f)
                            .fillMaxHeight()
                            .border(1.dp, SlateOutline, RoundedCornerShape(24.dp))
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = "Live Offline Lobby Chat",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(16.dp)
                            )
                            RealTimeChatPanel(
                                messages = state.chatMessages,
                                localPlayerId = state.localPlayerId,
                                onSendMessage = { onSendChat(it, false) },
                                onSendReaction = { onSendChat(it, true) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    LobbyControlsColumn(
                        state = state,
                        btPermissionGranted = btPermissionGranted,
                        onRequestBtPerms = {
                            btPermissionLauncher.launch(requiredBluetoothPermissions())
                        },
                        onMakeBtDiscoverable = {
                            val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                                putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
                            }
                            discoverableLauncher.launch(intent)
                        },
                        onSelectGame = onSelectGame,
                        onStartLanHost = onStartLanHost,
                        onJoinLanRoom = onJoinLanRoom,
                        onStartBluetoothHost = onStartBluetoothHost,
                        onScanBluetooth = onScanBluetooth,
                        onJoinBluetoothPeer = onJoinBluetoothPeer,
                        onAddBot = onAddBot,
                        onAddPassPlayPlayer = onAddPassPlayPlayer,
                        onRemovePlayer = onRemovePlayer,
                        onUpdatePassPlayName = onUpdatePassPlayName,
                        onStartMatch = onStartMatch,
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxSize()
                    )
                }
            }
        }
    }

    if (state.isChatOpen) {
        RealTimeChatSheet(
            messages = state.chatMessages,
            localPlayerId = state.localPlayerId,
            transportBadge = "${state.connectionMode.title} • Active",
            onSendMessage = { onSendChat(it, false) },
            onSendReaction = { onSendChat(it, true) },
            onDismiss = { onOpenChat(false) }
        )
    }
}

@Composable
private fun LobbyControlsColumn(
    state: LudoLinkUiState,
    btPermissionGranted: Boolean,
    onRequestBtPerms: () -> Unit,
    onMakeBtDiscoverable: () -> Unit,
    onSelectGame: (GameType) -> Unit,
    onStartLanHost: () -> Unit,
    onJoinLanRoom: (String, Int) -> Unit,
    onStartBluetoothHost: () -> Unit,
    onScanBluetooth: () -> Unit,
    onJoinBluetoothPeer: (BluetoothPeer) -> Unit,
    onAddBot: () -> Unit,
    onAddPassPlayPlayer: () -> Unit,
    onRemovePlayer: (String) -> Unit,
    onUpdatePassPlayName: (String, String) -> Unit,
    onStartMatch: () -> Unit,
    modifier: Modifier = Modifier
) {
    var tabIndex by remember { mutableIntStateOf(0) } // 0 = Host, 1 = Join
    var manualIp by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (state.statusBanner != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ElectricEmerald.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ElectricEmerald.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                ) {
                    Text(
                        text = state.statusBanner,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ElectricEmerald,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }

        // Game Switcher for Host
        if (state.isHost) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GameType.entries.forEach { game ->
                        FilterChip(
                            selected = state.selectedGame == game,
                            onClick = { onSelectGame(game) },
                            label = { Text("${game.displayName} (${game.minPlayers}-${game.maxPlayers}P)") }
                        )
                    }
                }
            }
        }

        // Network Connection Panel for Wi-Fi LAN
        if (state.connectionMode == ConnectionMode.WIFI_LAN) {
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = SlateCard),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = tabIndex == 0,
                                onClick = { tabIndex = 0 },
                                shape = SegmentedButtonDefaults.itemShape(0, 2)
                            ) {
                                Text("Host Room")
                            }
                            SegmentedButton(
                                selected = tabIndex == 1,
                                onClick = { tabIndex = 1 },
                                shape = SegmentedButtonDefaults.itemShape(1, 2)
                            ) {
                                Text("Join Room")
                            }
                        }

                        if (tabIndex == 0) {
                            Text(
                                text = "Turn on Mobile Hotspot (or connect to the same offline Wi-Fi router), then tap Host.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = SlateElevated,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(
                                            text = "Your Local Address",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "${state.hostIp} : ${state.hostPort}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = ElectricEmerald,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Icon(Icons.Default.Wifi, contentDescription = null, tint = ElectricEmerald)
                                }
                            }
                            Button(
                                onClick = onStartLanHost,
                                enabled = !state.isHostingActive,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("start_lan_host_button")
                            ) {
                                Text(if (state.isHostingActive) "Hosting Active — Waiting for Friends" else "Open Offline Room")
                            }
                        } else {
                            Text(
                                text = "Nearby Offline Rooms (${state.discoveredRooms.size})",
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (state.discoveredRooms.isEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = SlateElevated,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Text(
                                            text = "Scanning local Wi-Fi/Hotspot… or enter Host IP below.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                state.discoveredRooms.forEach { room ->
                                    Surface(
                                        onClick = { onJoinLanRoom(room.hostAddress, room.port) },
                                        shape = RoundedCornerShape(14.dp),
                                        color = SlateElevated,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, ElectricEmerald.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column {
                                                Text(room.roomName, style = MaterialTheme.typography.titleMedium)
                                                Text(
                                                    "${room.gameType.displayName} • ${room.hostAddress}:${room.port}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                "JOIN",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = ElectricEmerald
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = manualIp,
                                    onValueChange = { manualIp = it },
                                    label = { Text("Host IP (e.g. 192.168.43.1)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = SlateElevated,
                                        unfocusedContainerColor = SlateElevated,
                                        focusedBorderColor = ElectricEmerald,
                                        unfocusedBorderColor = SlateOutline
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("manual_ip_input")
                                )
                                Button(
                                    onClick = {
                                        onJoinLanRoom(
                                            manualIp,
                                            LanMultiplayerTransport.DEFAULT_TCP_PORT
                                        )
                                    },
                                    modifier = Modifier
                                        .height(52.dp)
                                        .testTag("join_ip_button")
                                ) {
                                    Text("Join")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bluetooth P2P Connection Panel
        if (state.connectionMode == ConnectionMode.BLUETOOTH_P2P) {
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = SlateCard),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!btPermissionGranted) {
                            Text(
                                text = "Bluetooth permission is needed to link two phones directly without Wi-Fi or internet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onRequestBtPerms,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("grant_bt_permission_button")
                            ) {
                                Icon(Icons.Default.Bluetooth, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Allow Bluetooth P2P")
                            }
                        } else {
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SegmentedButton(
                                    selected = tabIndex == 0,
                                    onClick = { tabIndex = 0 },
                                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                                ) {
                                    Text("Host Bluetooth")
                                }
                                SegmentedButton(
                                    selected = tabIndex == 1,
                                    onClick = {
                                        tabIndex = 1
                                        onScanBluetooth()
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                                ) {
                                    Text("Find Friend")
                                }
                            }

                            if (tabIndex == 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = onStartBluetoothHost,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("start_bt_host_button")
                                    ) {
                                        Text(if (state.isHostingActive) "Listening…" else "Host Link")
                                    }
                                    OutlinedButton(
                                        onClick = onMakeBtDiscoverable,
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Visible")
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Paired & Nearby Phones",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    IconButton(onClick = onScanBluetooth) {
                                        Icon(
                                            imageVector = if (state.isBluetoothScanning) Icons.Default.BluetoothSearching else Icons.Default.Refresh,
                                            contentDescription = "Scan Bluetooth devices",
                                            tint = CobaltCyan
                                        )
                                    }
                                }
                                if (state.bluetoothPeers.isEmpty()) {
                                    Text(
                                        text = "No paired or nearby devices found yet. Tap Refresh or pair phones in Bluetooth settings.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    state.bluetoothPeers.forEach { peer ->
                                        Surface(
                                            onClick = { onJoinBluetoothPeer(peer) },
                                            shape = RoundedCornerShape(14.dp),
                                            color = SlateElevated,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(14.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column {
                                                    Text(peer.name, style = MaterialTheme.typography.titleMedium)
                                                    Text(
                                                        if (peer.isBonded) "Paired • ${peer.address}" else "Nearby • ${peer.address}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = CobaltCyan
                                                    )
                                                }
                                                Text(
                                                    "LINK",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = CobaltCyan
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Players Roster Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Players (${state.players.size}/${state.selectedGame.maxPlayers})",
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (state.isHost && state.players.size < state.selectedGame.maxPlayers) {
                            if (state.connectionMode == ConnectionMode.PASS_AND_PLAY) {
                                OutlinedButton(
                                    onClick = onAddPassPlayPlayer,
                                    modifier = Modifier.testTag("add_local_player_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Player")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onAddBot,
                                    modifier = Modifier.testTag("add_bot_button")
                                ) {
                                    Icon(Icons.Default.SmartToy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Bot")
                                }
                            }
                        }
                    }

                    state.players.forEach { slot ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = SlateElevated,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(slot.color.toComposeColor())
                                )
                                if (state.connectionMode == ConnectionMode.PASS_AND_PLAY && !slot.isBot) {
                                    OutlinedTextField(
                                        value = slot.name,
                                        onValueChange = { onUpdatePassPlayName(slot.id, it) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = slot.color.toComposeColor(),
                                            unfocusedBorderColor = SlateOutline
                                        )
                                    )
                                } else {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = slot.name,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = when {
                                                slot.isHost -> "Host • ${slot.color.label}"
                                                slot.isBot -> "Smart AI Bot • ${slot.color.label}"
                                                else -> "Connected Friend • ${slot.color.label}"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (state.isHost && slot.id != state.localPlayerId) {
                                    IconButton(onClick = { onRemovePlayer(slot.id) }) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Remove ${slot.name}",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Start Match CTA
        item {
            if (state.isHost) {
                Button(
                    onClick = onStartMatch,
                    enabled = state.players.size >= state.selectedGame.minPlayers,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricEmerald,
                        contentColor = ObsidianBg
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("start_match_button")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Start ${state.selectedGame.displayName}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SlateCard,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (state.isConnectedToLobby) {
                            "Connected! Waiting for Host to start the match…"
                        } else {
                            "Select a room or Bluetooth friend above to join."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
    }
}

private fun requiredBluetoothPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE
        )
    } else {
        arrayOf(
            Manifest.permission.BLUETOOTH,
            Manifest.permission.BLUETOOTH_ADMIN
        )
    }

private fun hasBluetoothPermissions(context: android.content.Context): Boolean =
    requiredBluetoothPermissions().all { perm ->
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }
