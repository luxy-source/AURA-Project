package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.NavTab
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.GlassShadow
import com.example.ui.theme.LyvoraShapes
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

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

/**
 * Compact floating Black Liquid Glass bottom navigation capsule with active pill indicator,
 * subtle top specular sheen, hairline rim border, and spring micro-interactions.
 */
@Composable
fun FloatingGlassNavigationBar(
    selectedTab: NavTab,
    onSelectTab: (NavTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = AuraTheme.glass
    val borderBrush = Brush.verticalGradient(
        colors = listOf(glass.borderHighlight, glass.borderSubtle),
    )
    val specularBrush = Brush.verticalGradient(
        colors = listOf(glass.topSpecular.copy(alpha = glass.topSpecular.alpha * 1.15f), Color.Transparent),
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .height(62.dp)
                .shadow(
                    elevation = 24.dp,
                    shape = LyvoraShapes.navBar,
                    ambientColor = GlassShadow,
                    spotColor = GlassShadow,
                )
                .clip(LyvoraShapes.navBar)
                .background(glass.surfaceFillElevated)
                .background(specularBrush)
                .border(
                    border = BorderStroke(0.6.dp, borderBrush),
                    shape = LyvoraShapes.navBar,
                )
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            navItems.forEach { item ->
                val isSelected = selectedTab == item.tab
                val tint by animateColorAsState(
                    targetValue = if (isSelected) TextPrimary else TextMuted,
                    animationSpec = tween(180),
                    label = "navTint",
                )
                val pillBg by animateColorAsState(
                    targetValue = if (isSelected) Color.White.copy(alpha = 0.14f) else Color.Transparent,
                    animationSpec = tween(220),
                    label = "navPillBg",
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (isSelected) 1.06f else 0.96f,
                    animationSpec = spring(
                        dampingRatio = 0.72f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    label = "navScale",
                )
                val interactionSource = remember { MutableInteractionSource() }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("nav_${item.tab.name.lowercase()}")
                        .clip(CircleShape)
                        .background(pillBg)
                        .then(
                            if (isSelected) {
                                Modifier.border(0.5.dp, Color.White.copy(alpha = 0.12f), CircleShape)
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
                            tint = tint,
                            modifier = Modifier
                                .size(22.dp)
                                .scale(iconScale),
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                letterSpacing = 0.25.sp,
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

/**
 * Adaptive floating Black Liquid Glass navigation rail for expanded tablet/foldable screens.
 */
@Composable
fun GlassNavigationRail(
    selectedTab: NavTab,
    onSelectTab: (NavTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = AuraTheme.glass
    val borderBrush = Brush.verticalGradient(
        colors = listOf(glass.borderHighlight, glass.borderSubtle),
    )

    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(86.dp)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(vertical = 14.dp, horizontal = 10.dp)
            .clip(LyvoraShapes.navBar)
            .background(glass.surfaceFillElevated)
            .background(
                Brush.verticalGradient(
                    colors = listOf(glass.topSpecular, Color.Transparent),
                ),
            )
            .border(BorderStroke(0.6.dp, borderBrush), LyvoraShapes.navBar)
            .padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        navItems.forEach { item ->
            val isSelected = selectedTab == item.tab
            val tint by animateColorAsState(
                targetValue = if (isSelected) TextPrimary else TextMuted,
                animationSpec = tween(180),
                label = "railTint",
            )
            val pillBg by animateColorAsState(
                targetValue = if (isSelected) Color.White.copy(alpha = 0.14f) else Color.Transparent,
                animationSpec = tween(220),
                label = "railBg",
            )
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .testTag("rail_${item.tab.name.lowercase()}")
                    .clip(RoundedCornerShape(18.dp))
                    .background(pillBg)
                    .then(
                        if (isSelected) {
                            Modifier.border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                        } else {
                            Modifier
                        },
                    )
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
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = tint,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
