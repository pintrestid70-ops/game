package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AvatarConfig
import com.example.data.model.GameRoom
import com.example.data.model.GunConfig
import com.example.data.model.MatchRecord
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
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun HomeScreen(
    profile: UserProfile,
    isAdmin: Boolean,
    onlineCount: Int,
    activeRoomsCount: Int,
    guns: Map<String, GunConfig>,
    rejoinableRooms: List<GameRoom>,
    onStartPractice: () -> Unit,
    onStartAirTargets: () -> Unit = {},
    onOpenLobby: () -> Unit,
    onRejoinRoom: (GameRoom) -> Unit,
    onOpenArmory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAvatar: () -> Unit = {},
    onOpenAdmin: () -> Unit,
) {
    val equippedGun = guns[profile.selectedGun] ?: WeaponCatalog.defaults["pistol"]!!
    val heroPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_hero_arena_1798132701669)
    } else null

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 640.dp
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onOpenAvatar)
                            .testTag("home_avatar_button"),
                    ) {
                        AgentAvatar(photoUrl = profile.photo, name = profile.name, sizeDp = 46, avatar = profile.avatarConfig)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = profile.name.uppercase(),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isAdmin) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        text = if (isAdmin) "ADMIN" else "AGENT",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isAdmin) AmberWarning else OpticalCyan,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(Icons.Filled.MonetizationOn, contentDescription = "Credits", tint = AmberWarning, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "${profile.coins}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AmberWarning,
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("home_settings_button"),
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (rejoinableRooms.isNotEmpty()) {
                val room = rejoinableRooms.first()
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        border = BorderStroke(1.dp, SafeEmerald),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onRejoinRoom(room) }
                            .testTag("rejoin_room_banner"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (room.status == "active") "LIVE MATCH IN PROGRESS" else "OPEN LOBBY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SafeEmerald,
                                )
                                Text(
                                    text = "Room ${room.code} — Tap to rejoin",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Rejoin", tint = SafeEmerald)
                        }
                    }
                }
            }

            item {
                val heroBanner: @Composable (Modifier) -> Unit = { mod ->
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = SlateCard),
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = mod,
                    ) {
                        Box {
                            AsyncImage(
                                model = R.drawable.img_hero_arena_1798132701669,
                                contentDescription = "Sightline Arena Banner",
                                placeholder = heroPainter,
                                error = heroPainter,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 8.5f),
                            )
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, ObsidianVoid.copy(alpha = 0.92f)),
                                        ),
                                    ),
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(16.dp),
                            ) {
                                Text(
                                    text = "EQUIPPED LOADOUT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OpticalCyan,
                                )
                                Text(
                                    text = equippedGun.name.uppercase(),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "DMG ${equippedGun.damage}  •  MAG ${equippedGun.magSize}  •  ${equippedGun.fireRateMs}ms",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        heroBanner(Modifier.weight(1.25f))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ModeActionTile(
                                title = "PRACTICE",
                                subtitle = "Solo AR Range",
                                icon = Icons.Filled.GpsFixed,
                                accent = OpticalCyan,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_practice_button"),
                                onClick = onStartPractice,
                            )
                            ModeActionTile(
                                title = "1v1 ARENA",
                                subtitle = "6-Digit Room",
                                icon = Icons.Filled.Groups,
                                accent = TacticalCrimson,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_multiplayer_button"),
                                onClick = onOpenLobby,
                            )
                            ModeActionTile(
                                title = "AIR TARGETS",
                                subtitle = "AR Sky Defense",
                                icon = Icons.Filled.Flight,
                                accent = AmberWarning,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_air_targets_button"),
                                onClick = onStartAirTargets,
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        heroBanner(Modifier.fillMaxWidth())
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ModeActionTile(
                                title = "PRACTICE",
                                subtitle = "Solo AR Range",
                                icon = Icons.Filled.GpsFixed,
                                accent = OpticalCyan,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_practice_button"),
                                onClick = onStartPractice,
                            )
                            ModeActionTile(
                                title = "1v1 ARENA",
                                subtitle = "6-Digit Room",
                                icon = Icons.Filled.Groups,
                                accent = TacticalCrimson,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_multiplayer_button"),
                                onClick = onOpenLobby,
                            )
                        }
                        ModeActionTile(
                            title = "AIR TARGETS",
                            subtitle = "AR Planes & Drones • Gyro Sky Waves",
                            icon = Icons.Filled.Flight,
                            accent = AmberWarning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_air_targets_button"),
                            onClick = onStartAirTargets,
                        )
                    }
                }
            }

        // Quick Stats Snapshot
        item {
            Text(
                text = "COMBAT TELEMETRY",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatChipCard("KILLS", "${profile.kills}", OpticalCyan, Modifier.weight(1f))
                StatChipCard("K/D", profile.kdRatio, SafeEmerald, Modifier.weight(1f))
                StatChipCard("ACC", "${profile.accuracyPercent}%", AmberWarning, Modifier.weight(1f))
                StatChipCard("MATCH", "${profile.matches}", MaterialTheme.colorScheme.onBackground, Modifier.weight(1f))
            }
        }

        // Armory Quick Access
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                border = BorderStroke(1.dp, SlateBorder),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenArmory)
                    .testTag("home_armory_card"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SlateElevated,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Inventory2, contentDescription = "Armory", tint = OpticalCyan)
                        }
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ARMORY & LOADOUT", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                        Text(
                            "${profile.ownedGuns.size}/${WeaponCatalog.orderedIds.size} weapons unlocked • ${profile.coins} credits",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = OpticalCyan)
                }
            }
        }

        // Admin Command Card (strictly shown to Firestore admin or verified owner Gmail)
        if (isAdmin) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    border = BorderStroke(1.dp, AmberWarning),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenAdmin)
                        .testTag("home_admin_card"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = AmberWarning.copy(alpha = 0.2f),
                            modifier = Modifier.size(48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.AdminPanelSettings, contentDescription = "Admin Command", tint = AmberWarning)
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("ADMIN COMMAND PANEL", style = MaterialTheme.typography.titleLarge, color = AmberWarning)
                            Text(
                                "$onlineCount online • $activeRoomsCount live rooms • Manage players & bans",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = AmberWarning)
                    }
                }
            }
        }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun ModeActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SlateCard),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = accent.copy(alpha = 0.16f),
                    modifier = Modifier.size(42.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(22.dp))
                    }
                }
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = accent)
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun StatChipCard(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = SlateCard,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, SlateBorder),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = valueColor)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun ProfileScreen(
    profile: UserProfile,
    matches: List<MatchRecord>,
    onUpdateCallsign: (String) -> Unit,
    onEditAvatar: () -> Unit = {},
    onSignOut: () -> Unit,
) {
    var showEditDialog by remember { mutableStateOf(false) }
    var draftName by remember(profile.name) { mutableStateOf(profile.name) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 640.dp
        val profileSummaryCard: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SlateCard),
                    border = BorderStroke(1.dp, SlateBorder),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AgentAvatar(
                                photoUrl = profile.photo,
                                name = profile.name,
                                sizeDp = 64,
                                avatar = profile.avatarConfig,
                                modifier = Modifier
                                    .clickable(onClick = onEditAvatar)
                                    .testTag("profile_avatar_badge"),
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(profile.name, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                                Text(profile.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Smartphone, contentDescription = null, tint = OpticalCyan, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        profile.deviceModel.ifBlank { "Android Device" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OpticalCyan,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showEditDialog = true },
                                modifier = Modifier.testTag("edit_callsign_button"),
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit callsign", tint = OpticalCyan)
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            InfoBadge("ROLE", profile.role.uppercase(), if (profile.isAdminUser) AmberWarning else OpticalCyan)
                            InfoBadge("GUN", WeaponCatalog.shortLabel(profile.selectedGun).uppercase(), SafeEmerald)
                            InfoBadge("CREDITS", "${profile.coins}", AmberWarning)
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onEditAvatar,
                            border = BorderStroke(1.dp, OpticalCyan.copy(alpha = 0.65f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("profile_edit_avatar_button"),
                        ) {
                            Icon(Icons.Filled.Person, contentDescription = null, tint = OpticalCyan, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (profile.avatarConfig.configured) "Customize Avatar" else "Create Face Avatar",
                                color = OpticalCyan,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    StatChipCard("KILLS", "${profile.kills}", OpticalCyan, Modifier.weight(1f))
                    StatChipCard("DEATHS", "${profile.deaths}", TacticalCrimson, Modifier.weight(1f))
                    StatChipCard("SHOTS", "${profile.shots}", MaterialTheme.colorScheme.onBackground, Modifier.weight(1f))
                    StatChipCard("HITS", "${profile.hits}", SafeEmerald, Modifier.weight(1f))
                }
                OutlinedButton(
                    onClick = onSignOut,
                    border = BorderStroke(1.dp, TacticalCrimson.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("profile_sign_out_button"),
                ) {
                    Text("Sign Out", color = TacticalCrimson, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("AGENT PROFILE", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                    }
                    item { profileSummaryCard() }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text("RECENT MATCHES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (matches.isEmpty()) {
                        item {
                            Surface(
                                color = SlateCard,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, SlateBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Icon(Icons.Filled.MilitaryTech, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(36.dp))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("No matches recorded yet", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                                    Text("Run a Practice drill or 1v1 room to build your stats.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    } else {
                        items(matches, key = { it.id.ifBlank { "${it.roomCode}_${it.createdAt}" } }) { record ->
                            MatchHistoryCard(record = record, currentUid = profile.id)
                        }
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("AGENT PROFILE", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                }
                item { profileSummaryCard() }
                item {
                    Text("RECENT MATCHES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                }
                if (matches.isEmpty()) {
                    item {
                        Surface(
                            color = SlateCard,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(Icons.Filled.MilitaryTech, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(36.dp))
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("No matches recorded yet", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                                Text("Run a Practice drill or 1v1 room to build your stats.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                } else {
                    items(matches, key = { it.id.ifBlank { "${it.roomCode}_${it.createdAt}" } }) { record ->
                        MatchHistoryCard(record = record, currentUid = profile.id)
                    }
                }
                item { Spacer(modifier = Modifier.height(20.dp)) }
            }
        }
    }

    if (showEditDialog) {
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            containerColor = SlateElevated,
            title = { Text("Update Callsign", style = MaterialTheme.typography.headlineMedium) },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { if (it.length <= 32) draftName = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.testTag("callsign_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateCallsign(draftName)
                        showEditDialog = false
                    },
                    modifier = Modifier.testTag("save_callsign_button"),
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun InfoBadge(label: String, value: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f)),
    ) {
        Text(
            text = "$label: $value",
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun MatchHistoryCard(record: MatchRecord, currentUid: String) {
    val isHost = record.hostUid == currentUid
    val myKills = if (isHost) record.hostKills else record.guestKills
    val myDeaths = if (isHost) record.hostDeaths else record.guestDeaths
    val myShots = if (isHost) record.hostShots else record.guestShots
    val myHits = if (isHost) record.hostHits else record.guestHits
    val acc = if (myShots <= 0L) 0 else ((myHits * 100L) / myShots).toInt()
    val won = record.winnerUid == currentUid
    val timeLabel = record.createdAt?.toDate()?.let {
        SimpleDateFormat("dd MMM • HH:mm", Locale.getDefault()).format(it)
    } ?: record.dateKey

    Surface(
        color = SlateCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (won) SafeEmerald.copy(alpha = 0.4f) else SlateBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (record.mode) {
                        "practice" -> "PRACTICE RANGE"
                        "bot" -> "BOT MATCH [BOT]"
                        "air" -> "AIR TARGETS (${record.roomCode})"
                        else -> "1v1 ROOM ${record.roomCode}"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "$timeLabel • ${WeaponCatalog.shortLabel(if (isHost) record.hostGun else record.guestGun)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = when {
                        record.mode == "practice" || record.mode == "air" -> "$myKills KOs"
                        won -> "WIN"
                        record.winnerUid == "draw" -> "DRAW"
                        else -> "LOSS"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (won || record.mode == "practice" || record.mode == "air") SafeEmerald else TacticalCrimson,
                )
                Text(
                    text = "$myKills/$myDeaths • $acc% acc",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun AgentAvatar(
    photoUrl: String,
    name: String,
    sizeDp: Int,
    avatar: AvatarConfig = AvatarConfig(),
    modifier: Modifier = Modifier,
) {
    ProfileAvatarBadge(
        avatar = avatar,
        photoUrl = photoUrl,
        name = name,
        sizeDp = sizeDp,
        modifier = modifier,
    )
}
