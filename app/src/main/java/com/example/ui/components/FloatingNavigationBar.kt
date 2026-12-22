package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.NavTab
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextTertiary

private data class NavTabMeta(
    val tab: NavTab,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val navItems = listOf(
    NavTabMeta(NavTab.HOME, Icons.Rounded.Home, Icons.Outlined.Home),
    NavTabMeta(NavTab.SEARCH, Icons.Rounded.Search, Icons.Outlined.Search),
    NavTabMeta(NavTab.LIBRARY, Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
    NavTabMeta(NavTab.SETTINGS, Icons.Rounded.Settings, Icons.Outlined.Settings),
)

@Composable
fun FloatingGlassNavigationBar(
    selectedTab: NavTab,
    onSelectTab: (NavTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = AuraTheme.glass

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .shadow(
                    elevation = 24.dp,
                    shape = RoundedCornerShape(32.dp),
                    ambientColor = Color.Black.copy(alpha = 0.7f),
                    spotColor = glass.palette.primary.copy(alpha = 0.25f),
                )
                .clip(RoundedCornerShape(32.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xD8151822),
                            Color(0xEB0D0F16),
                        ),
                    ),
                )
                .border(
                    border = BorderStroke(
                        0.9.dp,
                        Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.26f),
                                Color.White.copy(alpha = 0.08f),
                                glass.palette.primary.copy(alpha = 0.24f),
                            ),
                        ),
                    ),
                    shape = RoundedCornerShape(32.dp),
                )
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            navItems.forEach { item ->
                val isSelected = selectedTab == item.tab
                val tint by animateColorAsState(
                    targetValue = if (isSelected) TextPrimary else TextTertiary,
                    label = "navTint",
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (isSelected) 1.08f else 0.96f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "navScale",
                )
                val interactionSource = remember { MutableInteractionSource() }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("nav_${item.tab.name.lowercase()}")
                        .clip(RoundedCornerShape(26.dp))
                        .background(
                            if (isSelected) {
                                Brush.linearGradient(
                                    listOf(
                                        glass.palette.primary.copy(alpha = 0.34f),
                                        glass.palette.secondary.copy(alpha = 0.22f),
                                    ),
                                )
                            } else {
                                Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                            },
                        )
                        .then(
                            if (isSelected) {
                                Modifier.border(
                                    0.7.dp,
                                    Color.White.copy(alpha = 0.20f),
                                    RoundedCornerShape(26.dp),
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { onSelectTab(item.tab) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                            contentDescription = item.tab.label,
                            tint = if (isSelected) glass.palette.tertiary else tint,
                            modifier = Modifier
                                .size(22.dp)
                                .scale(iconScale),
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = tint,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GlassNavigationRail(
    selectedTab: NavTab,
    onSelectTab: (NavTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = AuraTheme.glass

    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(84.dp)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(vertical = 16.dp, horizontal = 10.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xD812141E))
            .border(0.9.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(28.dp))
            .padding(vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        navItems.forEach { item ->
            val isSelected = selectedTab == item.tab
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .testTag("rail_${item.tab.name.lowercase()}")
                    .clip(CircleShape)
                    .background(
                        if (isSelected) glass.palette.primary.copy(alpha = 0.30f) else Color.Transparent,
                    )
                    .clickable { onSelectTab(item.tab) },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = item.tab.label,
                        tint = if (isSelected) glass.palette.tertiary else TextTertiary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = item.tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) TextPrimary else TextTertiary,
                    )
                }
            }
        }
    }
}
