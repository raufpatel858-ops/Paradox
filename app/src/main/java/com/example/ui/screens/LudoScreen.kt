package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Casino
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.game.LudoEngine
import com.example.model.ConnectionMode
import com.example.model.LudoGameState
import com.example.model.PlayerColor
import com.example.ui.LudoLinkUiState
import com.example.ui.components.FloatingChatActionPill
import com.example.ui.components.IncomingChatToast
import com.example.ui.components.RealTimeChatPanel
import com.example.ui.components.RealTimeChatSheet
import com.example.ui.components.toComposeColor
import com.example.ui.components.toDarkShade
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BoardCellDark
import com.example.ui.theme.BoardCellLight
import com.example.ui.theme.BoardFrame
import com.example.ui.theme.ElectricEmerald
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PlayerBlue
import com.example.ui.theme.PlayerGreen
import com.example.ui.theme.PlayerRed
import com.example.ui.theme.PlayerYellow
import com.example.ui.theme.SafeStarTint
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateOutline
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LudoScreen(
    state: LudoLinkUiState,
    ludo: LudoGameState,
    onRollDice: () -> Unit,
    onTokenClick: (Int) -> Unit,
    onRematch: () -> Unit,
    onBackToLobby: () -> Unit,
    onOpenChat: (Boolean) -> Unit,
    onSendChat: (String, Boolean) -> Unit
) {
    BackHandler(onBack = onBackToLobby)

    val isMyTurn = when {
        ludo.isGameOver -> false
        ludo.currentPlayer?.isBot == true -> false
        state.connectionMode == ConnectionMode.WIFI_LAN || state.connectionMode == ConnectionMode.BLUETOOTH_P2P ->
            ludo.currentPlayer?.id == state.localPlayerId
        else -> true
    }

    Scaffold(
        containerColor = ObsidianBg,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Ludo Royal", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = state.connectionMode.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricEmerald
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackToLobby, modifier = Modifier.testTag("game_back_button")) {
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
                        .padding(horizontal = 16.dp, vertical = 8.dp),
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
                        PlayerRosterStrip(ludo = ludo, modifier = Modifier.widthIn(max = 520.dp))
                        Spacer(Modifier.height(10.dp))
                        LudoBoardView(
                            ludo = ludo,
                            isMyTurn = isMyTurn,
                            onTokenClick = onTokenClick,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .aspectRatio(1f)
                                .widthIn(max = 520.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        DiceAndActionRow(
                            ludo = ludo,
                            isMyTurn = isMyTurn,
                            isRollingAnim = state.isRollingDiceAnim,
                            onRollDice = onRollDice,
                            modifier = Modifier.widthIn(max = 520.dp)
                        )
                    }

                    // Side real-time chat panel on tablets/landscape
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
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        PlayerRosterStrip(
                            ludo = ludo,
                            modifier = Modifier.widthIn(max = 540.dp)
                        )

                        // Banner
                        ludo.lastActionBanner?.let { banner ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SlateCard,
                                modifier = Modifier
                                    .widthIn(max = 540.dp)
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Text(
                                    text = banner,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }

                        LudoBoardView(
                            ludo = ludo,
                            isMyTurn = isMyTurn,
                            onTokenClick = onTokenClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 520.dp)
                                .aspectRatio(1f)
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 540.dp)
                                .padding(bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DiceAndActionRow(
                                ludo = ludo,
                                isMyTurn = isMyTurn,
                                isRollingAnim = state.isRollingDiceAnim,
                                onRollDice = onRollDice,
                                modifier = Modifier.weight(1f)
                            )
                            FloatingChatActionPill(
                                unreadCount = state.unreadChatCount,
                                onClick = { onOpenChat(true) }
                            )
                        }
                    }

                    // Live incoming chat toast at top of board
                    IncomingChatToast(
                        message = state.latestChatPreview,
                        onClick = { onOpenChat(true) },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 8.dp)
                    )
                }
            }

            // Victory Overlay
            if (ludo.isGameOver) {
                val winnerColor = ludo.winnerOrder.firstOrNull()
                val winnerPlayer = ludo.players.firstOrNull { it.color == winnerColor }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ObsidianBg.copy(alpha = 0.82f)),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        shape = RoundedCornerShape(28.dp),
                        colors = CardDefaults.cardColors(containerColor = SlateCard),
                        modifier = Modifier
                            .padding(24.dp)
                            .widthIn(max = 380.dp)
                            .border(2.dp, AmberGold, RoundedCornerShape(28.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.EmojiEvents,
                                contentDescription = "Winner",
                                tint = AmberGold,
                                modifier = Modifier.size(54.dp)
                            )
                            Text(
                                text = "${winnerPlayer?.name ?: "Winner"} Wins!",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Offline match complete. Play again or chat in the lobby!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = onRematch,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricEmerald,
                                    contentColor = ObsidianBg
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("ludo_rematch_button")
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
private fun PlayerRosterStrip(
    ludo: LudoGameState,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ludo.players.forEachIndexed { idx, player ->
            val isTurn = idx == ludo.currentTurnIndex && !ludo.isGameOver
            val c = player.color.toComposeColor()
            val homeCount = ludo.tokensByColor[player.color].orEmpty().count { it.progress == 56 }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isTurn) c.copy(alpha = 0.2f) else SlateCard,
                modifier = Modifier
                    .weight(1f)
                    .border(
                        width = if (isTurn) 2.dp else 1.dp,
                        color = if (isTurn) c else SlateOutline,
                        shape = RoundedCornerShape(14.dp)
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(c)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = player.name,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isTurn) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (player.color in ludo.winnerOrder) "🏆 Done" else "$homeCount/4",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiceAndActionRow(
    ludo: LudoGameState,
    isMyTurn: Boolean,
    isRollingAnim: Boolean,
    onRollDice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColor = ludo.currentPlayer?.color?.toComposeColor() ?: ElectricEmerald
    val rotation by animateFloatAsState(
        targetValue = if (isRollingAnim) 360f else 0f,
        animationSpec = tween(280),
        label = "dice_spin"
    )
    val canRoll = isMyTurn && !ludo.hasRolled && !ludo.isGameOver && !isRollingAnim

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = SlateCard,
        modifier = modifier.border(1.dp, activeColor.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DiceFaceBox(
                value = ludo.diceValue ?: 6,
                accent = activeColor,
                modifier = Modifier
                    .size(46.dp)
                    .rotate(rotation)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = ludo.currentPlayer?.name ?: "Turn",
                    style = MaterialTheme.typography.titleMedium,
                    color = activeColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        ludo.isGameOver -> "Match finished"
                        ludo.hasRolled && isMyTurn -> "Tap a pulsing token!"
                        isMyTurn -> "Tap Roll Dice"
                        else -> "Waiting for move…"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = onRollDice,
                enabled = canRoll,
                colors = ButtonDefaults.buttonColors(
                    containerColor = activeColor,
                    contentColor = ObsidianBg
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("roll_dice_button")
            ) {
                Icon(Icons.Default.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Roll", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun DiceFaceBox(
    value: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFFF6F7FB),
        shadowElevation = 4.dp
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(7.dp)) {
            val w = size.width
            val h = size.height
            val r = w * 0.13f
            val left = w * 0.2f
            val midX = w * 0.5f
            val right = w * 0.8f
            val top = h * 0.2f
            val midY = h * 0.5f
            val bottom = h * 0.8f

            val pips = when (value) {
                1 -> listOf(Offset(midX, midY))
                2 -> listOf(Offset(left, top), Offset(right, bottom))
                3 -> listOf(Offset(left, top), Offset(midX, midY), Offset(right, bottom))
                4 -> listOf(Offset(left, top), Offset(right, top), Offset(left, bottom), Offset(right, bottom))
                5 -> listOf(Offset(left, top), Offset(right, top), Offset(midX, midY), Offset(left, bottom), Offset(right, bottom))
                else -> listOf(Offset(left, top), Offset(right, top), Offset(left, midY), Offset(right, midY), Offset(left, bottom), Offset(right, bottom))
            }
            pips.forEach { pos ->
                drawCircle(color = accent, radius = r, center = pos)
            }
        }
    }
}

@Composable
private fun LudoBoardView(
    ludo: LudoGameState,
    isMyTurn: Boolean,
    onTokenClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "token_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(550),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(BoardFrame)
            .border(2.dp, SlateOutline, RoundedCornerShape(20.dp))
    ) {
        val boardPx = with(LocalDensity.current) { maxWidth.toPx() }
        val cellPx = boardPx / 15f
        val cellDp = maxWidth / 15f

        Canvas(modifier = Modifier.fillMaxSize()) {
            drawLudoBoardGrid(cellPx)
        }

        // Group tokens by snapped cell to offset overlapping pieces slightly
        data class PositionedToken(
            val color: PlayerColor,
            val tokenId: Int,
            val row: Float,
            val col: Float,
            val movable: Boolean
        )

        val allTokens = buildList {
            ludo.players.forEach { player ->
                val isCurrentOwner = player.color == ludo.currentPlayer?.color
                ludo.tokensByColor[player.color].orEmpty().forEach { token ->
                    val (r, c) = LudoEngine.getGridPosition(player.color, token.id, token.progress)
                    val movable = isMyTurn && isCurrentOwner && ludo.hasRolled && token.id in ludo.movableTokenIds
                    add(PositionedToken(player.color, token.id, r, c, movable))
                }
            }
        }

        val grouped = allTokens.groupBy { (it.row * 10).roundToInt() to (it.col * 10).roundToInt() }

        allTokens.forEach { item ->
            val key = (item.row * 10).roundToInt() to (item.col * 10).roundToInt()
            val siblings = grouped[key].orEmpty()
            val idxInGroup = siblings.indexOf(item).coerceAtLeast(0)
            val clusterOffX: Float
            val clusterOffY: Float
            if (siblings.size > 1) {
                val angle = (2 * Math.PI * idxInGroup) / siblings.size
                clusterOffX = (cos(angle) * 0.16).toFloat()
                clusterOffY = (sin(angle) * 0.16).toFloat()
            } else {
                clusterOffX = 0f
                clusterOffY = 0f
            }

            val animCol by animateFloatAsState(
                targetValue = item.col + clusterOffX,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f),
                label = "col_${item.color}_${item.tokenId}"
            )
            val animRow by animateFloatAsState(
                targetValue = item.row + clusterOffY,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f),
                label = "row_${item.color}_${item.tokenId}"
            )

            val tokenSize = if (siblings.size > 1) cellDp * 0.78f else cellDp * 0.88f
            val tokenPx = with(LocalDensity.current) { tokenSize.toPx() }
            val offsetX = (animCol * cellPx - tokenPx / 2f).roundToInt()
            val offsetY = (animRow * cellPx - tokenPx / 2f).roundToInt()

            val baseColor = item.color.toComposeColor()
            val darkShade = item.color.toDarkShade()

            Box(
                modifier = Modifier
                    .offset { IntOffset(offsetX, offsetY) }
                    .size(tokenSize)
                    .scale(if (item.movable) pulseScale else 1f)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(baseColor, darkShade)
                        )
                    )
                    .border(
                        width = if (item.movable) 2.5.dp else 1.5.dp,
                        color = if (item.movable) Color.White else Color.White.copy(alpha = 0.75f),
                        shape = CircleShape
                    )
                    .then(
                        if (item.movable) {
                            Modifier
                                .clickable { onTokenClick(item.tokenId) }
                                .testTag("ludo_token_${item.color.name.lowercase()}_${item.tokenId}")
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(tokenSize * 0.42f)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.35f))
                )
            }
        }
    }
}

private fun DrawScope.drawLudoBoardGrid(cell: Float) {
    // 1. Track cells background (15x15)
    for (r in 0..14) {
        for (c in 0..14) {
            val inCornerYard = (r < 6 && c < 6) || (r < 6 && c > 8) || (r > 8 && c < 6) || (r > 8 && c > 8)
            val inCenter = r in 6..8 && c in 6..8
            if (inCornerYard || inCenter) continue

            val bgColor = when {
                // Colored home stretch lanes
                r == 7 && c in 1..5 -> PlayerGreen.copy(alpha = 0.82f)
                c == 7 && r in 1..5 -> PlayerYellow.copy(alpha = 0.82f)
                r == 7 && c in 9..13 -> PlayerBlue.copy(alpha = 0.82f)
                c == 7 && r in 9..13 -> PlayerRed.copy(alpha = 0.82f)
                // Start squares
                r == 13 && c == 6 -> PlayerRed
                r == 6 && c == 1 -> PlayerGreen
                r == 1 && c == 8 -> PlayerYellow
                r == 8 && c == 13 -> PlayerBlue
                // Checker contrast
                (r + c) % 2 == 0 -> BoardCellLight
                else -> BoardCellDark
            }

            drawRect(
                color = bgColor,
                topLeft = Offset(c * cell, r * cell),
                size = Size(cell, cell)
            )
            drawRect(
                color = SlateOutline.copy(alpha = 0.55f),
                topLeft = Offset(c * cell, r * cell),
                size = Size(cell, cell),
                style = Stroke(width = 1f)
            )
        }
    }

    // 2. Draw safe stars on non-start safe cells: (8,2), (2,6), (6,12), (12,8)
    val starCells = listOf(8 to 2, 2 to 6, 6 to 12, 12 to 8)
    starCells.forEach { (r, c) ->
        drawCircle(
            color = SafeStarTint.copy(alpha = 0.25f),
            radius = cell * 0.36f,
            center = Offset((c + 0.5f) * cell, (r + 0.5f) * cell)
        )
        drawCircle(
            color = SafeStarTint,
            radius = cell * 0.16f,
            center = Offset((c + 0.5f) * cell, (r + 0.5f) * cell)
        )
    }

    // 3. Draw 4 Corner Home Yards
    drawCornerYard(0, 0, cell, PlayerGreen)
    drawCornerYard(0, 9, cell, PlayerYellow)
    drawCornerYard(9, 0, cell, PlayerRed)
    drawCornerYard(9, 9, cell, PlayerBlue)

    // 4. Draw Center Home 4-Triangles
    val cx = 7.5f * cell
    val cy = 7.5f * cell
    val left = 6f * cell
    val top = 6f * cell
    val right = 9f * cell
    val bottom = 9f * cell

    drawTriangle(Offset(left, top), Offset(left, bottom), Offset(cx, cy), PlayerGreen)
    drawTriangle(Offset(left, top), Offset(right, top), Offset(cx, cy), PlayerYellow)
    drawTriangle(Offset(right, top), Offset(right, bottom), Offset(cx, cy), PlayerBlue)
    drawTriangle(Offset(left, bottom), Offset(right, bottom), Offset(cx, cy), PlayerRed)
    drawRect(
        color = SlateOutline,
        topLeft = Offset(left, top),
        size = Size(cell * 3f, cell * 3f),
        style = Stroke(width = 2f)
    )
}

private fun DrawScope.drawCornerYard(startRow: Int, startCol: Int, cell: Float, color: Color) {
    val x = startCol * cell
    val y = startRow * cell
    val yardSize = cell * 6f
    drawRect(
        color = color.copy(alpha = 0.88f),
        topLeft = Offset(x, y),
        size = Size(yardSize, yardSize)
    )
    drawRoundRect(
        color = SlateCard,
        topLeft = Offset(x + cell * 0.85f, y + cell * 0.85f),
        size = Size(cell * 4.3f, cell * 4.3f),
        cornerRadius = CornerRadius(cell * 0.6f, cell * 0.6f)
    )
    val centers = listOf(
        (startRow + 2f) to (startCol + 2f),
        (startRow + 2f) to (startCol + 4f),
        (startRow + 4f) to (startCol + 2f),
        (startRow + 4f) to (startCol + 4f)
    )
    centers.forEach { (r, c) ->
        drawCircle(
            color = color.copy(alpha = 0.25f),
            radius = cell * 0.58f,
            center = Offset(c * cell, r * cell)
        )
        drawCircle(
            color = color.copy(alpha = 0.65f),
            radius = cell * 0.58f,
            center = Offset(c * cell, r * cell),
            style = Stroke(width = 2f)
        )
    }
}

private fun DrawScope.drawTriangle(p1: Offset, p2: Offset, p3: Offset, color: Color) {
    val path = Path().apply {
        moveTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        lineTo(p3.x, p3.y)
        close()
    }
    drawPath(path = path, color = color.copy(alpha = 0.9f))
    drawPath(path = path, color = SlateOutline, style = Stroke(width = 1.5f))
}
