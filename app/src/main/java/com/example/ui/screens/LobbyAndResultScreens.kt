package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.AvatarConfig
import com.example.data.model.GameRoom
import com.example.data.model.MatchResultSummary
import com.example.data.model.MatchmakingState
import com.example.data.model.UserProfile
import com.example.data.model.WeaponCatalog
import com.example.ui.components.ProfileAvatarBadge
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.TacticalCrimson

@Composable
fun LobbyScreen(
    profile: UserProfile,
    currentRoom: GameRoom?,
    isBusy: Boolean,
    isOnline: Boolean = true,
    matchmakingState: MatchmakingState = MatchmakingState.Idle,
    onRetryNetwork: () -> Unit = {},
    onStartRandomMatch: () -> Unit = {},
    onCancelRandomMatch: () -> Unit = {},
    onPlayVsBot: () -> Unit = {},
    onCreateRoom: () -> Unit,
    onJoinRoom: (String) -> Unit,
    onToggleReady: (GameRoom) -> Unit,
    onStartMatch: (GameRoom) -> Unit,
    onLeaveRoom: (GameRoom) -> Unit,
    onEnterLiveMatch: () -> Unit,
    onBack: () -> Unit,
) {
    var joinCode by remember { mutableStateOf("") }

    BackHandler {
        if (matchmakingState is MatchmakingState.Searching) {
            onCancelRandomMatch()
        }
        onBack()
    }

    LaunchedEffect(currentRoom?.status) {
        if (currentRoom?.status == "active") {
            onEnterLiveMatch()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val isWide = maxWidth >= 640.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .widthIn(max = if (isWide) 920.dp else 520.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("lobby_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column {
                    Text("MULTIPLAYER ARENA", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                    Text("2-player real-time Firestore sync", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (!isOnline) {
                HudStatusAlertBanner(
                    message = stringResource(R.string.offline_banner),
                    accent = AmberWarning,
                    actionLabel = stringResource(R.string.retry),
                    onAction = onRetryNetwork,
                    testTag = "lobby_offline_banner",
                )
            }

            if (currentRoom == null) {
                val randomMatchCard: @Composable (Modifier) -> Unit = { mod ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SlateCard),
                        border = BorderStroke(
                            1.5.dp,
                            when (matchmakingState) {
                                is MatchmakingState.Searching -> AmberWarning
                                is MatchmakingState.TimeoutOfferBot -> TacticalCrimson
                                else -> SafeEmerald.copy(alpha = 0.75f)
                            },
                        ),
                        shape = RoundedCornerShape(18.dp),
                        modifier = mod,
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = AmberWarning)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    stringResource(R.string.random_match_title),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                            when (matchmakingState) {
                                is MatchmakingState.Idle -> {
                                    Text(
                                        stringResource(R.string.random_match_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Button(
                                        onClick = onStartRandomMatch,
                                        enabled = !isBusy && isOnline,
                                        colors = ButtonDefaults.buttonColors(containerColor = AmberWarning, contentColor = ObsidianVoid),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("random_match_button"),
                                    ) {
                                        Icon(Icons.Filled.Groups, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(stringResource(R.string.random_match_button), style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                                is MatchmakingState.Searching -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(28.dp),
                                            color = AmberWarning,
                                            strokeWidth = 3.dp,
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "${stringResource(R.string.random_match_searching)} (${matchmakingState.secondsRemaining}s)",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = AmberWarning,
                                            )
                                            Text(
                                                "Atomic queue active • Stale entries auto-cleaned",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = onCancelRandomMatch,
                                        border = BorderStroke(1.dp, TacticalCrimson.copy(alpha = 0.7f)),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("random_match_cancel_button"),
                                    ) {
                                        Text(stringResource(R.string.random_match_cancel), color = TacticalCrimson, style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                                is MatchmakingState.MatchFound -> {
                                    Text(
                                        "Opponent found! Entering room ${matchmakingState.roomCode}…",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = SafeEmerald,
                                    )
                                }
                                is MatchmakingState.TimeoutOfferBot -> {
                                    Surface(
                                        color = MaterialTheme.colorScheme.errorContainer,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text(
                                                    stringResource(R.string.random_match_timeout_title),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                                )
                                                Surface(
                                                    color = AmberWarning,
                                                    shape = RoundedCornerShape(6.dp),
                                                ) {
                                                    Text(
                                                        stringResource(R.string.bot_badge),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = ObsidianVoid,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                stringResource(R.string.random_match_timeout_desc),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                            )
                                        }
                                    }
                                    Button(
                                        onClick = onPlayVsBot,
                                        colors = ButtonDefaults.buttonColors(containerColor = SafeEmerald, contentColor = ObsidianVoid),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("play_vs_bot_button"),
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.play_vs_bot), style = MaterialTheme.typography.labelLarge)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        OutlinedButton(
                                            onClick = onStartRandomMatch,
                                            enabled = isOnline,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("random_match_retry_button"),
                                        ) {
                                            Text("Search Again", style = MaterialTheme.typography.labelMedium)
                                        }
                                        OutlinedButton(
                                            onClick = onCancelRandomMatch,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp),
                                        ) {
                                            Text("Dismiss", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                                is MatchmakingState.Error -> {
                                    Text(
                                        matchmakingState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TacticalCrimson,
                                    )
                                    Button(
                                        onClick = onStartRandomMatch,
                                        enabled = isOnline,
                                        colors = ButtonDefaults.buttonColors(containerColor = AmberWarning, contentColor = ObsidianVoid),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("random_match_error_retry_button"),
                                    ) {
                                        Text(stringResource(R.string.retry), style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }
                }

                val createCard: @Composable (Modifier) -> Unit = { mod ->
                    // Create Room Card
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SlateCard),
                        border = BorderStroke(1.dp, OpticalCyan.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(18.dp),
                        modifier = mod,
                    ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Groups, contentDescription = null, tint = OpticalCyan)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Host a 1v1 Room", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Generates a private 6-digit code. Share it with one friend who agreed to play indoors.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = onCreateRoom,
                            enabled = !isBusy && isOnline,
                            colors = ButtonDefaults.buttonColors(containerColor = OpticalCyan, contentColor = ObsidianVoid),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("create_room_button"),
                        ) {
                            if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), color = ObsidianVoid, strokeWidth = 2.dp)
                            else {
                                Icon(Icons.Filled.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("CREATE ROOM", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                }

                val joinCard: @Composable (Modifier) -> Unit = { mod ->
                    // Join Room Card
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SlateCard),
                        border = BorderStroke(1.dp, SlateBorder),
                        shape = RoundedCornerShape(18.dp),
                        modifier = mod,
                    ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("Join by Room Code", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = joinCode,
                            onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) joinCode = it },
                            label = { Text("6-digit room code") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("join_room_code_input"),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { onJoinRoom(joinCode) },
                            enabled = joinCode.length == 6 && !isBusy && isOnline,
                            colors = ButtonDefaults.buttonColors(containerColor = SafeEmerald, contentColor = ObsidianVoid),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("join_room_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("JOIN ROOM", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                }

                if (isWide) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
                        randomMatchCard(Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
                            createCard(Modifier.weight(1f))
                            joinCard(Modifier.weight(1f))
                        }
                    }
                } else {
                    randomMatchCard(Modifier.fillMaxWidth())
                    createCard(Modifier.fillMaxWidth())
                    joinCard(Modifier.fillMaxWidth())
                }
            } else {
                // Active Waiting Room View
                val isHost = currentRoom.hostUid == profile.id
                val myReady = if (isHost) currentRoom.hostReady else currentRoom.guestReady
                val canHostStart = isHost && currentRoom.guestUid.isNotBlank() && currentRoom.hostReady && currentRoom.guestReady

                val roomInfoColumn: @Composable (Modifier) -> Unit = { mod ->
                    Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = SlateCard),
                            border = BorderStroke(1.5.dp, OpticalCyan),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text("ROOM CODE", style = MaterialTheme.typography.labelSmall, color = OpticalCyan)
                                Text(
                                    text = currentRoom.code.chunked(3).joinToString(" "),
                                    style = MaterialTheme.typography.displayLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = "2 Players Max • ${currentRoom.durationSec}s match",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        LobbyPlayerCard(
                            slotLabel = "HOST",
                            name = currentRoom.hostName,
                            gunId = currentRoom.hostGun,
                            isReady = currentRoom.hostReady,
                            connected = currentRoom.hostConnected,
                            isEmpty = false,
                            avatar = currentRoom.hostAvatarConfig,
                            photoUrl = if (isHost) profile.photo else "",
                        )
                        LobbyPlayerCard(
                            slotLabel = "CHALLENGER",
                            name = currentRoom.guestName,
                            gunId = currentRoom.guestGun,
                            isReady = currentRoom.guestReady,
                            connected = currentRoom.guestConnected,
                            isEmpty = currentRoom.guestUid.isBlank(),
                            avatar = currentRoom.guestAvatarConfig,
                            photoUrl = if (!isHost) profile.photo else "",
                        )
                    }
                }

                val actionColumn: @Composable (Modifier) -> Unit = { mod ->
                    Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = { onToggleReady(currentRoom) },
                            enabled = isOnline,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (myReady) SlateElevated else SafeEmerald,
                                contentColor = if (myReady) MaterialTheme.colorScheme.onBackground else ObsidianVoid,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("lobby_ready_button"),
                        ) {
                            Icon(if (myReady) Icons.Filled.HourglassEmpty else Icons.Filled.CheckCircle, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (myReady) "CANCEL READY" else "I'M READY", style = MaterialTheme.typography.labelLarge)
                        }

                        if (isHost) {
                            Button(
                                onClick = { onStartMatch(currentRoom) },
                                enabled = canHostStart && isOnline,
                                colors = ButtonDefaults.buttonColors(containerColor = TacticalCrimson, contentColor = Color.White),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("lobby_start_match_button"),
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    if (canHostStart) "START MATCH" else "WAITING FOR BOTH READY",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        } else {
                            Text(
                                text = "Waiting for the host to start the match once both players are ready.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        OutlinedButton(
                            onClick = { onLeaveRoom(currentRoom) },
                            border = BorderStroke(1.dp, TacticalCrimson.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("lobby_leave_button"),
                        ) {
                            Text("Leave Room", color = TacticalCrimson, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                if (isWide) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        roomInfoColumn(Modifier.weight(1.1f))
                        actionColumn(Modifier.weight(0.9f))
                    }
                } else {
                    roomInfoColumn(Modifier.fillMaxWidth())
                    actionColumn(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun LobbyPlayerCard(
    slotLabel: String,
    name: String,
    gunId: String,
    isReady: Boolean,
    connected: Boolean,
    isEmpty: Boolean,
    avatar: AvatarConfig = AvatarConfig(),
    photoUrl: String = "",
) {
    Surface(
        color = SlateCard,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (isReady) SafeEmerald else SlateBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                if (!isEmpty) {
                    ProfileAvatarBadge(
                        avatar = avatar,
                        photoUrl = photoUrl,
                        name = name,
                        sizeDp = 46,
                        ringColor = if (isReady) SafeEmerald else OpticalCyan,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                }
                Column {
                    Text(slotLabel, style = MaterialTheme.typography.labelSmall, color = OpticalCyan)
                    if (isEmpty) {
                        Text("Waiting for player…", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text(name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                        Text(
                            "${WeaponCatalog.shortLabel(gunId)} • ${if (connected) "Connected" else "Reconnecting…"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (!isEmpty) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isReady) MaterialTheme.colorScheme.secondaryContainer else SlateElevated,
                ) {
                    Text(
                        text = if (isReady) "READY" else "WAIT",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isReady) SafeEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun MatchResultScreen(
    result: MatchResultSummary,
    onDone: () -> Unit,
    onPlayAgain: () -> Unit,
) {
    val accuracy = if (result.shots <= 0) 0 else ((result.hits * 100) / result.shots)
    val accent = if (result.isVictory) SafeEmerald else TacticalCrimson

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        val isWide = maxWidth >= 640.dp
        val trophyHeader: @Composable () -> Unit = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (result.mode == "multiplayer" || result.mode == "bot") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProfileAvatarBadge(
                            avatar = result.myAvatar,
                            photoUrl = result.myPhotoUrl,
                            name = "You",
                            sizeDp = 64,
                            ringColor = if (result.isVictory) SafeEmerald else OpticalCyan,
                        )
                        Text("VS", style = MaterialTheme.typography.labelLarge, color = AmberWarning)
                        ProfileAvatarBadge(
                            avatar = result.opponentAvatar,
                            photoUrl = "",
                            name = result.opponentName.ifBlank { "Opponent" },
                            sizeDp = 64,
                            ringColor = if (result.mode == "bot") AmberWarning else TacticalCrimson,
                        )
                    }
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        ProfileAvatarBadge(
                            avatar = result.myAvatar,
                            photoUrl = result.myPhotoUrl,
                            name = "You",
                            sizeDp = 72,
                            ringColor = accent,
                        )
                    }
                }
                if (result.mode == "bot") {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(color = AmberWarning, shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "BOT MATCH",
                            style = MaterialTheme.typography.labelSmall,
                            color = ObsidianVoid,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(result.title, style = MaterialTheme.typography.displayMedium, color = accent, textAlign = TextAlign.Center)
                Text(
                    text = when (result.mode) {
                        "practice" -> "Practice Range • ${result.gunName}"
                        "air" -> "Air Targets • Wave ${result.waveReached} • ${result.score} pts"
                        else -> "vs ${result.opponentName} (${result.opponentKills} kills)"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.MonetizationOn, contentDescription = null, tint = AmberWarning)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "+${result.coinsEarned} CREDITS EARNED",
                            style = MaterialTheme.typography.titleLarge,
                            color = AmberWarning,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        val statsAndActions: @Composable () -> Unit = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    if (result.mode == "air") {
                        StatChipCard("SCORE", "${result.score}", AmberWarning, Modifier.weight(1f))
                        StatChipCard("WAVE", "${result.waveReached}", OpticalCyan, Modifier.weight(1f))
                        StatChipCard("KOs", "${result.kills}", SafeEmerald, Modifier.weight(1f))
                    } else {
                        StatChipCard("KILLS", "${result.kills}", OpticalCyan, Modifier.weight(1f))
                        StatChipCard("DEATHS", "${result.deaths}", TacticalCrimson, Modifier.weight(1f))
                        StatChipCard("ACC", "$accuracy%", AmberWarning, Modifier.weight(1f))
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    StatChipCard("SHOTS", "${result.shots}", MaterialTheme.colorScheme.onBackground, Modifier.weight(1f))
                    StatChipCard("HITS", "${result.hits}", SafeEmerald, Modifier.weight(1f))
                    StatChipCard("TIME", "${result.durationSec}s", OpticalCyan, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = onPlayAgain,
                    colors = ButtonDefaults.buttonColors(containerColor = OpticalCyan, contentColor = ObsidianVoid),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("result_play_again_button"),
                ) {
                    Text("PLAY AGAIN", style = MaterialTheme.typography.labelLarge)
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onDone,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("result_home_button"),
                ) {
                    Text("BACK TO HOME", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = SlateCard),
            border = BorderStroke(1.5.dp, accent.copy(alpha = 0.7f)),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = if (isWide) 840.dp else 460.dp),
        ) {
            if (isWide) {
                Row(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) { trophyHeader() }
                    Box(modifier = Modifier.weight(1f)) { statsAndActions() }
                }
            } else {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    trophyHeader()
                    statsAndActions()
                }
            }
        }
    }
}
