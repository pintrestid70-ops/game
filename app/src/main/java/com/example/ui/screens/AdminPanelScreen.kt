package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminLog
import com.example.data.model.BanDuration
import com.example.data.model.GameRoom
import com.example.data.model.GunConfig
import com.example.data.model.MatchRecord
import com.example.data.model.UserProfile
import com.example.data.model.WeaponCatalog
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.TacticalCrimson
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminPanelScreen(
    isAdmin: Boolean,
    users: List<UserProfile>,
    rooms: List<GameRoom>,
    matches: List<MatchRecord>,
    guns: Map<String, GunConfig>,
    logs: List<AdminLog>,
    onBanUser: (uid: String, reason: String, duration: BanDuration) -> Unit,
    onUnbanUser: (uid: String) -> Unit,
    onToggleUserGun: (user: UserProfile, gunId: String, grant: Boolean) -> Unit,
    onSaveGunConfig: (GunConfig) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    // Double guard: UI also blocks non-admins (server rules enforce strictly regardless!)
    if (!isAdmin) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianVoid)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.Security, contentDescription = "Denied", tint = TacticalCrimson, modifier = Modifier.size(48.dp))
                Spacer(modifier = Modifier.height(12.dp))
                Text("Admin access required", style = MaterialTheme.typography.headlineMedium, color = TacticalCrimson)
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(onClick = onBack) { Text("Back") }
            }
        }
        return
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var banTarget by remember { mutableStateOf<UserProfile?>(null) }
    var expandedUserId by remember { mutableStateOf<String?>(null) }
    var editGunTarget by remember { mutableStateOf<GunConfig?>(null) }

    val onlineCutoffMs = System.currentTimeMillis() - 5L * 60L * 1000L
    val onlineUsers = remember(users, onlineCutoffMs) {
        users.filter { (it.lastSeen?.toDate()?.time ?: 0L) >= onlineCutoffMs }
    }
    val onlineCount = onlineUsers.size
    val bannedCount = users.count { it.isCurrentlyBanned }
    val todayKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val matchesToday = matches.count { it.dateKey == todayKey }
    val inMatchUids = remember(rooms) {
        rooms.filter { it.status == "active" }.flatMap { it.memberUids }.toSet()
    }
    val inLobbyUids = remember(rooms) {
        rooms.filter { it.status == "waiting" }.flatMap { it.memberUids }.toSet()
    }

    val filteredUsers = remember(users, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) users
        else users.filter {
            it.name.lowercase().contains(q) ||
                it.email.lowercase().contains(q) ||
                it.id.lowercase().contains(q)
        }
    }

    val gunUsageCounts = remember(users) {
        WeaponCatalog.orderedIds.associateWith { gid -> users.count { it.selectedGun == gid } }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = AmberWarning)
            }
            Spacer(modifier = Modifier.width(4.dp))
            Column {
                Text("ADMIN COMMAND", style = MaterialTheme.typography.headlineLarge, color = AmberWarning)
                Text("Server-enforced via Firestore Security Rules", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        val tabs = listOf("Overview", "Users", "Weapons", "Logs")
        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = SlateCard,
            contentColor = AmberWarning,
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title, style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier.testTag("admin_tab_${title.lowercase()}"),
                )
            }
        }

        when (selectedTab) {
            // TAB 0: DASHBOARD, WHO IS PLAYING NOW, LIVE ROOMS & GUN USAGE REPORT
            0 -> BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWide = maxWidth >= 640.dp
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (isWide) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                StatChipCard("USERS", "${users.size}", OpticalCyan, Modifier.weight(1f))
                                StatChipCard("ONLINE", "$onlineCount", SafeEmerald, Modifier.weight(1f))
                                StatChipCard("LIVE ROOMS", "${rooms.size}", OpticalCyan, Modifier.weight(1f))
                            }
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                StatChipCard("BANNED", "$bannedCount", TacticalCrimson, Modifier.weight(1f))
                                StatChipCard("MATCHES TODAY", "$matchesToday", AmberWarning, Modifier.weight(1f))
                                StatChipCard("IN MATCH NOW", "${inMatchUids.size}", SafeEmerald, Modifier.weight(1f))
                            }
                        }
                    } else {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                StatChipCard("USERS", "${users.size}", OpticalCyan, Modifier.weight(1f))
                                StatChipCard("ONLINE", "$onlineCount", SafeEmerald, Modifier.weight(1f))
                            }
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                StatChipCard("LIVE ROOMS", "${rooms.size}", OpticalCyan, Modifier.weight(1f))
                                StatChipCard("BANNED", "$bannedCount", TacticalCrimson, Modifier.weight(1f))
                            }
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                StatChipCard("MATCHES TODAY", "$matchesToday", AmberWarning, Modifier.weight(1f))
                                StatChipCard("IN MATCH NOW", "${inMatchUids.size}", SafeEmerald, Modifier.weight(1f))
                            }
                        }
                    }
                // Live Rooms Monitor
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SlateCard),
                        border = BorderStroke(1.dp, OpticalCyan.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("LIVE ROOMS (${rooms.size})", style = MaterialTheme.typography.titleLarge, color = OpticalCyan)
                            if (rooms.isEmpty()) {
                                Text(
                                    "No active multiplayer rooms right now.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                rooms.forEach { room ->
                                    Surface(
                                        color = ObsidianVoid,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, if (room.status == "active") SafeEmerald.copy(alpha = 0.6f) else SlateBorder),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    "Room ${room.code} • ${room.hostName} vs ${room.guestName.ifBlank { "Waiting…" }}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onBackground,
                                                )
                                                Text(
                                                    "Kills: ${room.hostKills}-${room.guestKills} • HP: ${room.hostHealth}/${room.guestHealth}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (room.status == "active") MaterialTheme.colorScheme.secondaryContainer else SlateElevated,
                                            ) {
                                                Text(
                                                    if (room.status == "active") "LIVE" else "LOBBY",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (room.status == "active") SafeEmerald else AmberWarning,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // Who Is Online Right Now
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SlateCard),
                        border = BorderStroke(1.dp, SafeEmerald.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("WHO IS PLAYING NOW (${onlineUsers.size})", style = MaterialTheme.typography.titleLarge, color = SafeEmerald)
                            if (onlineUsers.isEmpty()) {
                                Text(
                                    "No players active in the last 5 minutes.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                onlineUsers.forEach { u ->
                                    val statusLabel = when (u.id) {
                                        in inMatchUids -> "IN MATCH"
                                        in inLobbyUids -> "IN LOBBY"
                                        else -> "ONLINE"
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(u.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
                                            Text(
                                                "${u.email} • ${WeaponCatalog.shortLabel(u.selectedGun)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (statusLabel == "IN MATCH") MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                                        ) {
                                            Text(
                                                statusLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (statusLabel == "IN MATCH") TacticalCrimson else SafeEmerald,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SlateCard),
                        border = BorderStroke(1.dp, SlateBorder),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("GUN USAGE REPORT", style = MaterialTheme.typography.titleLarge, color = OpticalCyan)
                            val maxCount = (gunUsageCounts.values.maxOrNull() ?: 1).coerceAtLeast(1)
                            WeaponCatalog.orderedIds.forEach { gid ->
                                val count = gunUsageCounts[gid] ?: 0
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        WeaponCatalog.shortLabel(gid).uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.width(72.dp),
                                    )
                                    LinearProgressIndicator(
                                        progress = { (count.toFloat() / maxCount.toFloat()).coerceIn(0.03f, 1f) },
                                        color = OpticalCyan,
                                        trackColor = SlateElevated,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(10.dp)
                                            .clip(RoundedCornerShape(5.dp)),
                                    )
                                    Text(
                                        "$count",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AmberWarning,
                                        modifier = Modifier.padding(start = 10.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }

            // TAB 1: USERS SEARCH, BAN/UNBAN, GUN GRANT/REMOVE, HISTORY
            1 -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search name, email, or UID…") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_user_search"),
                    )
                }

                items(filteredUsers, key = { it.id }) { u ->
                    val expanded = expandedUserId == u.id
                    val lastSeenText = u.lastSeen?.toDate()?.let {
                        SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(it)
                    } ?: "—"
                    val userMatchesCount = matches.count { u.id in it.participantUids }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = SlateCard),
                        border = BorderStroke(1.dp, if (u.isCurrentlyBanned) TacticalCrimson else SlateBorder),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedUserId = if (expanded) null else u.id }
                            .testTag("admin_user_${u.id}"),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(u.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                                    Text(u.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("UID: ${u.id.take(16)}… • $lastSeenText", style = MaterialTheme.typography.labelSmall, color = OpticalCyan)
                                }
                                if (u.isCurrentlyBanned) {
                                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(6.dp)) {
                                        Text("BANNED", style = MaterialTheme.typography.labelSmall, color = TacticalCrimson, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                    }
                                } else if (u.isAdminUser) {
                                    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(6.dp)) {
                                        Text("ADMIN", style = MaterialTheme.typography.labelSmall, color = AmberWarning, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                    }
                                }
                            }

                            if (expanded) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    "Device: ${u.deviceModel.ifBlank { "Unknown" }} • Gun: ${WeaponCatalog.shortLabel(u.selectedGun)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    "K/D: ${u.kills}/${u.deaths} • Hits: ${u.hits}/${u.shots} (${u.accuracyPercent}%) • Matches: $userMatchesCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SafeEmerald,
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("GRANT / REMOVE GUNS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    WeaponCatalog.orderedIds.forEach { gid ->
                                        val owns = gid in u.ownedGuns
                                        FilterChip(
                                            selected = owns,
                                            onClick = { onToggleUserGun(u, gid, !owns) },
                                            label = { Text(WeaponCatalog.shortLabel(gid)) },
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                if (u.isCurrentlyBanned) {
                                    Button(
                                        onClick = { onUnbanUser(u.id) },
                                        colors = ButtonDefaults.buttonColors(containerColor = SafeEmerald, contentColor = ObsidianVoid),
                                        modifier = Modifier.fillMaxWidth().height(48.dp),
                                    ) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("UNBAN ACCOUNT", style = MaterialTheme.typography.labelLarge)
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { banTarget = u },
                                        border = BorderStroke(1.dp, TacticalCrimson),
                                        modifier = Modifier.fillMaxWidth().height(48.dp),
                                    ) {
                                        Icon(Icons.Filled.Block, contentDescription = null, tint = TacticalCrimson)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("BAN ACCOUNT", color = TacticalCrimson, style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // TAB 2: GLOBAL WEAPON BALANCE EDITOR
            2 -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val ordered = WeaponCatalog.orderedIds.mapNotNull { guns[it] ?: WeaponCatalog.defaults[it] }
                items(ordered, key = { it.id }) { gun ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SlateCard),
                        border = BorderStroke(1.dp, SlateBorder),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(gun.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                                Text(
                                    "DMG ${gun.damage} • ROF ${gun.fireRateMs}ms • MAG ${gun.magSize} • ${gun.price} cr",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OpticalCyan,
                                )
                            }
                            IconButton(
                                onClick = { editGunTarget = gun },
                                modifier = Modifier.testTag("admin_edit_gun_${gun.id}"),
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit weapon", tint = AmberWarning)
                            }
                        }
                    }
                }
            }

            // TAB 3: IMMUTABLE ADMIN ACTION LOG
            3 -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (logs.isEmpty()) {
                    item {
                        Text(
                            "No administrative actions logged yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                } else {
                    items(logs, key = { it.id.ifBlank { "${it.action}_${it.createdAt}" } }) { log ->
                        val ts = log.createdAt?.toDate()?.let {
                            SimpleDateFormat("dd MMM HH:mm:ss", Locale.getDefault()).format(it)
                        } ?: "just now"
                        Surface(
                            color = SlateCard,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(log.action, style = MaterialTheme.typography.labelLarge, color = AmberWarning)
                                    Text(ts, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(log.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onBackground)
                                Text("By ${log.adminEmail.ifBlank { log.adminUid }}", style = MaterialTheme.typography.labelSmall, color = OpticalCyan)
                            }
                        }
                    }
                }
            }
        }
    }

    banTarget?.let { target ->
        BanUserDialog(
            user = target,
            onDismiss = { banTarget = null },
            onConfirmBan = { reason, duration ->
                onBanUser(target.id, reason, duration)
                banTarget = null
            },
        )
    }

    editGunTarget?.let { gun ->
        EditGunDialog(
            gun = gun,
            onDismiss = { editGunTarget = null },
            onSave = { updated ->
                onSaveGunConfig(updated)
                editGunTarget = null
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BanUserDialog(
    user: UserProfile,
    onDismiss: () -> Unit,
    onConfirmBan: (String, BanDuration) -> Unit,
) {
    var reason by remember { mutableStateOf("") }
    var duration by remember { mutableStateOf(BanDuration.ONE_DAY) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateElevated,
        title = { Text("Ban ${user.name}", style = MaterialTheme.typography.headlineMedium, color = TacticalCrimson) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { if (it.length <= 200) reason = it },
                    label = { Text("Reason shown to user") },
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(BanDuration.ONE_DAY, BanDuration.SEVEN_DAYS, BanDuration.PERMANENT).forEach { opt ->
                        FilterChip(
                            selected = duration == opt,
                            onClick = { duration = opt },
                            label = { Text(opt.label) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmBan(reason, duration) },
                colors = ButtonDefaults.buttonColors(containerColor = TacticalCrimson, contentColor = Color.White),
            ) { Text("Confirm Ban") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun EditGunDialog(
    gun: GunConfig,
    onDismiss: () -> Unit,
    onSave: (GunConfig) -> Unit,
) {
    var dmg by remember { mutableStateOf(gun.damage.toString()) }
    var rof by remember { mutableStateOf(gun.fireRateMs.toString()) }
    var mag by remember { mutableStateOf(gun.magSize.toString()) }
    var price by remember { mutableStateOf(gun.price.toString()) }
    var enabled by remember { mutableStateOf(gun.enabled) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateElevated,
        title = { Text("Edit ${gun.name}", style = MaterialTheme.typography.headlineMedium, color = AmberWarning) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(value = dmg, onValueChange = { dmg = it.filter(Char::isDigit) }, label = { Text("Damage (1–200)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                OutlinedTextField(value = rof, onValueChange = { rof = it.filter(Char::isDigit) }, label = { Text("Fire rate ms (50–3000)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                OutlinedTextField(value = mag, onValueChange = { mag = it.filter(Char::isDigit) }, label = { Text("Magazine size (1–120)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                OutlinedTextField(value = price, onValueChange = { price = it.filter(Char::isDigit) }, label = { Text("Store price (credits)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Weapon Enabled", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        gun.copy(
                            damage = (dmg.toLongOrNull() ?: gun.damage).coerceIn(1L, 200L),
                            fireRateMs = (rof.toLongOrNull() ?: gun.fireRateMs).coerceIn(50L, 3000L),
                            magSize = (mag.toLongOrNull() ?: gun.magSize).coerceIn(1L, 120L),
                            price = (price.toLongOrNull() ?: gun.price).coerceIn(0L, 50000L),
                            enabled = enabled,
                        ),
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
