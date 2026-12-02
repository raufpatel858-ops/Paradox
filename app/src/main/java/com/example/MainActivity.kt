package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.ApkShareHelper
import com.example.model.GameType
import com.example.ui.LudoLinkViewModel
import com.example.ui.NavDestination
import com.example.ui.screens.DropFourScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LobbyScreen
import com.example.ui.screens.LudoScreen
import com.example.ui.theme.LudoLinkTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LudoLinkTheme {
                LudoLinkApp()
            }
        }
    }
}

@Composable
fun LudoLinkApp(
    viewModel: LudoLinkViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding()
            )
        }
    ) { _ ->
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            Crossfade(targetState = state.currentScreen, label = "screen_nav") { destination ->
                when (destination) {
                    NavDestination.Home -> {
                        HomeScreen(
                            state = state,
                            onUpdateProfile = viewModel::updateProfile,
                            onSelectGame = viewModel::selectGame,
                            onSelectMode = viewModel::enterMode,
                            onShareApkOffline = {
                                ApkShareHelper.shareInstalledApk(context).onFailure { err ->
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            "Could not export APK: ${err.localizedMessage ?: "error"}"
                                        )
                                    }
                                }
                            }
                        )
                    }

                    NavDestination.Lobby -> {
                        LobbyScreen(
                            state = state,
                            onBack = viewModel::leaveLobbyToHome,
                            onSelectGame = viewModel::selectGame,
                            onStartLanHost = viewModel::startLanHost,
                            onJoinLanRoom = viewModel::joinLanRoom,
                            onStartBluetoothHost = viewModel::startBluetoothHost,
                            onScanBluetooth = viewModel::scanBluetoothPeers,
                            onJoinBluetoothPeer = viewModel::joinBluetoothPeer,
                            onAddBot = viewModel::addBotToLobby,
                            onAddPassPlayPlayer = viewModel::addPassAndPlayPlayer,
                            onRemovePlayer = viewModel::removePlayerFromLobby,
                            onUpdatePassPlayName = viewModel::updatePassAndPlayName,
                            onStartMatch = viewModel::startMatch,
                            onOpenChat = viewModel::setChatOpen,
                            onSendChat = viewModel::sendChatText
                        )
                    }

                    NavDestination.Game -> {
                        if (state.selectedGame == GameType.LUDO && state.ludoState != null) {
                            LudoScreen(
                                state = state,
                                ludo = state.ludoState!!,
                                onRollDice = viewModel::onRollDiceClicked,
                                onTokenClick = viewModel::onLudoTokenClicked,
                                onRematch = viewModel::rematch,
                                onBackToLobby = viewModel::returnToLobbyFromGame,
                                onOpenChat = viewModel::setChatOpen,
                                onSendChat = viewModel::sendChatText
                            )
                        } else if (state.selectedGame == GameType.DROP_FOUR && state.dropFourState != null) {
                            DropFourScreen(
                                state = state,
                                drop4 = state.dropFourState!!,
                                onColumnClick = viewModel::onDropColumnClicked,
                                onRematch = viewModel::rematch,
                                onBackToLobby = viewModel::returnToLobbyFromGame,
                                onOpenChat = viewModel::setChatOpen,
                                onSendChat = viewModel::sendChatText
                            )
                        }
                    }
                }
            }
        }
    }
}
