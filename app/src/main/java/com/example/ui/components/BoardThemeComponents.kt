package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.game.engine.BoardSize
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BrassBorder
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.MidnightObsidian
import com.example.ui.theme.ObsidianBevelHighlight
import com.example.ui.theme.RoyalIndigo
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateSurface

/**
 * Beveled obsidian card with subtle top-edge highlight and brass/emerald border
 * used consistently across Play Launcher, Online, Bluetooth, and Profile screens.
 */
@Composable
fun ObsidianBoardCard(
    modifier: Modifier = Modifier,
    accent: Color = BrassBorder,
    elevated: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    val topColor = if (elevated) SlateElevated else SlateSurface
    val bottomColor = RoyalIndigo
    Box(
        modifier = modifier
            .shadow(if (elevated) 10.dp else 4.dp, shape)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(topColor.copy(alpha = 0.96f), bottomColor)
                )
            )
            .border(
                width = if (elevated) 1.5.dp else 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        accent.copy(alpha = if (elevated) 0.72f else 0.45f),
                        ObsidianBevelHighlight.copy(alpha = 0.35f)
                    )
                ),
                shape = shape
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

/**
 * Consistent uppercase pill badge styled with obsidian backing and brass/emerald trim.
 */
@Composable
fun GameStatusBadge(
    text: String,
    accent: Color = EmeraldMint,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (accent == EmeraldMint) EmeraldDeep.copy(alpha = 0.85f) else MidnightObsidian.copy(alpha = 0.76f),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier.border(
            width = 1.dp,
            color = accent.copy(alpha = 0.55f),
            shape = RoundedCornerShape(8.dp)
        )
    ) {
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

/**
 * Non-clipping wrapping board-size selector for levels 50, 100, 150, 200, 250, 300.
 * Uses FlowRow so chips wrap cleanly onto 2 balanced rows on narrow phones and 1 row on tablets.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoardSizeSelector(
    selectedSize: BoardSize,
    onSelect: (BoardSize) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "board_size"
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = 3
    ) {
        BoardSize.entries.forEach { size ->
            val selected = selectedSize == size
            val shape = RoundedCornerShape(12.dp)
            Box(
                modifier = Modifier
                    .weight(1f, fill = true)
                    .heightIn(min = 48.dp)
                    .clip(shape)
                    .background(
                        if (selected) {
                            Brush.verticalGradient(listOf(EmeraldDeep, SlateElevated))
                        } else {
                            Brush.verticalGradient(listOf(MidnightObsidian.copy(alpha = 0.78f), RoyalIndigo))
                        }
                    )
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) AmberGold else ObsidianBevelHighlight.copy(alpha = 0.7f),
                        shape = shape
                    )
                    .clickable { onSelect(size) }
                    .padding(horizontal = 6.dp, vertical = 8.dp)
                    .testTag("${testTagPrefix}_${size.totalTiles}"),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${size.totalTiles}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (selected) AmberGold else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = when (size) {
                            BoardSize.EASY_50 -> "Quick"
                            BoardSize.CLASSIC_100 -> "Classic"
                            BoardSize.GRAND_150 -> "Grand"
                            BoardSize.TITAN_200 -> "Titan"
                            BoardSize.MYTHIC_250 -> "Mythic"
                            BoardSize.LEGEND_300 -> "Legend"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) EmeraldMint else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
