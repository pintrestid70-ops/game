package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppSettings
import com.example.data.model.GunConfig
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

@Composable
fun GunStoreScreen(
    profile: UserProfile,
    guns: Map<String, GunConfig>,
    isBusy: Boolean,
    onEquipGun: (String) -> Unit,
    onBuyGun: (GunConfig) -> Unit,
) {
    val orderedGuns = WeaponCatalog.orderedIds.mapNotNull { guns[it] ?: WeaponCatalog.defaults[it] }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = if (maxWidth >= 640.dp) 2 else 1
        val chunkedGuns = orderedGuns.chunked(columns)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("ARMORY", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                        Text("Balances sync live from cloud config", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.6f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.MonetizationOn, contentDescription = "Credits", tint = AmberWarning, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("${profile.coins}", style = MaterialTheme.typography.titleLarge, color = AmberWarning)
                        }
                    }
                }
            }

            items(chunkedGuns, key = { row -> row.joinToString("_") { it.id } }) { rowGuns ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    rowGuns.forEach { gun ->
                        GunStoreCard(
                            gun = gun,
                            owned = gun.id in profile.ownedGuns,
                            equipped = profile.selectedGun == gun.id,
                            canAfford = profile.coins >= gun.price,
                            isBusy = isBusy,
                            onEquipGun = onEquipGun,
                            onBuyGun = onBuyGun,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (rowGuns.size < columns) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun GunStoreCard(
    gun: GunConfig,
    owned: Boolean,
    equipped: Boolean,
    canAfford: Boolean,
    isBusy: Boolean,
    onEquipGun: (String) -> Unit,
    onBuyGun: (GunConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = if (equipped) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else SlateCard),
        border = BorderStroke(1.dp, if (equipped) OpticalCyan else SlateBorder),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.testTag("gun_card_${gun.id}"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Surface(
                        color = SlateElevated,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = WeaponCatalog.roleTag(gun.id),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (equipped) OpticalCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(gun.name, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                }
                if (!gun.enabled) {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(8.dp)) {
                        Text("DISABLED", style = MaterialTheme.typography.labelSmall, color = TacticalCrimson, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                    }
                } else if (equipped) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = "Equipped", tint = OpticalCyan, modifier = Modifier.size(28.dp))
                } else if (!owned) {
                    Icon(Icons.Filled.Lock, contentDescription = "Locked", tint = AmberWarning, modifier = Modifier.size(24.dp))
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            StatBar("DAMAGE", gun.damage.toInt(), 90, TacticalCrimson, "${gun.damage}")
            Spacer(modifier = Modifier.height(6.dp))
            StatBar("FIRE RATE", (1200 - gun.fireRateMs.toInt()).coerceIn(100, 1150), 1150, OpticalCyan, "${gun.fireRateMs}ms")
            Spacer(modifier = Modifier.height(6.dp))
            StatBar("MAGAZINE", gun.magSize.toInt(), 36, SafeEmerald, "${gun.magSize}")
            Spacer(modifier = Modifier.height(6.dp))
            StatBar("RECOIL", gun.recoil.toInt(), 18, AmberWarning, "${gun.recoil}")

            Spacer(modifier = Modifier.height(14.dp))
            when {
                equipped -> OutlinedButton(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Text("EQUIPPED", color = OpticalCyan, style = MaterialTheme.typography.labelLarge)
                }
                owned -> Button(
                    onClick = { onEquipGun(gun.id) },
                    enabled = gun.enabled,
                    colors = ButtonDefaults.buttonColors(containerColor = OpticalCyan, contentColor = ObsidianVoid),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("equip_gun_${gun.id}"),
                ) {
                    Text("EQUIP ${WeaponCatalog.shortLabel(gun.id).uppercase()}", style = MaterialTheme.typography.labelLarge)
                }
                else -> Button(
                    onClick = { onBuyGun(gun) },
                    enabled = gun.enabled && canAfford && !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = AmberWarning, contentColor = ObsidianVoid),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("buy_gun_${gun.id}"),
                ) {
                    Icon(Icons.Filled.MonetizationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (canAfford) "UNLOCK • ${gun.price} CREDITS" else "NEED ${gun.price} CREDITS",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatBar(label: String, value: Int, maxValue: Int, color: Color, displayValue: String) {
    val progress = (value.toFloat() / maxValue.toFloat()).coerceIn(0.05f, 1f)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(74.dp),
        )
        LinearProgressIndicator(
            progress = { progress },
            color = color,
            trackColor = SlateElevated,
            modifier = Modifier
                .weight(1f)
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp)),
        )
        Text(
            text = displayValue,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .width(48.dp)
                .padding(start = 8.dp),
        )
    }
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onToggleBlood: (Boolean) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleSkeleton: (Boolean) -> Unit,
    onChangeSensitivity: (Float) -> Unit = {},
    onShowSafetyAgain: () -> Unit,
    onSignOut: () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 640.dp
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text("SETTINGS", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                Text("Customize combat feedback & safety preferences", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (isWide) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        SettingToggleCard(
                            icon = Icons.Filled.WaterDrop,
                            iconTint = if (settings.bloodEffects) TacticalCrimson else SafeEmerald,
                            title = stringResource(R.string.settings_blood_title),
                            description = stringResource(R.string.settings_blood_desc),
                            checked = settings.bloodEffects,
                            tag = "settings_blood_toggle",
                            onCheckedChange = onToggleBlood,
                            modifier = Modifier.weight(1f),
                        )
                        SettingToggleCard(
                            icon = Icons.AutoMirrored.Filled.VolumeUp,
                            iconTint = OpticalCyan,
                            title = stringResource(R.string.settings_sound_title),
                            description = stringResource(R.string.settings_sound_desc),
                            checked = settings.soundEnabled,
                            tag = "settings_sound_toggle",
                            onCheckedChange = onToggleSound,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        SettingToggleCard(
                            icon = Icons.Filled.Vibration,
                            iconTint = AmberWarning,
                            title = stringResource(R.string.settings_haptics_title),
                            description = stringResource(R.string.settings_haptics_desc),
                            checked = settings.hapticsEnabled,
                            tag = "settings_haptics_toggle",
                            onCheckedChange = onToggleHaptics,
                            modifier = Modifier.weight(1f),
                        )
                        SettingToggleCard(
                            icon = Icons.Filled.MyLocation,
                            iconTint = SafeEmerald,
                            title = stringResource(R.string.settings_skeleton_title),
                            description = stringResource(R.string.settings_skeleton_desc),
                            checked = settings.skeletonOverlay,
                            tag = "settings_skeleton_toggle",
                            onCheckedChange = onToggleSkeleton,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                item {
                    SettingToggleCard(
                        icon = Icons.Filled.WaterDrop,
                        iconTint = if (settings.bloodEffects) TacticalCrimson else SafeEmerald,
                        title = stringResource(R.string.settings_blood_title),
                        description = stringResource(R.string.settings_blood_desc),
                        checked = settings.bloodEffects,
                        tag = "settings_blood_toggle",
                        onCheckedChange = onToggleBlood,
                    )
                }
                item {
                    SettingToggleCard(
                        icon = Icons.AutoMirrored.Filled.VolumeUp,
                        iconTint = OpticalCyan,
                        title = stringResource(R.string.settings_sound_title),
                        description = stringResource(R.string.settings_sound_desc),
                        checked = settings.soundEnabled,
                        tag = "settings_sound_toggle",
                        onCheckedChange = onToggleSound,
                    )
                }
                item {
                    SettingToggleCard(
                        icon = Icons.Filled.Vibration,
                        iconTint = AmberWarning,
                        title = stringResource(R.string.settings_haptics_title),
                        description = stringResource(R.string.settings_haptics_desc),
                        checked = settings.hapticsEnabled,
                        tag = "settings_haptics_toggle",
                        onCheckedChange = onToggleHaptics,
                    )
                }
                item {
                    SettingToggleCard(
                        icon = Icons.Filled.MyLocation,
                        iconTint = SafeEmerald,
                        title = stringResource(R.string.settings_skeleton_title),
                        description = stringResource(R.string.settings_skeleton_desc),
                        checked = settings.skeletonOverlay,
                        tag = "settings_skeleton_toggle",
                        onCheckedChange = onToggleSkeleton,
                    )
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SlateCard),
                    border = BorderStroke(1.dp, SlateBorder),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.Tune, contentDescription = null, tint = OpticalCyan)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = stringResource(R.string.settings_sensitivity_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_sensitivity_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            TextButton(
                                onClick = { onChangeSensitivity(1.0f) },
                                modifier = Modifier.testTag("settings_sensitivity_reset"),
                            ) {
                                Text(
                                    text = "${(settings.aimSensitivity * 100).toInt()}%",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = OpticalCyan,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Slider(
                            value = settings.aimSensitivity.coerceIn(0.5f, 2.0f),
                            onValueChange = onChangeSensitivity,
                            valueRange = 0.5f..2.0f,
                            steps = 14,
                            colors = SliderDefaults.colors(
                                thumbColor = OpticalCyan,
                                activeTrackColor = OpticalCyan,
                                inactiveTrackColor = SlateElevated,
                            ),
                            modifier = Modifier.testTag("settings_sensitivity_slider"),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("0.5x Precision", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("1.0x Default", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("2.0x Rapid", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Security, contentDescription = "Privacy", tint = SafeEmerald)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.privacy_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                if (isWide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onShowSafetyAgain,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("settings_safety_button"),
                        ) {
                            Text("Review Safety Rules", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            border = BorderStroke(1.dp, TacticalCrimson.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("settings_sign_out_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = TacticalCrimson)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.sign_out), color = TacticalCrimson, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onShowSafetyAgain,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_safety_button"),
                        ) {
                            Text("Review Safety Rules", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            border = BorderStroke(1.dp, TacticalCrimson.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("settings_sign_out_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = TacticalCrimson)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.sign_out), color = TacticalCrimson, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun SettingToggleCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    description: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = SlateCard,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, SlateBorder),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = iconTint.copy(alpha = 0.16f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = title, tint = iconTint, modifier = Modifier.size(22.dp))
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = OpticalCyan),
                modifier = Modifier.testTag(tag),
            )
        }
    }
}
