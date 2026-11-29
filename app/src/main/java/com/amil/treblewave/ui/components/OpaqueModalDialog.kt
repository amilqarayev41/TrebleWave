package com.amil.treblewave.ui.components

import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.TrebleWaveColors

private val DialogScrimColor = Color(0xE0000000)

/**
 * High-contrast, 100% opaque dark modal dialog over an edge-to-edge dark scrim
 * so underlying screen text and buttons never bleed through.
 */
@Composable
fun OpaqueModalDialog(
    title: String,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit
) {
    val dialogContainerColor = TrebleWaveColors.Gray20
    val dialogBorderColor = TrebleWaveColors.Gray40

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.apply {
                addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                setDimAmount(0.80f)
            }
        }

        val backdropInteraction = remember { MutableInteractionSource() }
        val cardInteraction = remember { MutableInteractionSource() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DialogScrimColor)
                .clickable(
                    interactionSource = backdropInteraction,
                    indication = null,
                    onClick = onDismissRequest
                )
                .imePadding()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = cardInteraction,
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(20.dp),
                color = dialogContainerColor,
                contentColor = TrebleWaveColors.White,
                tonalElevation = 0.dp,
                shadowElevation = 24.dp,
                border = BorderStroke(1.dp, dialogBorderColor)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(dialogContainerColor)
                        .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 14.dp)
                ) {
                    Text(
                        text = title,
                        fontFamily = InterFontFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = TrebleWaveColors.White
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    content()

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                        content = actions
                    )
                }
            }
        }
    }
}

@Composable
fun opaqueDialogTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = TrebleWaveColors.Black,
    unfocusedContainerColor = TrebleWaveColors.Black,
    focusedTextColor = TrebleWaveColors.White,
    unfocusedTextColor = TrebleWaveColors.White,
    focusedBorderColor = TrebleWaveColors.White,
    unfocusedBorderColor = TrebleWaveColors.Gray40,
    focusedLabelColor = TrebleWaveColors.White,
    unfocusedLabelColor = TrebleWaveColors.Gray80,
    cursorColor = TrebleWaveColors.White
)
