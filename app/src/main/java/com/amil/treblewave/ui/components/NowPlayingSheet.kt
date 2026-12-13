package com.amil.treblewave.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import com.amil.treblewave.ui.motion.AnimatedEqualizerBars
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.TrebleMotion
import com.amil.treblewave.ui.motion.pressScale
import com.amil.treblewave.ui.motion.sharedArtworkElement
import com.amil.treblewave.ui.motion.sharedContainerBounds
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import com.amil.treblewave.data.preferences.LyricsProvider
import com.amil.treblewave.data.preferences.NowPlayingBackgroundStyle
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.RelatedContent
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.domain.model.TrackLyrics
import com.amil.treblewave.media.PlayerUiState
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.TrebleWaveColors
import com.amil.treblewave.ui.theme.liquidGlassPill
import com.amil.treblewave.ui.theme.liquidGlassSheen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal enum class NowPlayingTab {
    PLAYER,
    UP_NEXT,
    LYRICS,
    RELATED
}

internal data class AudioOutputDeviceUi(
    val deviceId: Int?,
    val label: String,
    val subtitle: String,
    val icon: ImageVector,
    val isActive: Boolean
)

internal data class AudioOutputState(
    val activeLabel: String,
    val activeIcon: ImageVector,
    val devices: List<AudioOutputDeviceUi>
)

internal data class NowPlayingPalette(
    val isDarkBackdrop: Boolean,
    val onBackdrop: Color,
    val onBackdropVariant: Color,
    val onBackdropMuted: Color,
    val chipContainer: Color,
    val chipSelectedContainer: Color,
    val divider: Color,
    val playButtonBg: Color,
    val playButtonContent: Color,
    val skipButtonBg: Color,
    val lyricsPillBg: Color,
    val activeRowBg: Color,
    val draggedRowBg: Color,
    val seekTrackInactive: Color,
    val seekTrackActive: Color,
    val useTextShadow: Boolean
)

@Composable
internal fun CompactPlayingHeader(
    track: Track,
    isPlaying: Boolean,
    isBuffering: Boolean,
    palette: NowPlayingPalette,
    onClickHeader: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onOpenTrackMenu: () -> Unit,
    onDragDownDelta: (Float) -> Unit,
    onDragDownRelease: (Float) -> Unit,
    renderOwnArtwork: Boolean = false,
    contentAlpha: Float = 1f
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = contentAlpha }
    ) {
        val headerDragModifier = if (renderOwnArtwork) {
            Modifier.pointerInput(track.videoId) {
                val velocityTracker = VelocityTracker()
                detectVerticalDragGestures(
                    onDragStart = { velocityTracker.resetTracking() },
                    onDragCancel = {
                        velocityTracker.resetTracking()
                        onDragDownRelease(0f)
                    },
                    onDragEnd = {
                        val vy = velocityTracker.calculateVelocity().y
                        velocityTracker.resetTracking()
                        onDragDownRelease(vy)
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        onDragDownDelta(dragAmount)
                    }
                )
            }
        } else {
            Modifier
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(headerDragModifier)
                .clickable(enabled = contentAlpha > 0.4f, onClick = onClickHeader)
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (renderOwnArtwork) {
                ArtworkImage(
                    videoId = track.videoId,
                    thumbnailUrl = track.thumbnailUrl,
                    contentDescription = track.title,
                    cornerRadius = 10.dp,
                    targetSizePx = 512,
                    modifier = Modifier.size(44.dp)
                )
            } else {
                // Single shared artwork from ExpandablePlayerContainer glides directly into this 44.dp slot
                Spacer(modifier = Modifier.size(44.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.onBackdrop,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .basicMarquee(
                            iterations = Int.MAX_VALUE,
                            initialDelayMillis = 1200,
                            repeatDelayMillis = 2000,
                            velocity = 36.dp
                        )
                )
                Text(
                    text = track.cleanArtist,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.onBackdropVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onTogglePlayPause) {
                if (isBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = palette.onBackdrop
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) MaterialSymbolsRounded.Pause else MaterialSymbolsRounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = palette.onBackdrop,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            IconButton(
                onClick = onOpenTrackMenu,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.MoreVert,
                    contentDescription = "Track options",
                    tint = palette.onBackdrop,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        HorizontalDivider(color = palette.divider)
    }
}

@Composable
internal fun QueueRelatedTabSwitcher(
    selectedTab: NowPlayingTab,
    palette: NowPlayingPalette,
    onSelectTab: (NowPlayingTab) -> Unit
) {
    val strings = LocalAppStrings.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val pillShape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .height(40.dp)
            .then(
                if (liquidGlass) {
                    Modifier.liquidGlassPill(
                        shape = pillShape,
                        fillColor = LiquidGlassStyle.playerGlassControlFill(palette.isDarkBackdrop),
                        isDark = palette.isDarkBackdrop
                    )
                } else {
                    Modifier
                        .clip(pillShape)
                        .background(palette.chipContainer)
                }
            )
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val tabs = listOf(
            NowPlayingTab.UP_NEXT to strings.tabUpNext,
            NowPlayingTab.RELATED to strings.tabRelated
        )
        tabs.forEach { (tab, label) ->
            val isSelected = selectedTab == tab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(
                        if (isSelected && liquidGlass) {
                            Modifier.liquidGlassPill(
                                shape = pillShape,
                                fillColor = LiquidGlassStyle.playerGlassControlFill(palette.isDarkBackdrop, selected = true),
                                isDark = palette.isDarkBackdrop,
                                borderWidth = 0.75.dp
                            )
                        } else {
                            Modifier
                                .clip(pillShape)
                                .background(if (isSelected) palette.chipSelectedContainer else Color.Transparent)
                        }
                    )
                    .clickable { onSelectTab(tab) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isSelected) palette.onBackdrop else palette.onBackdropVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
internal fun PillSeekBar(
    positionMs: Long,
    durationMs: Long,
    palette: NowPlayingPalette,
    onDragPositionMs: (Float) -> Unit,
    onDragFinished: () -> Unit,
    onTapSeekMs: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val progressFraction = if (durationMs > 0L) {
        (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    var isScrubbing by remember { mutableStateOf(false) }
    val barHeight by animateDpAsState(
        targetValue = if (isScrubbing) 12.5.dp else 7.5.dp,
        animationSpec = tween(durationMillis = 120),
        label = "pill_seekbar_height"
    )

    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestOnDragPositionMs by rememberUpdatedState(onDragPositionMs)
    val latestOnDragFinished by rememberUpdatedState(onDragFinished)
    val latestOnTapSeekMs by rememberUpdatedState(onTapSeekMs)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp)
            .pointerInput(safeDuration) {
                detectTapGestures { offset ->
                    val dur = latestDurationMs
                    if (dur > 0L && size.width > 0) {
                        val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        latestOnTapSeekMs((frac * dur).toLong())
                    }
                }
            }
            .pointerInput(safeDuration) {
                detectHorizontalDragGestures(
                    onDragStart = { startOffset ->
                        val dur = latestDurationMs
                        if (dur > 0L && size.width > 0) {
                            isScrubbing = true
                            val frac = (startOffset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            latestOnDragPositionMs(frac * dur.toFloat())
                        }
                    },
                    onDragCancel = {
                        isScrubbing = false
                        latestOnDragFinished()
                    },
                    onDragEnd = {
                        isScrubbing = false
                        latestOnDragFinished()
                    },
                    onHorizontalDrag = { change, _ ->
                        val dur = latestDurationMs
                        if (dur > 0L && size.width > 0) {
                            change.consume()
                            val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            latestOnDragPositionMs(frac * dur.toFloat())
                        }
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val trackMaxWidth = maxWidth
        val filledWidth = if (progressFraction > 0f) {
            (trackMaxWidth * progressFraction).coerceAtLeast(barHeight)
        } else {
            0.dp
        }

        // Inactive full-pill track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .clip(RoundedCornerShape(50))
                .background(palette.seekTrackInactive)
        ) {
            // Active full-pill progress fill
            if (filledWidth > 0.dp) {
                Box(
                    modifier = Modifier
                        .width(filledWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(palette.seekTrackActive)
                )
            }
        }
    }
}

@Composable
internal fun NowPlayingBottomActionBar(
    selectedTab: NowPlayingTab,
    audioOutputState: AudioOutputState,
    palette: NowPlayingPalette,
    onToggleLyrics: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onToggleQueue: () -> Unit
) {
    val isLyricsActive = selectedTab == NowPlayingTab.LYRICS
    val isQueueActive = selectedTab == NowPlayingTab.UP_NEXT || selectedTab == NowPlayingTab.RELATED
    val liquidGlass = LocalLiquidGlassEnabled.current
    val pillShape = RoundedCornerShape(50)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Top
    ) {
        // Left: Lyrics toggle
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggleLyrics
                )
                .padding(vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .then(
                        if (isLyricsActive && liquidGlass) {
                            Modifier.liquidGlassPill(
                                shape = pillShape,
                                fillColor = LiquidGlassStyle.playerGlassControlFill(palette.isDarkBackdrop, selected = true),
                                isDark = palette.isDarkBackdrop,
                                borderWidth = 0.75.dp
                            )
                        } else {
                            Modifier
                                .clip(pillShape)
                                .background(if (isLyricsActive) palette.chipSelectedContainer else Color.Transparent)
                        }
                    )
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.LyricsFilled,
                    contentDescription = "Lyrics",
                    tint = if (isLyricsActive) palette.onBackdrop else palette.onBackdropVariant,
                    modifier = Modifier.size(23.dp)
                )
            }
        }

        // Center: Active Audio Output Device (aligned on exact same 34.dp icon row as Lyrics & Queue)
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onOpenAudioOutput
                )
                .padding(vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = audioOutputState.activeIcon,
                    contentDescription = audioOutputState.activeLabel,
                    tint = palette.onBackdrop.copy(alpha = 0.90f),
                    modifier = Modifier.size(23.dp)
                )
            }
            Text(
                text = audioOutputState.activeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = palette.onBackdropMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }

        // Right: Up Next / Queue & Related toggle
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggleQueue
                )
                .padding(vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .then(
                        if (isQueueActive && liquidGlass) {
                            Modifier.liquidGlassPill(
                                shape = pillShape,
                                fillColor = LiquidGlassStyle.playerGlassControlFill(palette.isDarkBackdrop, selected = true),
                                isDark = palette.isDarkBackdrop,
                                borderWidth = 0.75.dp
                            )
                        } else {
                            Modifier
                                .clip(pillShape)
                                .background(if (isQueueActive) palette.chipSelectedContainer else Color.Transparent)
                        }
                    )
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.List,
                    contentDescription = "Up Next queue",
                    tint = if (isQueueActive) palette.onBackdrop else palette.onBackdropVariant,
                    modifier = Modifier.size(23.dp)
                )
            }
        }
    }
}

@Composable
internal fun rememberAudioOutputState(
    context: Context,
    preferredAudioDeviceId: Int? = null
): AudioOutputState {
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    var state by remember(audioManager, preferredAudioDeviceId) {
        mutableStateOf(queryAudioOutputState(audioManager, preferredAudioDeviceId))
    }

    DisposableEffect(audioManager, preferredAudioDeviceId) {
        if (audioManager == null) {
            onDispose { }
        } else {
            val callback = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    state = queryAudioOutputState(audioManager, preferredAudioDeviceId)
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    state = queryAudioOutputState(audioManager, preferredAudioDeviceId)
                }
            }
            audioManager.registerAudioDeviceCallback(callback, null)
            state = queryAudioOutputState(audioManager, preferredAudioDeviceId)
            onDispose {
                audioManager.unregisterAudioDeviceCallback(callback)
            }
        }
    }

    return state
}

private fun queryAudioOutputState(
    audioManager: AudioManager?,
    preferredAudioDeviceId: Int? = null
): AudioOutputState {
    if (audioManager == null) {
        return AudioOutputState(
            activeLabel = "Phone speaker",
            activeIcon = MaterialSymbolsRounded.Speaker,
            devices = listOf(
                AudioOutputDeviceUi(
                    deviceId = null,
                    label = "Phone speaker",
                    subtitle = "Built-in speaker",
                    icon = MaterialSymbolsRounded.Speaker,
                    isActive = true
                )
            )
        )
    }

    val outputs = runCatching {
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
    }.getOrDefault(emptyList())

    val bluetoothTypes = buildSet {
        add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
        add(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(AudioDeviceInfo.TYPE_BLE_HEADSET)
            add(AudioDeviceInfo.TYPE_BLE_SPEAKER)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            add(AudioDeviceInfo.TYPE_HEARING_AID)
        }
    }

    val wiredHeadsetTypes = buildSet {
        add(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
        add(AudioDeviceInfo.TYPE_WIRED_HEADSET)
        add(AudioDeviceInfo.TYPE_USB_HEADSET)
        add(AudioDeviceInfo.TYPE_USB_DEVICE)
    }

    val btDevice = outputs.firstOrNull { it.type in bluetoothTypes }
    val wiredDevice = outputs.firstOrNull { it.type in wiredHeadsetTypes }
    val speakerDevice = outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }

    val btLabel = btDevice?.let { dev ->
        val name = dev.productName?.toString()?.trim().orEmpty()
        if (name.isNotBlank() && !name.equals(Build.MODEL, ignoreCase = true)) name else "Your earbuds"
    }
    val wiredLabel = wiredDevice?.let { dev ->
        val name = dev.productName?.toString()?.trim().orEmpty()
        if (name.isNotBlank() && !name.equals(Build.MODEL, ignoreCase = true)) name else "Headphones"
    }

    // Determine which output is currently active (honoring explicit user override when connected)
    val preferredMatch = preferredAudioDeviceId?.let { id ->
        when {
            btDevice != null && btDevice.id == id -> "bt"
            wiredDevice != null && wiredDevice.id == id -> "wired"
            speakerDevice != null && speakerDevice.id == id -> "speaker"
            else -> null
        }
    }
    val activeKey = preferredMatch ?: when {
        btDevice != null -> "bt"
        wiredDevice != null -> "wired"
        else -> "speaker"
    }

    val activeIcon: ImageVector
    val activeLabel: String
    when (activeKey) {
        "bt" -> {
            activeIcon = MaterialSymbolsRounded.Earbuds
            activeLabel = btLabel ?: "Your earbuds"
        }
        "wired" -> {
            activeIcon = MaterialSymbolsRounded.Headphones
            activeLabel = wiredLabel ?: "Headphones"
        }
        else -> {
            activeIcon = MaterialSymbolsRounded.Speaker
            activeLabel = "Phone speaker"
        }
    }

    val deviceItems = buildList {
        if (btDevice != null) {
            add(
                AudioOutputDeviceUi(
                    deviceId = btDevice.id,
                    label = btLabel ?: "Your earbuds",
                    subtitle = "Bluetooth audio",
                    icon = MaterialSymbolsRounded.Earbuds,
                    isActive = activeKey == "bt"
                )
            )
        }
        if (wiredDevice != null) {
            add(
                AudioOutputDeviceUi(
                    deviceId = wiredDevice.id,
                    label = wiredLabel ?: "Headphones",
                    subtitle = "Wired audio",
                    icon = MaterialSymbolsRounded.Headphones,
                    isActive = activeKey == "wired"
                )
            )
        }
        add(
            AudioOutputDeviceUi(
                deviceId = speakerDevice?.id,
                label = "Phone speaker",
                subtitle = "Built-in speaker",
                icon = MaterialSymbolsRounded.Speaker,
                isActive = activeKey == "speaker"
            )
        )
    }

    return AudioOutputState(
        activeLabel = activeLabel,
        activeIcon = activeIcon,
        devices = deviceItems
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AudioOutputBottomSheet(
    outputState: AudioOutputState,
    onDismiss: () -> Unit,
    onSelectDevice: (Int?) -> Unit,
    onOpenSystemAudioSettings: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = if (liquidGlass) LiquidGlassStyle.sheetFill(cs, isDark) else cs.surfaceContainerLow,
        contentColor = cs.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 26.dp)
        ) {
            val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
            Text(
                text = strings.audioOutputTitle,
                style = MaterialTheme.typography.titleLarge,
                color = cs.onSurface,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp)
            )

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.45f))

            outputState.devices.forEach { device ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectDevice(device.deviceId) }
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = device.icon,
                        contentDescription = null,
                        tint = if (device.isActive) cs.primary else cs.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = device.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (device.isActive) cs.primary else cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = device.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    if (device.isActive) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Check,
                            contentDescription = "Active output",
                            tint = cs.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.45f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenSystemAudioSettings)
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.Earbuds,
                    contentDescription = null,
                    tint = cs.onSurface,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = strings.audioOutputTitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = cs.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = MaterialSymbolsRounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}


// --- Tab 2: Up Next / Queue Panel with Drag-to-Reorder, Swipe-to-Remove & Clear Queue ---

private data class QueueRowEntry(
    val stableKey: String,
    val track: Track
)

@Composable
internal fun UpNextQueuePanel(
    queue: List<Track>,
    currentQueueIndex: Int,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    autoplayEnabled: Boolean,
    isFetchingRadio: Boolean,
    palette: NowPlayingPalette,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onToggleAutoplay: () -> Unit,
    onClearQueue: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit
) {
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val rowHeightPx = with(density) { 62.dp.toPx() }
    val edgeHotzonePx = with(density) { 78.dp.toPx() }

    // Build stable keys per occurrence of a videoId so swapping two rows mid-drag
    // never changes a row's composable key or cancels its active pointerInput gesture.
    val queueEntries = remember(queue) {
        val counts = mutableMapOf<String, Int>()
        queue.map { track ->
            val occ = (counts[track.videoId] ?: 0) + 1
            counts[track.videoId] = occ
            QueueRowEntry(
                stableKey = "queue_item_${track.videoId}_$occ",
                track = track
            )
        }
    }

    var draggedStableKey by remember { mutableStateOf<String?>(null) }
    var dragVisualOffsetY by remember { mutableFloatStateOf(0f) }
    val latestQueueEntries by rememberUpdatedState(queueEntries)
    val latestOnMoveQueueItem by rememberUpdatedState(onMoveQueueItem)

    // Continuous smooth auto-scroll when dragging a track near the top or bottom viewport edge
    LaunchedEffect(draggedStableKey) {
        val activeKey = draggedStableKey ?: return@LaunchedEffect
        while (draggedStableKey == activeKey) {
            val layoutInfo = listState.layoutInfo
            val draggedInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeKey }
            if (draggedInfo != null) {
                val viewportStart = layoutInfo.viewportStartOffset.toFloat()
                val viewportEnd = layoutInfo.viewportEndOffset.toFloat()
                val visualTop = draggedInfo.offset.toFloat() + dragVisualOffsetY
                val visualBottom = visualTop + draggedInfo.size.toFloat()

                val scrollDelta = when {
                    visualTop < viewportStart + edgeHotzonePx && listState.canScrollBackward -> {
                        val intensity = ((viewportStart + edgeHotzonePx - visualTop) / edgeHotzonePx)
                            .coerceIn(0.15f, 1.5f)
                        -(intensity * 20f)
                    }
                    visualBottom > viewportEnd - edgeHotzonePx && listState.canScrollForward -> {
                        val intensity = ((visualBottom - (viewportEnd - edgeHotzonePx)) / edgeHotzonePx)
                            .coerceIn(0.15f, 1.5f)
                        +(intensity * 20f)
                    }
                    else -> 0f
                }

                if (scrollDelta != 0f) {
                    val consumed = listState.scrollBy(scrollDelta)
                    if (consumed != 0f) {
                        dragVisualOffsetY += consumed
                        val entriesSnapshot = latestQueueEntries
                        var curIdx = entriesSnapshot.indexOfFirst { it.stableKey == activeKey }
                        val swapThreshold = rowHeightPx * 0.72f
                        while (curIdx in entriesSnapshot.indices) {
                            if (dragVisualOffsetY >= swapThreshold && curIdx < entriesSnapshot.lastIndex) {
                                latestOnMoveQueueItem(curIdx, curIdx + 1)
                                curIdx++
                                dragVisualOffsetY -= rowHeightPx
                            } else if (dragVisualOffsetY <= -swapThreshold && curIdx > 0) {
                                latestOnMoveQueueItem(curIdx, curIdx - 1)
                                curIdx--
                                dragVisualOffsetY += rowHeightPx
                            } else {
                                break
                            }
                        }
                    }
                }
            }
            delay(16L)
        }
    }

    LaunchedEffect(currentQueueIndex) {
        if (draggedStableKey == null && currentQueueIndex in queue.indices) {
            listState.animateScrollToItem((currentQueueIndex - 1).coerceAtLeast(0))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Queue Count + Controls Header: Queue count, Shuffle, Repeat, Autoplay toggle, Clear Queue
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${strings.tabUpNext} • ${queue.size} ${strings.labelSongsUnit}",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.onBackdropVariant
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onToggleShuffle,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Shuffle,
                            contentDescription = strings.actionShuffle,
                            tint = if (shuffleEnabled) palette.onBackdrop else palette.onBackdropMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    val isRepeatActive = repeatMode != Player.REPEAT_MODE_OFF
                    val repeatIcon = if (repeatMode == Player.REPEAT_MODE_ONE) {
                        MaterialSymbolsRounded.RepeatOne
                    } else {
                        MaterialSymbolsRounded.Repeat
                    }
                    IconButton(
                        onClick = onCycleRepeatMode,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = repeatIcon,
                            contentDescription = "Cycle repeat mode",
                            tint = if (isRepeatActive) palette.onBackdrop else palette.onBackdropMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (autoplayEnabled) palette.chipSelectedContainer else palette.chipContainer)
                        .clickable(onClick = onToggleAutoplay)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Radio,
                        contentDescription = null,
                        tint = palette.onBackdrop,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (autoplayEnabled) strings.autoplayOn else strings.autoplayOff,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (autoplayEnabled) FontWeight.SemiBold else FontWeight.Medium,
                        color = palette.onBackdrop
                    )
                    if (isFetchingRadio) {
                        Spacer(modifier = Modifier.width(6.dp))
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.5.dp,
                            color = palette.onBackdrop
                        )
                    }
                }

                if (queue.size > 1) {
                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(50))
                            .background(palette.chipContainer)
                            .clickable(onClick = onClearQueue)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.ClearAll,
                            contentDescription = strings.actionClearQueue,
                            tint = palette.onBackdropVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.actionClearQueue,
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.onBackdrop
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = palette.divider)

        if (queueEntries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = strings.queueEmpty,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.onBackdropVariant
                )
            }
        } else {
            LazyColumn(
                state = listState,
                userScrollEnabled = draggedStableKey == null,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
            ) {
                itemsIndexed(
                    items = queueEntries,
                    key = { _, entry -> entry.stableKey }
                ) { index, entry ->
                    val item = entry.track
                    val isCurrent = index == currentQueueIndex
                    val isBeingDragged = draggedStableKey == entry.stableKey
                    val latestIndex by rememberUpdatedState(index)
                    val latestQueueLastIndex by rememberUpdatedState(queueEntries.lastIndex)
                    var swipeX by remember(entry.stableKey) { mutableFloatStateOf(0f) }

                    val reducedMotion = LocalReducedMotion.current
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isBeingDragged) palette.draggedRowBg else Color.Transparent,
                        shadowElevation = if (isBeingDragged) 8.dp else 0.dp,
                        tonalElevation = if (isBeingDragged) 4.dp else 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(
                                fadeInSpec = tween(if (reducedMotion) 0 else 160),
                                placementSpec = if (isBeingDragged) null else TrebleMotion.spatialFast(reducedMotion),
                                fadeOutSpec = tween(if (reducedMotion) 0 else 140)
                            )
                            .zIndex(if (isBeingDragged) 10f else 0f)
                            .graphicsLayer {
                                translationX = swipeX
                                translationY = if (isBeingDragged) dragVisualOffsetY else 0f
                                scaleX = if (isBeingDragged) 1.02f else 1f
                                scaleY = if (isBeingDragged) 1.02f else 1f
                            }
                            .pointerInput(entry.stableKey) {
                                detectHorizontalDragGestures(
                                    onDragStart = { swipeX = 0f },
                                    onDragCancel = { swipeX = 0f },
                                    onDragEnd = {
                                        if (abs(swipeX) > 130f) {
                                            onRemoveQueueItem(latestIndex)
                                        }
                                        swipeX = 0f
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        swipeX += dragAmount
                                    }
                                )
                            }
                            .clickable(enabled = !isBeingDragged) { onSelectQueueIndex(latestIndex) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                        // Drag handle (`=`) for smooth drag-to-reorder without fighting LazyColumn scroll
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .pointerInput(entry.stableKey) {
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            draggedStableKey = entry.stableKey
                                            dragVisualOffsetY = 0f
                                        },
                                        onDragCancel = {
                                            draggedStableKey = null
                                            dragVisualOffsetY = 0f
                                        },
                                        onDragEnd = {
                                            draggedStableKey = null
                                            dragVisualOffsetY = 0f
                                        },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            dragVisualOffsetY += dragAmount
                                            val threshold = rowHeightPx * 0.75f
                                            if (dragVisualOffsetY >= threshold && latestIndex < latestQueueLastIndex) {
                                                val from = latestIndex
                                                val to = (from + 1).coerceAtMost(latestQueueLastIndex)
                                                if (to != from) {
                                                    onMoveQueueItem(from, to)
                                                    dragVisualOffsetY -= rowHeightPx
                                                }
                                            } else if (dragVisualOffsetY <= -threshold && latestIndex > 0) {
                                                val from = latestIndex
                                                val to = (from - 1).coerceAtLeast(0)
                                                if (to != from) {
                                                    onMoveQueueItem(from, to)
                                                    dragVisualOffsetY += rowHeightPx
                                                }
                                            }
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.DragHandle,
                                contentDescription = "Drag to reorder",
                                tint = if (isBeingDragged) palette.onBackdrop else palette.onBackdropMuted,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            ArtworkImage(
                                videoId = item.videoId,
                                thumbnailUrl = item.thumbnailUrl,
                                contentDescription = item.title,
                                cornerRadius = 10.dp,
                                targetSizePx = 512,
                                modifier = Modifier.size(44.dp)
                            )
                            if (isCurrent) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .background(Color.Black.copy(alpha = 0.48f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AnimatedEqualizerBars(
                                        color = Color.White,
                                        barWidth = 3.dp,
                                        maxHeight = 16.dp
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            if (isCurrent) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.onBackdrop,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .basicMarquee(
                                            iterations = Int.MAX_VALUE,
                                            initialDelayMillis = 1200,
                                            repeatDelayMillis = 2000,
                                            velocity = 36.dp
                                        )
                                )
                            } else {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.onBackdrop,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = item.cleanArtist,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.onBackdropVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = { onRemoveQueueItem(latestIndex) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Close,
                                contentDescription = "Remove from queue",
                                tint = palette.onBackdropVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        }
                    }
                }
            }
        }
    }
}

// --- Tab 3: Lyrics Panel (Time-Synced LRC Auto-Scroll with 5s Manual Scroll Pause + Static Fallback) ---

@Composable
private fun LyricsProviderChipDropdown(
    activeProvider: LyricsProvider,
    isLoading: Boolean,
    palette: NowPlayingPalette,
    onSelectProvider: (LyricsProvider) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    fun providerLabel(p: LyricsProvider): String =
        if (p == LyricsProvider.AUTO) strings.labelProviderAuto else p.label
    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(50),
            color = if (liquidGlass) {
                LiquidGlassStyle.playerGlassControlFill(palette.isDarkBackdrop)
            } else {
                palette.chipContainer
            },
            contentColor = palette.onBackdrop,
            border = if (liquidGlass) {
                LiquidGlassStyle.rimBorder(isDark = palette.isDarkBackdrop, width = 1.dp)
            } else {
                BorderStroke(1.dp, palette.divider)
            },
            modifier = Modifier.height(34.dp)
        ) {
            Row(
                modifier = Modifier
                    .then(if (liquidGlass) Modifier.liquidGlassSheen(isDark = palette.isDarkBackdrop) else Modifier)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 1.8.dp,
                        color = palette.onBackdrop
                    )
                } else {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Lyrics,
                        contentDescription = null,
                        tint = palette.onBackdrop,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Text(
                    text = providerLabel(activeProvider),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.onBackdrop,
                    maxLines = 1,
                    softWrap = false
                )
                Icon(
                    imageVector = MaterialSymbolsRounded.KeyboardArrowDown,
                    contentDescription = strings.lyricsProviderTitle,
                    tint = palette.onBackdropVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = if (liquidGlass) LiquidGlassStyle.dialogFill(cs, isDark) else cs.surfaceContainerHigh,
            shape = MaterialTheme.shapes.large,
            border = if (liquidGlass) LiquidGlassStyle.rimBorder(isDark = isDark) else null
        ) {
            LyricsProvider.entries.forEach { provider ->
                val isSelected = provider == activeProvider
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = providerLabel(provider),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) cs.primary else cs.onSurface
                            )
                            Text(
                                text = provider.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Check,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else null,
                    onClick = {
                        expanded = false
                        onSelectProvider(provider)
                    }
                )
            }
        }
    }
}

@Composable
internal fun LyricsPanel(
    trackKey: String,
    lyrics: TrackLyrics?,
    isLoading: Boolean,
    currentPositionMs: Long,
    isPlaying: Boolean,
    activeProvider: LyricsProvider,
    palette: NowPlayingPalette,
    onSelectProvider: (LyricsProvider) -> Unit,
    onSeekTo: (Long) -> Unit
) {
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    val reducedMotion = LocalReducedMotion.current
    var chromeInteractionNonce by remember(trackKey) { mutableStateOf(0) }
    var isProviderBarDimmed by remember(trackKey) { mutableStateOf(false) }

    LaunchedEffect(trackKey, isPlaying, isLoading, chromeInteractionNonce, lyrics?.hasSyncedLyrics) {
        isProviderBarDimmed = false
        if (isPlaying && !isLoading && lyrics?.hasSyncedLyrics == true) {
            delay(3_000L)
            isProviderBarDimmed = true
        }
    }

    val providerBarAlpha by animateFloatAsState(
        targetValue = if (isProviderBarDimmed) 0.36f else 1.0f,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else if (isProviderBarDimmed) 420 else 160),
        label = "lyrics_provider_bar_dim"
    )

    val verticalEdgeFadeModifier = Modifier
        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            val fadePx = 38.dp.toPx().coerceAtMost(size.height * 0.14f)
            if (size.height > fadePx * 2f) {
                val edgeFrac = (fadePx / size.height).coerceIn(0.02f, 0.16f)
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        edgeFrac to Color.Black,
                        (1f - edgeFrac) to Color.Black,
                        1.0f to Color.Transparent
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
        }

    Column(modifier = Modifier.fillMaxSize()) {
        // Compact M3 Lyrics Header Bar with inline Lyrics Provider Switcher (auto-dims during playback)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = providerBarAlpha }
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            LyricsProviderChipDropdown(
                activeProvider = activeProvider,
                isLoading = isLoading,
                palette = palette,
                onSelectProvider = { chosen ->
                    chromeInteractionNonce++
                    onSelectProvider(chosen)
                }
            )

            lyrics?.source?.takeIf { it.isNotBlank() && !isLoading }?.let { src ->
                Text(
                    text = src,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.onBackdropMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 10.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when {
                isLoading && (lyrics == null || lyrics.isEmpty) -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = palette.onBackdrop)
                    }
                }

                lyrics == null || lyrics.isEmpty -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Lyrics,
                            contentDescription = null,
                            tint = palette.onBackdropVariant,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = if (activeProvider == LyricsProvider.AUTO) {
                                strings.noLyricsFound
                            } else {
                                "${strings.noLyricsFound} (${activeProvider.label})"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.onBackdrop,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LyricsProviderChipDropdown(
                                activeProvider = activeProvider,
                                isLoading = isLoading,
                                palette = palette,
                                onSelectProvider = onSelectProvider
                            )
                            if (activeProvider != LyricsProvider.AUTO) {
                                Surface(
                                    onClick = { onSelectProvider(LyricsProvider.AUTO) },
                                    shape = RoundedCornerShape(50),
                                    color = palette.chipSelectedContainer,
                                    contentColor = palette.onBackdrop,
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    ) {
                                        Text(
                                            text = strings.actionTryAuto,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.onBackdrop,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                lyrics.hasSyncedLyrics -> {
                    SyllableLyricsView(
                        trackKey = trackKey,
                        syncedLines = lyrics.syncedLines,
                        sourceLabel = lyrics.source,
                        currentPositionMs = currentPositionMs,
                        isPlaying = isPlaying,
                        onBackdrop = palette.onBackdrop,
                        onBackdropVariant = palette.onBackdropVariant,
                        onBackdropMuted = palette.onBackdropMuted,
                        isDarkBackdrop = palette.isDarkBackdrop,
                        chipSelectedContainer = palette.chipSelectedContainer,
                        useTextShadow = palette.useTextShadow,
                        onSeekTo = onSeekTo,
                        onUserInteraction = { chromeInteractionNonce++ },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                else -> {
                    val plainLyricShadow = remember(palette.useTextShadow) {
                        if (palette.useTextShadow) {
                            Shadow(
                                color = Color.Black.copy(alpha = 0.65f),
                                offset = Offset(0f, 1.5f),
                                blurRadius = 8f
                            )
                        } else {
                            null
                        }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(verticalEdgeFadeModifier),
                        contentPadding = PaddingValues(
                            start = 24.dp,
                            end = 24.dp,
                            top = 32.dp,
                            bottom = 44.dp
                        )
                    ) {
                        item(key = "plain_lyrics_body") {
                            Text(
                                text = lyrics.plainLyrics.orEmpty(),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    lineHeight = 25.sp,
                                    shadow = plainLyricShadow
                                ),
                                color = palette.onBackdrop.copy(alpha = 0.94f)
                            )
                        }
                        lyrics.source?.takeIf { it.isNotBlank() }?.let { src ->
                            item(key = "plain_lyrics_footer") {
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = src,
                                    style = MaterialTheme.typography.labelSmall.copy(shadow = plainLyricShadow),
                                    color = palette.onBackdropMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// --- Tab 4: Related Content Panel ---

@Composable
internal fun RelatedPanel(
    relatedContent: RelatedContent?,
    isLoading: Boolean,
    currentPlayingVideoId: String?,
    downloadProgressMap: Map<String, TrackDownloadProgress>,
    palette: NowPlayingPalette,
    onTrackClick: (Track, List<Track>) -> Unit,
    onAlbumOrPlaylistClick: (Playlist) -> Unit,
    onArtistClick: (ArtistItem) -> Unit,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit
) {
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    when {
        isLoading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = palette.onBackdrop)
            }
        }

        relatedContent == null || relatedContent.isEmpty -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = strings.searchNoResults,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.onBackdropVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        else -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                if (relatedContent.tracks.isNotEmpty()) {
                    item(key = "related_tracks_header") {
                        Text(
                            text = strings.tabSongs,
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.onBackdrop,
                            modifier = Modifier.padding(
                                start = 16.dp,
                                end = 16.dp,
                                top = 14.dp,
                                bottom = 6.dp
                            )
                        )
                    }
                    items(
                        items = relatedContent.tracks.take(12),
                        key = { "rel_track_${it.videoId}" }
                    ) { item ->
                        TrackListItem(
                            track = item,
                            isCurrentTrack = currentPlayingVideoId == item.videoId,
                            onTrackClick = { clicked ->
                                onTrackClick(clicked, relatedContent.tracks)
                            },
                            onToggleLike = onToggleLike,
                            onToggleDownload = onToggleDownload,
                            downloadProgress = downloadProgressMap[item.videoId]
                        )
                    }
                }

                if (relatedContent.albumsAndPlaylists.isNotEmpty()) {
                    item(key = "related_albums_playlists_section") {
                        Text(
                            text = "${strings.tabAlbums} & ${strings.tabPlaylists}",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.onBackdrop,
                            modifier = Modifier.padding(
                                start = 16.dp,
                                end = 16.dp,
                                top = 18.dp,
                                bottom = 10.dp
                            )
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(
                                items = relatedContent.albumsAndPlaylists,
                                key = { "rel_pl_${it.playlistId}" }
                            ) { pl ->
                                Column(
                                    modifier = Modifier
                                        .width(120.dp)
                                        .clickable { onAlbumOrPlaylistClick(pl) }
                                ) {
                                    ArtworkImage(
                                        videoId = null,
                                        thumbnailUrl = pl.thumbnailUrl,
                                        contentDescription = pl.title,
                                        cornerRadius = 14.dp,
                                        targetSizePx = 512,
                                        placeholderIcon = if (pl.isAlbum) {
                                            MaterialSymbolsRounded.Album
                                        } else {
                                            MaterialSymbolsRounded.QueueMusic
                                        },
                                        modifier = Modifier.size(120.dp)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = pl.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = palette.onBackdrop,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = pl.cleanArtistSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.onBackdropVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                if (relatedContent.artists.isNotEmpty()) {
                    item(key = "related_artists_section") {
                        Text(
                            text = strings.tabArtists,
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.onBackdrop,
                            modifier = Modifier.padding(
                                start = 16.dp,
                                end = 16.dp,
                                top = 18.dp,
                                bottom = 10.dp
                            )
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(
                                items = relatedContent.artists,
                                key = { "rel_artist_${it.artistId}" }
                            ) { artist ->
                                Column(
                                    modifier = Modifier
                                        .width(92.dp)
                                        .clickable { onArtistClick(artist) },
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    ArtworkImage(
                                        videoId = null,
                                        thumbnailUrl = artist.thumbnailUrl,
                                        contentDescription = artist.name,
                                        cornerRadius = 46.dp,
                                        targetSizePx = 512,
                                        placeholderIcon = MaterialSymbolsRounded.Person,
                                        modifier = Modifier.size(92.dp)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = artist.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = palette.onBackdrop,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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

// --- Sleep Timer Bottom Sheet ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SleepTimerBottomSheet(
    remainingMs: Long?,
    isEndOfTrackActive: Boolean,
    onDismiss: () -> Unit,
    onSelectMinutes: (Int) -> Unit,
    onSelectEndOfTrack: () -> Unit,
    onCancelTimer: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val presetMinutes = listOf(5, 15, 30, 45, 60)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = if (liquidGlass) LiquidGlassStyle.sheetFill(cs, isDark) else cs.surfaceContainerLow,
        contentColor = cs.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.menuSleepTimer,
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface
                )
                if (remainingMs != null || isEndOfTrackActive) {
                    val statusText = if (isEndOfTrackActive) {
                        strings.sleepTimerEndOfTrack
                    } else {
                        formatMillis(remainingMs ?: 0L)
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.primary
                    )
                }
            }

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.45f))

            presetMinutes.forEach { mins ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectMinutes(mins) }
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$mins min",
                        style = MaterialTheme.typography.bodyLarge,
                        color = cs.onSurface
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onSelectEndOfTrack)
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.sleepTimerEndOfTrack,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isEndOfTrackActive) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isEndOfTrackActive) cs.primary else cs.onSurface
                )
            }

            if (remainingMs != null || isEndOfTrackActive) {
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.45f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onCancelTimer)
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.sleepTimerOff,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.error
                    )
                }
            }
        }
    }
}

/**
 * Extracts a dark, OLED-friendly ambient color from [bitmap] for the top gradient
 * of the full-screen Now Playing screen, blending smoothly into pure black (#000000).
 */
internal fun extractAmbientColor(bitmap: Bitmap?): Color {
    if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) {
        return Color(0xFF1E1E1E)
    }
    return runCatching {
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0L

        val w = bitmap.width
        val h = bitmap.height
        val stepX = (w / 7).coerceAtLeast(1)
        val stepY = (h / 7).coerceAtLeast(1)

        var x = stepX
        while (x < w - stepX) {
            var y = stepY
            while (y < h - stepY) {
                val pixel = bitmap.getPixel(x, y)
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                val maxCh = max(r, max(g, b))
                val minCh = min(r, min(g, b))
                // Favor colorful mid-tone pixels over near-black or washed-out white
                if (maxCh in 30..240) {
                    val weight = if (maxCh - minCh > 25) 3L else 1L
                    rSum += r * weight
                    gSum += g * weight
                    bSum += b * weight
                    count += weight
                }
                y += stepY
            }
            x += stepX
        }

        if (count == 0L) return@runCatching Color(0xFF1E1E1E)

        // Clamp luminance to a subtle, dark-friendly OLED ambient shade (max ~42% brightness)
        val avgR = (rSum / count).toInt()
        val avgG = (gSum / count).toInt()
        val avgB = (bSum / count).toInt()
        val scale = 0.44f
        Color(
            red = (avgR * scale).toInt().coerceIn(18, 115),
            green = (avgG * scale).toInt().coerceIn(18, 115),
            blue = (avgB * scale).toInt().coerceIn(18, 115)
        )
    }.getOrDefault(Color(0xFF1E1E1E))
}

/**
 * Computes average perceptual luminance (0f = pure black, 1f = pure white) of [bitmap]
 * using a fast 8x8 pixel grid so bright album covers automatically receive deeper scrimming
 * and brightness scaling for effortless text and lyrics legibility.
 */
internal fun computeBitmapLuminance(bitmap: Bitmap?): Float {
    if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) return 0.25f
    return runCatching {
        val w = bitmap.width
        val h = bitmap.height
        val stepX = (w / 8).coerceAtLeast(1)
        val stepY = (h / 8).coerceAtLeast(1)
        var lumSum = 0.0
        var peakSum = 0.0
        var count = 0
        var x = stepX / 2
        while (x < w) {
            var y = stepY / 2
            while (y < h) {
                val px = bitmap.getPixel(x, y)
                val r = ((px shr 16) and 0xFF) / 255.0
                val g = ((px shr 8) and 0xFF) / 255.0
                val b = (px and 0xFF) / 255.0
                val lum = 0.2126 * r + 0.7152 * g + 0.0722 * b
                lumSum += lum
                if (lum > 0.65) peakSum += (lum - 0.65) * 0.5
                count++
                y += stepY
            }
            x += stepX
        }
        if (count == 0) return@runCatching 0.25f
        val avg = (lumSum / count) + (peakSum / count)
        avg.toFloat().coerceIn(0f, 1f)
    }.getOrDefault(0.25f)
}

internal fun formatMillis(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
