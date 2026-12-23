package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.LoanStatus
import com.example.ui.theme.AvatarPalettes
import com.example.ui.theme.StatusActiveBg
import com.example.ui.theme.StatusActiveFg
import com.example.ui.theme.StatusDueSoonBg
import com.example.ui.theme.StatusDueSoonFg
import com.example.ui.theme.StatusOverdueBg
import com.example.ui.theme.StatusOverdueFg
import com.example.ui.theme.StatusSettledBg
import com.example.ui.theme.StatusSettledFg
import kotlin.math.abs

@Composable
fun ContactAvatar(
    name: String,
    size: Dp = 48.dp,
    fontSize: TextUnit = 20.sp,
    modifier: Modifier = Modifier,
) {
    val paletteIndex = abs(name.trim().lowercase().hashCode()) % AvatarPalettes.size
    val (bg, fg) = AvatarPalettes[paletteIndex]
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            color = fg,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}

@Composable
fun LoanStatusBadge(
    status: LoanStatus,
    modifier: Modifier = Modifier,
) {
    val (bg, fg) = when (status) {
        LoanStatus.ACTIVE -> StatusActiveBg to StatusActiveFg
        LoanStatus.DUE_SOON -> StatusDueSoonBg to StatusDueSoonFg
        LoanStatus.OVERDUE -> StatusOverdueBg to StatusOverdueFg
        LoanStatus.SETTLED -> StatusSettledBg to StatusSettledFg
    }

    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(999.dp),
    ) {
        Text(
            text = status.label,
            color = fg,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}
