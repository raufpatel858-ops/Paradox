package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.game.DropFourEngine
import com.example.model.ConnectionMode
import com.example.model.DropFourState
import com.example.ui.LudoLinkUiState
import com.example.ui.components.FloatingChatActionPill
import com.example.ui.components.IncomingChatToast
import com.example.ui.components.RealTimeChatPanel
import com.example.ui.components.RealTimeChatSheet
import com.example.ui.components.toComposeColor
import com.example.ui.components.toDarkShade
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BoardFrame
import com.example.ui.theme.CobaltCyan
import com.example.ui.theme.ElectricEmerald
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateOutline

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DropFourScreen(
    state: LudoLinkUiState,
    drop4: DropFourState,
    onColumnClick: (Int) -> Unit,
    onRematch: () -> Unit,
    onBackToLobby: () -> Unit,
    onOpenChat: (Boolean) -> Unit,
    onSendChat: (String, Boolean) -> Unit
) {
    BackHandler(onBack = onBackToLobby)

    val isMyTurn = when {
        drop4.isGameOver -> false
        drop4.currentPlayer?.isBot == true -> false
        state.connectionMode == ConnectionMode.WIFI_LAN || state.connectionMode == ConnectionMode.BLUETOOTH_P2P ->
            drop4.currentPlayer?.id == state.localPlayerId
        else -> true
    }

    Scaffold(
        containerColor = ObsidianBg,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Drop 4", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = state.connectionMode.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = CobaltCyan
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackToLobby, modifier = Modifier.testTag("drop4_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to lobby")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ObsidianBg,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isWide = maxWidth >= 780.dp

            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Drop4HeaderPlayers(drop4 = drop4, modifier = Modifier.widthIn(max = 480.dp))
                        Spacer(Modifier.height(14.dp))
                        Drop4Board(
                            drop4 = drop4,
                            isMyTurn = isMyTurn,
                            onColumnClick = onColumnClick,
                            modifier = Modifier.widthIn(max = 480.dp)
                        )
                    }
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .width(340.dp)
                            .fillMaxHeight()
                            .border(1.dp, SlateOutline, RoundedCornerShape(24.dp))
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = "Live Match Chat",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(14.dp)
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
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Drop4HeaderPlayers(drop4 = drop4, modifier = Modifier.widthIn(max = 480.dp))

                        Drop4Board(
                            drop4 = drop4,
                            isMyTurn = isMyTurn,
                            onColumnClick = onColumnClick,
                            modifier = Modifier.widthIn(max = 480.dp)
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 480.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when {
                                    drop4.winnerIndex != null -> "${drop4.players[drop4.winnerIndex].name} wins!"
                                    drop4.isDraw -> "It's a Draw!"
                                    isMyTurn -> "Tap any column to drop disc"
                                    else -> "Waiting for ${drop4.currentPlayer?.name}…"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FloatingChatActionPill(
                                unreadCount = state.unreadChatCount,
                                onClick = { onOpenChat(true) }
                            )
                        }
                    }

                    IncomingChatToast(
                        message = state.latestChatPreview,
                        onClick = { onOpenChat(true) },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 8.dp)
                    )
                }
            }

            if (drop4.isGameOver) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ObsidianBg.copy(alpha = 0.8f)),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        shape = RoundedCornerShape(28.dp),
                        colors = CardDefaults.cardColors(containerColor = SlateCard),
                        modifier = Modifier
                            .padding(24.dp)
                            .widthIn(max = 360.dp)
                            .border(2.dp, AmberGold, RoundedCornerShape(28.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.EmojiEvents,
                                contentDescription = "Result",
                                tint = AmberGold,
                                modifier = Modifier.size(50.dp)
                            )
                            Text(
                                text = if (drop4.winnerIndex != null) {
                                    "${drop4.players[drop4.winnerIndex].name} Wins!"
                                } else {
                                    "Draw Match!"
                                },
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Button(
                                onClick = onRematch,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricEmerald,
                                    contentColor = ObsidianBg
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("drop4_rematch_button")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Rematch", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onBackToLobby,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text("Back to Lobby")
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.isChatOpen) {
        RealTimeChatSheet(
            messages = state.chatMessages,
            localPlayerId = state.localPlayerId,
            transportBadge = "${state.connectionMode.title} • Live Match",
            onSendMessage = { onSendChat(it, false) },
            onSendReaction = { onSendChat(it, true) },
            onDismiss = { onOpenChat(false) }
        )
    }
}

@Composable
private fun Drop4HeaderPlayers(
    drop4: DropFourState,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        drop4.players.forEachIndexed { idx, player ->
            val isTurn = idx == drop4.currentTurnIndex && !drop4.isGameOver
            val c = player.color.toComposeColor()
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (isTurn) c.copy(alpha = 0.2f) else SlateCard,
                modifier = Modifier
                    .weight(1f)
                    .border(
                        width = if (isTurn) 2.dp else 1.dp,
                        color = if (isTurn) c else SlateOutline,
                        shape = RoundedCornerShape(18.dp)
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(c)
                    )
                    Column {
                        Text(
                            text = player.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isTurn) "Your Turn" else "Waiting",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isTurn) c else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Drop4Board(
    drop4: DropFourState,
    isMyTurn: Boolean,
    onColumnClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = BoardFrame,
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(7f / 6f)
            .border(2.dp, SlateOutline, RoundedCornerShape(24.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (c in 0 until DropFourEngine.COLS) {
                val canDrop = isMyTurn && DropFourEngine.availableRow(drop4.board, c) != null
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = canDrop) { onColumnClick(c) }
                        .testTag("drop4_col_$c"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (r in 0 until DropFourEngine.ROWS) {
                        val cellOwner = drop4.board[r][c]
                        val isWinCell = (r to c) in drop4.winningCells
                        val isLast = drop4.lastDropRow == r && drop4.lastDropCol == c
                        val slotColor = drop4.players.getOrNull(cellOwner)?.color
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(CircleShape)
                                .background(
                                    if (slotColor != null) {
                                        Brush.radialGradient(
                                            colors = listOf(
                                                slotColor.toComposeColor(),
                                                slotColor.toDarkShade()
                                            )
                                        )
                                    } else {
                                        Brush.radialGradient(
                                            colors = listOf(ObsidianBg, ObsidianBg)
                                        )
                                    }
                                )
                                .border(
                                    width = when {
                                        isWinCell -> 3.dp
                                        isLast -> 2.dp
                                        else -> 1.dp
                                    },
                                    color = when {
                                        isWinCell -> Color.White
                                        isLast -> Color.White.copy(alpha = 0.7f)
                                        else -> SlateOutline.copy(alpha = 0.7f)
                                    },
                                    shape = CircleShape
                                )
                        )
                    }
                }
            }
        }
    }
}
