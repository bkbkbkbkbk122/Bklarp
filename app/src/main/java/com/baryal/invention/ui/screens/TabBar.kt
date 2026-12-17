package com.baryal.invention.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass

private data class TabItem(val id: Int, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val tabItems = listOfNotNull(
    TabItem(0, "Home", Icons.Rounded.Home),
    TabItem(1, "Shield", Icons.Rounded.Shield),
    if (com.baryal.invention.BuildConfig.PLAY) null else TabItem(2, "TikTok", Icons.Rounded.MusicNote),
    TabItem(3, "Speed", Icons.Rounded.Speed),
    TabItem(4, "Tools", Icons.Rounded.Widgets),
)

/** Floating liquid-glass tab bar with a sliding bubble. */
@Composable
fun FloatingTabBar(selected: Int, onSelect: (Int) -> Unit) {
    val g = LocalGlass.current
    val shape = RoundedCornerShape(34.dp)
    Box(
        Modifier
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .fillMaxWidth()
            .height(68.dp)
            .shadow(24.dp, shape, ambientColor = Color.Black.copy(alpha = 0.4f), spotColor = Color.Black.copy(alpha = 0.4f))
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(g.barTop, g.barBottom)
                )
            )
            .border(1.dp, Brush.verticalGradient(listOf(g.strokeHi, g.strokeLo)), shape)
            .padding(6.dp)
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().fillMaxHeight()) {
            val itemW = maxWidth / tabItems.size
            val selIndex = tabItems.indexOfFirst { it.id == selected }.coerceAtLeast(0)
            val x by animateDpAsState(itemW * selIndex, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow), label = "bubble")
            Box(
                Modifier
                    .offset(x = x)
                    .width(itemW)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        Brush.verticalGradient(
                            if (g.flat) listOf(Color.White.copy(alpha = 0.13f), Color.White.copy(alpha = 0.07f))
                            else listOf(IOS.Blue.copy(alpha = if (g.dark) 0.38f else 0.20f), IOS.Purple.copy(alpha = if (g.dark) 0.22f else 0.12f))
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = if (g.flat) 0.10f else if (g.dark) 0.25f else 0.7f), RoundedCornerShape(28.dp))
            )
            Row(Modifier.fillMaxWidth().fillMaxHeight(), horizontalArrangement = Arrangement.SpaceEvenly) {
                tabItems.forEach { item ->
                    val i = item.id
                    val active = i == selected
                    val tint by animateColorAsState(if (active) (if (g.dark) Color.White else IOS.Blue) else g.subtext, label = "tint")
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(item.icon, item.label, tint = tint, modifier = Modifier.size(24.dp))
                        Text(item.label, color = tint, fontSize = 10.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
        }
    }
}
