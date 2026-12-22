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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.NavTab
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.TextSecondary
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
    val accent = AuraTheme.glass.palette.primary

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .shadow(
                    elevation = 20.dp,
                    shape = RoundedCornerShape(22.dp),
                    ambientColor = Color.Black.copy(alpha = 0.85f),
                    spotColor = Color.Black.copy(alpha = 0.65f),
                )
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xEB101013))
                .border(
                    border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.10f)),
                    shape = RoundedCornerShape(22.dp),
                )
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            navItems.forEach { item ->
                val isSelected = selectedTab == item.tab
                val tint by animateColorAsState(
                    targetValue = if (isSelected) accent else TextSecondary,
                    label = "navTint",
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (isSelected) 1.05f else 0.98f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "navScale",
                )
                val interactionSource = remember { MutableInteractionSource() }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("nav_${item.tab.name.lowercase()}")
                        .clip(RoundedCornerShape(16.dp))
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
                            tint = tint,
                            modifier = Modifier
                                .size(23.dp)
                                .scale(iconScale),
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                letterSpacing = 0.2.sp,
                            ),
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
    val accent = AuraTheme.glass.palette.primary

    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(84.dp)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(vertical = 14.dp, horizontal = 10.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xEB101013))
            .border(0.6.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(22.dp))
            .padding(vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        navItems.forEach { item ->
            val isSelected = selectedTab == item.tab
            val tint = if (isSelected) accent else TextTertiary
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .testTag("rail_${item.tab.name.lowercase()}")
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isSelected) accent.copy(alpha = 0.12f) else Color.Transparent)
                    .clickable { onSelectTab(item.tab) },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = item.tab.label,
                        tint = tint,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.tab.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = tint,
                    )
                }
            }
        }
    }
}
