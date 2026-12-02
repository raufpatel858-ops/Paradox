package com.example.ui.components

import androidx.compose.ui.graphics.Color
import com.example.model.PlayerColor
import com.example.ui.theme.PlayerBlue
import com.example.ui.theme.PlayerBlueDark
import com.example.ui.theme.PlayerGreen
import com.example.ui.theme.PlayerGreenDark
import com.example.ui.theme.PlayerRed
import com.example.ui.theme.PlayerRedDark
import com.example.ui.theme.PlayerYellow
import com.example.ui.theme.PlayerYellowDark

fun PlayerColor.toComposeColor(): Color = when (this) {
    PlayerColor.RED -> PlayerRed
    PlayerColor.GREEN -> PlayerGreen
    PlayerColor.YELLOW -> PlayerYellow
    PlayerColor.BLUE -> PlayerBlue
}

fun PlayerColor.toDarkShade(): Color = when (this) {
    PlayerColor.RED -> PlayerRedDark
    PlayerColor.GREEN -> PlayerGreenDark
    PlayerColor.YELLOW -> PlayerYellowDark
    PlayerColor.BLUE -> PlayerBlueDark
}
