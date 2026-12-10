package com.amil.treblewave.ui.screens.profile

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.data.addons.AddonClient
import com.amil.treblewave.data.addons.AddonConfig
import com.amil.treblewave.data.addons.AddonHealth
import com.amil.treblewave.data.addons.AddonManager
import com.amil.treblewave.data.remote.StreamResolver
import com.amil.treblewave.ui.components.OpaqueModalDialog
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.navigation.LocalFloatingBottomInset
import kotlinx.coroutines.launch

@Composable
fun AddonsScreen(
    addonManager: AddonManager,
    streamResolver: StreamResolver,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val floatingBottomInset = LocalFloatingBottomInset.current

    val addons by addonManager.addons.collectAsStateWithLifecycle()
    val healthMap = remember { mutableStateMapOf<String, AddonHealth>() }

    var editingAddon by remember { mutableStateOf<AddonConfig?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var qualityPickerAddon by remember { mutableStateOf<AddonConfig?>(null) }

    BackHandler(onBack = onBack)

    // Probe health of every configured add-on whenever the list or URLs change
    val probeKey = addons.joinToString("|") { "${it.id}@${it.baseUrl}@${it.authToken.hashCode()}" }
    LaunchedEffect(probeKey) {
        addons.forEach { cfg ->
            healthMap[cfg.id] = AddonHealth.Checking
            launch {
                healthMap[cfg.id] = addonManager.checkHealth(cfg)
            }
        }
    }

    if (showAddDialog || editingAddon != null) {
        AddonEditorDialog(
            existing = editingAddon,
            addonManager = addonManager,
            onDismiss = {
                showAddDialog = false
                editingAddon = null
            },
            onSaved = { saved, isEdit ->
                if (isEdit) {
                    addonManager.updateAddon(saved)
                } else {
                    addonManager.addAddon(saved)
                }
                streamResolver.clearStreamUrlCache()
                showAddDialog = false
                editingAddon = null
                Toast.makeText(
                    context,
                    if (isEdit) "Updated ${saved.displayName}" else "Added ${saved.displayName}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    qualityPickerAddon?.let { target ->
        AddonQualityPickerDialog(
            addon = target,
            onSelect = { qualityVal ->
                addonManager.setPickedQuality(target.id, qualityVal)
                streamResolver.clearStreamUrlCache()
                qualityPickerAddon = null
            },
            onDismiss = { qualityPickerAddon = null }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = floatingBottomInset + 24.dp
            ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = MaterialSymbolsRounded.ArrowBack,
                    contentDescription = "Back",
                    tint = cs.onSurface
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "Sources & Add-ons",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                onClick = { showAddDialog = true },
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add")
            }
        }

        // Info card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = cs.surfaceContainerLow,
            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(cs.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Extension,
                        contentDescription = null,
                        tint = cs.onPrimaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "BitChord-Compatible HTTP Add-ons",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface
                    )
                    Text(
                        text = "Connect external HTTP add-ons for Tidal, Qobuz, or self-hosted servers (/manifest.json, /search, /stream). Enabled add-ons are tried in priority order with YouTube Music as automatic fallback.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }

        // Source priority list
        Text(
            text = "Resolution Priority",
            style = MaterialTheme.typography.labelLarge,
            color = cs.primary,
            modifier = Modifier.padding(horizontal = 6.dp)
        )

        if (addons.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = cs.surfaceContainerLow,
                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.30f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Extension,
                        contentDescription = null,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "No external add-ons added yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onSurface
                    )
                    Text(
                        text = "Paste an add-on URL or manifest.json link to stream lossless FLAC or Hi-Res audio from Tidal, Qobuz, or your own server.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(onClick = { showAddDialog = true }) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add HTTP Add-on")
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                addons.forEachIndexed { index, config ->
                    AddonCardItem(
                        rank = index + 1,
                        totalCount = addons.size,
                        config = config,
                        health = healthMap[config.id] ?: AddonHealth.Checking,
                        onToggleEnabled = { enabled ->
                            addonManager.setAddonEnabled(config.id, enabled)
                            streamResolver.clearStreamUrlCache()
                        },
                        onMoveUp = {
                            addonManager.moveAddon(index, index - 1)
                            streamResolver.clearStreamUrlCache()
                        },
                        onMoveDown = {
                            addonManager.moveAddon(index, index + 1)
                            streamResolver.clearStreamUrlCache()
                        },
                        onPickQuality = { qualityPickerAddon = config },
                        onEdit = { editingAddon = config },
                        onDelete = {
                            addonManager.removeAddon(config.id)
                            streamResolver.clearStreamUrlCache()
                            Toast.makeText(context, "Removed ${config.displayName}", Toast.LENGTH_SHORT).show()
                        },
                        onRetest = {
                            healthMap[config.id] = AddonHealth.Checking
                            scope.launch {
                                healthMap[config.id] = addonManager.checkHealth(config)
                            }
                        }
                    )
                }
            }
        }

        // Built-in YouTube Music fallback card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = cs.surfaceContainerLow,
            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.30f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(cs.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "#${addons.size + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSecondaryContainer
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "YouTube Music",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = cs.onSurface
                    )
                    Text(
                        text = "Built-in catalog & automatic fallback when an add-on does not hold a track",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = cs.primaryContainer
                ) {
                    Text(
                        text = "Always on",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AddonCardItem(
    rank: Int,
    totalCount: Int,
    config: AddonConfig,
    health: AddonHealth,
    onToggleEnabled: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onPickQuality: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onRetest: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = cs.surfaceContainerLow,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (config.enabled) cs.primaryContainer else cs.surfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "#$rank",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (config.enabled) cs.onPrimaryContainer else cs.onSurfaceVariant
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = config.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (config.version.isNotBlank()) {
                            Text(
                                text = "v${config.version}",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = AddonClient.redactedUrl(config.baseUrl),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Switch(
                    checked = config.enabled,
                    onCheckedChange = onToggleEnabled
                )
            }

            if (config.description.isNotBlank()) {
                Text(
                    text = config.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Health + Quality row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HealthStatusChip(health = health, onClick = onRetest)

                if (config.qualityOptions.size > 1) {
                    val activeLabel = config.activeQuality?.label ?: "Best"
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = cs.secondaryContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onPickQuality)
                    ) {
                        Text(
                            text = "Quality: $activeLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))

            // Controls row: reorder, edit, delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = onMoveUp,
                        enabled = rank > 1,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.KeyboardArrowUp,
                            contentDescription = "Move up",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = rank < totalCount,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.KeyboardArrowDown,
                            contentDescription = "Move down",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onEdit) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit")
                    }
                    TextButton(onClick = onDelete) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Delete,
                            contentDescription = null,
                            tint = cs.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Remove", color = cs.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthStatusChip(
    health: AddonHealth,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val (bg, fg, text) = when (health) {
        AddonHealth.Checking -> Triple(cs.surfaceContainerHighest, cs.onSurfaceVariant, "Checking...")
        is AddonHealth.Ok -> Triple(cs.primaryContainer.copy(alpha = 0.7f), cs.onPrimaryContainer, health.detail ?: "Online")
        is AddonHealth.Unreachable -> Triple(cs.errorContainer.copy(alpha = 0.7f), cs.onErrorContainer, health.reason)
        is AddonHealth.Rejected -> Triple(cs.errorContainer, cs.onErrorContainer, health.reason)
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            when (health) {
                AddonHealth.Checking -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.5.dp,
                        color = fg
                    )
                }
                is AddonHealth.Ok -> {
                    Icon(
                        imageVector = MaterialSymbolsRounded.CheckCircle,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(14.dp)
                    )
                }
                else -> {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Error,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AddonEditorDialog(
    existing: AddonConfig?,
    addonManager: AddonManager,
    onDismiss: () -> Unit,
    onSaved: (AddonConfig, Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    var urlText by remember(existing) { mutableStateOf(existing?.baseUrl.orEmpty()) }
    var nameText by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var authTokenText by remember(existing) { mutableStateOf(existing?.authToken.orEmpty()) }
    var isTesting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    OpaqueModalDialog(
        title = if (existing == null) "Add HTTP Add-on" else "Edit Add-on",
        onDismissRequest = { if (!isTesting) onDismiss() },
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Paste an add-on root URL or manifest.json URL (BitChord-compatible).",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )

                OutlinedTextField(
                    value = urlText,
                    onValueChange = {
                        urlText = it
                        errorMessage = null
                    },
                    label = { Text("Add-on URL") },
                    placeholder = { Text("https://example.com/manifest.json") },
                    singleLine = true,
                    enabled = !isTesting,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = nameText,
                    onValueChange = { nameText = it },
                    label = { Text("Display Name (optional)") },
                    placeholder = { Text("Auto-detected from manifest") },
                    singleLine = true,
                    enabled = !isTesting,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = authTokenText,
                    onValueChange = { authTokenText = it },
                    label = { Text("Auth Token / API Key (optional)") },
                    placeholder = { Text("Only if required by your server") },
                    singleLine = true,
                    enabled = !isTesting,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.error
                    )
                }
            }
        },
        actions = {
            TextButton(
                onClick = onDismiss,
                enabled = !isTesting
            ) {
                Text("Cancel")
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                enabled = !isTesting && urlText.isNotBlank(),
                onClick = {
                    val duplicate = addonManager.duplicateOf(urlText, exceptId = existing?.id)
                    if (duplicate != null) {
                        errorMessage = "Already added as \"${duplicate.displayName}\""
                        return@Button
                    }
                    isTesting = true
                    errorMessage = null
                    scope.launch {
                        val result = addonManager.probeAndIdentify(
                            rawUrl = urlText,
                            customName = nameText,
                            authToken = authTokenText,
                            existing = existing
                        )
                        isTesting = false
                        result.fold(
                            onSuccess = { verified -> onSaved(verified, existing != null) },
                            onFailure = { err ->
                                errorMessage = err.message ?: "Failed to connect to add-on"
                            }
                        )
                    }
                }
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = cs.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Testing...")
                } else {
                    Text(if (existing == null) "Test & Add" else "Save")
                }
            }
        }
    )
}

@Composable
private fun AddonQualityPickerDialog(
    addon: AddonConfig,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val currentVal = addon.activeQuality?.value
    OpaqueModalDialog(
        title = "${addon.displayName} Quality",
        onDismissRequest = onDismiss,
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                addon.qualityOptions.forEach { option ->
                    val isSelected = option.value == currentVal
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) cs.secondaryContainer else cs.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelect(option.value) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isSelected) cs.onSecondaryContainer else cs.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.Check,
                                    contentDescription = null,
                                    tint = cs.onSecondaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        actions = {
            OutlinedButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
