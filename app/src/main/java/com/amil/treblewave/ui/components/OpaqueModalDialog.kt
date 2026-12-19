package com.amil.treblewave.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.amil.treblewave.ui.theme.ApplyLiquidGlassWindowBlur
import com.amil.treblewave.ui.theme.LiquidGlassDialogOverlayEntry
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalLiquidGlassDialogOverlay
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.liquidGlassSheen

private val M3DialogScrimColor = Color(0x99000000)

/**
 * Unified modal pop-up dialog used across the app (`extraLarge` 28.dp shape, 24.dp padding,
 * `headlineSmall` title, and right-aligned action row).
 *
 * When rendered inside `YtmNavHost`, routes through [LocalLiquidGlassDialogOverlay] so every
 * pop-up dims seamlessly across the entire screen (including the status bar & display cutout)
 * and renders with live-refractive optical Liquid Glass matching the dropdown menus.
 */
@Composable
fun OpaqueModalDialog(
    title: String,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit
) {
    val host = LocalLiquidGlassDialogOverlay.current
    if (host != null) {
        val token = remember { Any() }
        SideEffect {
            host.show(
                LiquidGlassDialogOverlayEntry(
                    token = token,
                    minWidth = 280.dp,
                    maxWidth = 420.dp,
                    cornerRadius = 28.dp,
                    dismissOnClickOutside = true,
                    dismissOnBackPress = true,
                    onDismissRequest = onDismissRequest,
                    content = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp)
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            content()

                            Spacer(modifier = Modifier.height(24.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                verticalAlignment = Alignment.CenterVertically,
                                content = actions
                            )
                        }
                    }
                )
            )
        }
        DisposableEffect(host) {
            onDispose {
                host.dismiss(token)
            }
        }
        return
    }

    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val containerColor = if (liquidGlass) {
        LiquidGlassStyle.dialogFill(cs, isDark)
    } else {
        cs.surfaceContainerHigh
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ApplyLiquidGlassWindowBlur(
            enabled = liquidGlass,
            isDark = isDark,
            blurRadiusPx = 64,
            dimAmount = if (liquidGlass) (if (isDark) 0.56f else 0.40f) else 0.60f
        )

        val backdropInteraction = remember { MutableInteractionSource() }
        val cardInteraction = remember { MutableInteractionSource() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (liquidGlass) Color.Black.copy(alpha = if (isDark) 0.34f else 0.20f) else M3DialogScrimColor)
                .clickable(
                    interactionSource = backdropInteraction,
                    indication = null,
                    onClick = onDismissRequest
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(min = 280.dp, max = 420.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = cardInteraction,
                        indication = null,
                        onClick = {}
                    ),
                shape = MaterialTheme.shapes.extraLarge,
                color = containerColor,
                contentColor = cs.onSurface,
                tonalElevation = if (liquidGlass) 0.dp else 6.dp,
                shadowElevation = 12.dp,
                border = if (liquidGlass) LiquidGlassStyle.rimBorder(isDark = isDark) else null
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (liquidGlass) Modifier.liquidGlassSheen(isDark = isDark, strength = 0.85f) else Modifier)
                        .padding(24.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    content()

                    Spacer(modifier = Modifier.height(24.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        content = actions
                    )
                }
            }
        }
    }
}

@Composable
fun opaqueDialogTextFieldColors(): TextFieldColors {
    val cs = MaterialTheme.colorScheme
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = cs.onSurface,
        unfocusedTextColor = cs.onSurface,
        focusedBorderColor = cs.primary,
        unfocusedBorderColor = cs.outline,
        focusedLabelColor = cs.primary,
        unfocusedLabelColor = cs.onSurfaceVariant,
        cursorColor = cs.primary,
        focusedContainerColor = cs.surfaceContainerLowest,
        unfocusedContainerColor = cs.surfaceContainerLowest
    )
}
