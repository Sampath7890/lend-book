package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CurrencyOption
import com.example.domain.LoanCalculator
import com.example.domain.SpreadSummary
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.StatusActiveFg
import com.example.ui.theme.StatusDueSoonFg
import com.example.ui.theme.StatusOverdueBg
import com.example.ui.theme.StatusOverdueFg
import com.example.ui.theme.StatusSettledBg
import com.example.ui.theme.StatusSettledFg
import com.example.ui.theme.WarmGold
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

@Composable
fun SpreadSummaryChartCard(
    spread: SpreadSummary,
    currency: CurrencyOption,
    modifier: Modifier = Modifier,
) {
    val isProfit = spread.netInterestSpread >= 0.0
    val marginBg = if (isProfit) StatusSettledBg else StatusOverdueBg
    val marginFg = if (isProfit) StatusSettledFg else StatusOverdueFg
    val netSign = if (isProfit) "+" else ""
    val rateSign = if (spread.rateSpread >= 0.0) "+" else ""

    val lentTotal = spread.lentPrincipal + spread.lentInterest
    val borrowedTotal = spread.borrowedPrincipal + spread.borrowedInterest
    val maxTotal = max(max(lentTotal, borrowedTotal), 1.0)

    val maxInterestMetric = max(
        max(spread.lentInterest, spread.borrowedInterest),
        max(abs(spread.netInterestSpread), 1.0),
    )

    val profitMarginPercent = if (spread.lentInterest > 0.0) {
        (spread.netInterestSpread / spread.lentInterest) * 100.0
    } else {
        0.0
    }

    val lentPrincipalRatio by animateFloatAsState(
        targetValue = (spread.lentPrincipal / maxTotal).toFloat().coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "lent_principal_ratio",
    )
    val lentInterestRatio by animateFloatAsState(
        targetValue = (spread.lentInterest / maxTotal).toFloat().coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "lent_interest_ratio",
    )
    val borrowedPrincipalRatio by animateFloatAsState(
        targetValue = (spread.borrowedPrincipal / maxTotal).toFloat().coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "borrowed_principal_ratio",
    )
    val borrowedInterestRatio by animateFloatAsState(
        targetValue = (spread.borrowedInterest / maxTotal).toFloat().coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "borrowed_interest_ratio",
    )

    val earnedBarRatio by animateFloatAsState(
        targetValue = (spread.lentInterest / maxInterestMetric).toFloat().coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 580, easing = FastOutSlowInEasing),
        label = "earned_bar_ratio",
    )
    val paidBarRatio by animateFloatAsState(
        targetValue = (spread.borrowedInterest / maxInterestMetric).toFloat().coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 580, easing = FastOutSlowInEasing),
        label = "paid_bar_ratio",
    )
    val netBarRatio by animateFloatAsState(
        targetValue = (abs(spread.netInterestSpread) / maxInterestMetric).toFloat().coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 580, easing = FastOutSlowInEasing),
        label = "net_bar_ratio",
    )

    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    val summaryDescription = buildString {
        append("Lent vs Borrowed summary chart. ")
        append("Total lent including interest ${LoanCalculator.formatMoney(lentTotal, currency)} at average ${formatOneDecimal(spread.avgLentRate)} percent. ")
        append("Total borrowed including interest ${LoanCalculator.formatMoney(borrowedTotal, currency)} at average ${formatOneDecimal(spread.avgBorrowedRate)} percent. ")
        append("Net interest margin $netSign${LoanCalculator.formatMoney(spread.netInterestSpread, currency)} with rate spread $rateSign${formatOneDecimal(spread.rateSpread)} percent.")
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = summaryDescription }
            .testTag("interest_spread_card"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header + Net Margin Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Lent vs Borrowed Summary",
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Spread: ${formatOneDecimal(spread.avgLentRate)}% − ${formatOneDecimal(spread.avgBorrowedRate)}% ($rateSign${formatOneDecimal(spread.rateSpread)}%)",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = marginBg,
                    modifier = Modifier.testTag("spread_net_margin_badge"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (isProfit) {
                                Icons.AutoMirrored.Rounded.TrendingUp
                            } else {
                                Icons.AutoMirrored.Rounded.TrendingDown
                            },
                            contentDescription = null,
                            tint = marginFg,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "$netSign${LoanCalculator.formatMoney(spread.netInterestSpread, currency)}",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = marginFg,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }
            }

            // Section 1: Stacked horizontal bars comparing total Lent Out vs Borrowed
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StackedComparisonRow(
                    label = "Lent Out",
                    totalText = LoanCalculator.formatMoney(lentTotal, currency),
                    breakdownText = "${LoanCalculator.formatMoney(spread.lentPrincipal, currency)} principal + ${LoanCalculator.formatMoney(spread.lentInterest, currency)} interest",
                    principalRatio = lentPrincipalRatio,
                    interestRatio = lentInterestRatio,
                    principalColor = EmeraldPrimary,
                    interestColor = WarmGold,
                    trackColor = trackColor,
                )
                StackedComparisonRow(
                    label = "Borrowed",
                    totalText = LoanCalculator.formatMoney(borrowedTotal, currency),
                    breakdownText = "${LoanCalculator.formatMoney(spread.borrowedPrincipal, currency)} principal + ${LoanCalculator.formatMoney(spread.borrowedInterest, currency)} interest",
                    principalRatio = borrowedPrincipalRatio,
                    interestRatio = borrowedInterestRatio,
                    principalColor = StatusActiveFg,
                    interestColor = StatusDueSoonFg,
                    trackColor = trackColor,
                )

                // Compact legend
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LegendDot(color = EmeraldPrimary, label = "Lent")
                    LegendDot(color = WarmGold, label = "Earned Int.")
                    LegendDot(color = StatusActiveFg, label = "Borrowed")
                    LegendDot(color = StatusDueSoonFg, label = "Paid Int.")
                }
            }

            HorizontalDivider(color = gridColor.copy(alpha = 0.7f))

            // Section 2: Vertical Bar Chart illustrating Interest Spread & Net Profit Margin
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Interest Spread & Margin",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    if (spread.lentInterest > 0.0) {
                        Text(
                            text = "${formatOneDecimal(profitMarginPercent)}% margin",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = marginFg,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }

                // Value labels above each bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround,
                ) {
                    BarValueHeader(
                        value = LoanCalculator.formatMoney(spread.lentInterest, currency),
                        rate = "${formatOneDecimal(spread.avgLentRate)}%",
                        valueColor = EmeraldBright,
                        modifier = Modifier.weight(1f),
                    )
                    BarValueHeader(
                        value = LoanCalculator.formatMoney(spread.borrowedInterest, currency),
                        rate = "${formatOneDecimal(spread.avgBorrowedRate)}%",
                        valueColor = StatusDueSoonFg,
                        modifier = Modifier.weight(1f),
                    )
                    BarValueHeader(
                        value = "$netSign${LoanCalculator.formatMoney(spread.netInterestSpread, currency)}",
                        rate = "$rateSign${formatOneDecimal(spread.rateSpread)}%",
                        valueColor = marginFg,
                        modifier = Modifier.weight(1f),
                    )
                }

                // Rounded vertical bar graph with dashed horizontal gridlines
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .testTag("spread_chart_canvas"),
                ) {
                    val chartHeight = size.height
                    val chartWidth = size.width
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                    // Subtle horizontal gridlines (top, mid, baseline)
                    listOf(0.1f, 0.55f).forEach { fraction ->
                        val y = chartHeight * fraction
                        drawLine(
                            color = gridColor.copy(alpha = 0.6f),
                            start = Offset(0f, y),
                            end = Offset(chartWidth, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dashEffect,
                        )
                    }
                    // Baseline
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, chartHeight - 1.dp.toPx()),
                        end = Offset(chartWidth, chartHeight - 1.dp.toPx()),
                        strokeWidth = 1.5.dp.toPx(),
                    )

                    val bars = listOf(
                        earnedBarRatio to EmeraldBright,
                        paidBarRatio to StatusDueSoonFg,
                        netBarRatio to marginFg,
                    )
                    val slotWidth = chartWidth / bars.size
                    val barWidth = (slotWidth * 0.44f).coerceAtMost(48.dp.toPx())
                    val maxBarHeight = chartHeight - 10.dp.toPx()
                    val corner = CornerRadius(10.dp.toPx(), 10.dp.toPx())

                    bars.forEachIndexed { index, (ratio, color) ->
                        val barH = max(ratio * maxBarHeight, if (ratio > 0f) 6.dp.toPx() else 2.dp.toPx())
                        val left = index * slotWidth + (slotWidth - barWidth) / 2f
                        val top = chartHeight - barH - 1.dp.toPx()

                        // Background column track for quick visual scale
                        drawRoundRect(
                            color = trackColor.copy(alpha = 0.45f),
                            topLeft = Offset(left, 6.dp.toPx()),
                            size = Size(barWidth, maxBarHeight + 2.dp.toPx()),
                            cornerRadius = corner,
                        )

                        // Actual data bar
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(left, top),
                            size = Size(barWidth, barH),
                            cornerRadius = corner,
                        )
                    }
                }

                // Category labels beneath each bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround,
                ) {
                    BarCategoryLabel("Interest\nEarned", Modifier.weight(1f))
                    BarCategoryLabel("Interest\nPaid", Modifier.weight(1f))
                    BarCategoryLabel(if (isProfit) "Net Profit\nMargin" else "Net\nShortfall", Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun StackedComparisonRow(
    label: String,
    totalText: String,
    breakdownText: String,
    principalRatio: Float,
    interestRatio: Float,
    principalColor: Color,
    interestColor: Color,
    trackColor: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            Text(
                text = totalText,
                style = MaterialTheme.typography.labelLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(999.dp)),
        ) {
            val radius = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(color = trackColor, cornerRadius = radius)

            val principalWidth = size.width * principalRatio
            val interestWidth = size.width * interestRatio
            val totalWidth = (principalWidth + interestWidth).coerceAtMost(size.width)

            if (totalWidth > 0f) {
                // Draw combined outer rounded bar in interestColor, then overlay principalColor on left
                drawRoundRect(
                    color = interestColor,
                    topLeft = Offset.Zero,
                    size = Size(totalWidth, size.height),
                    cornerRadius = radius,
                )
                if (principalWidth > 0f) {
                    drawRoundRect(
                        color = principalColor,
                        topLeft = Offset.Zero,
                        size = Size(principalWidth.coerceAtMost(size.width), size.height),
                        cornerRadius = if (interestWidth < 4f) radius else CornerRadius(size.height / 2f, size.height / 2f),
                    )
                }
            }
        }

        Text(
            text = breakdownText,
            style = MaterialTheme.typography.labelSmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LegendDot(
    color: Color,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BarValueHeader(
    value: String,
    rate: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                color = valueColor,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Text(
            text = rate,
            style = MaterialTheme.typography.labelSmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp,
            ),
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun BarCategoryLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            lineHeight = 14.sp,
        ),
        textAlign = TextAlign.Center,
        modifier = modifier.padding(horizontal = 2.dp),
    )
}

private fun formatOneDecimal(value: Double): String {
    return String.format(Locale.US, "%.1f", value)
}
