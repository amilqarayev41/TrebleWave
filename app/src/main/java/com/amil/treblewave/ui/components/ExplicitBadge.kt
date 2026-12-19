package com.amil.treblewave.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ExplicitBadge(
    modifier: Modifier = Modifier,
    size: Dp = 14.dp,
    containerColor: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified
) {
    val cs = MaterialTheme.colorScheme
    val resolvedContainer = if (containerColor != Color.Unspecified) {
        containerColor
    } else {
        cs.onSurfaceVariant.copy(alpha = 0.62f)
    }
    val resolvedContent = if (contentColor != Color.Unspecified) {
        contentColor
    } else {
        cs.surface
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(3.dp))
            .background(resolvedContainer),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "E",
            style = TextStyle(
                fontSize = 9.sp,
                lineHeight = 9.sp,
                fontWeight = FontWeight.Bold,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both
                )
            ),
            color = resolvedContent,
            maxLines = 1,
            softWrap = false
        )
    }
}
