package com.flowers.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.flowers.app.R
import com.flowers.app.ui.navigation.Screen
import com.flowers.app.ui.lia.LiaJadeBackdrop
import com.flowers.app.ui.lia.LiaJadeText
import com.flowers.app.ui.theme.CalmCoachColors

/**
 * Three-tab bottom navigation: Today, Plants, LIA.
 * Settings is accessed via the top-right ProfileButton on Today.
 */
sealed class BottomNavItem(
    val screen: Screen,
    @StringRes val titleRes: Int,
    val selectedIcon: ImageVector? = null,
    val unselectedIcon: ImageVector? = null,
    val isLia: Boolean = false
) {
    object Today : BottomNavItem(
        screen = Screen.Today,
        titleRes = R.string.nav_today,
        selectedIcon = Icons.Filled.CalendarToday,
        unselectedIcon = Icons.Outlined.CalendarToday
    )

    object Plants : BottomNavItem(
        screen = Screen.Plants,
        titleRes = R.string.nav_plants,
        selectedIcon = Icons.Filled.Eco,
        unselectedIcon = Icons.Outlined.Eco
    )

    object Lia : BottomNavItem(
        screen = Screen.LiaSpace,
        titleRes = R.string.nav_lia,
        isLia = true
    )
}

@Composable
fun BottomNavBar(
    navController: NavController,
    modifier: Modifier = Modifier
) {
    val items = listOf(
        BottomNavItem.Today,
        BottomNavItem.Plants,
        BottomNavItem.Lia
    )

    val navBackStackEntry = navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry.value?.destination?.route
    val jadeSpace = currentRoute == Screen.LiaSpace.route

    NavigationBar(
        modifier = modifier,
        containerColor = if (jadeSpace) LiaJadeBackdrop else calmCardSurfaceColor(),
        tonalElevation = if (jadeSpace) 0.dp else 2.dp
    ) {
        items.forEach { item ->
            val selected = currentRoute == item.screen.route ||
                (item.isLia && currentRoute?.startsWith("lia") == true)
            val title = stringResource(item.titleRes)
            NavigationBarItem(
                selected = selected,
                onClick = {
                    val targetRoute = item.screen.route
                    if (currentRoute != targetRoute) {
                        navController.navigate(targetRoute) {
                            popUpTo(Screen.Today.route) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                },
                icon = {
                    if (item.isLia) {
                        LiaAvatar(
                            state = if (selected) LiaPresenceState.Idle else LiaPresenceState.Idle,
                            size = 24.dp,
                            showHalo = selected
                        )
                    } else {
                        val icon = if (selected) item.selectedIcon else item.unselectedIcon
                        if (icon != null) {
                            Icon(
                                imageVector = icon,
                                contentDescription = title
                            )
                        }
                    }
                },
                label = {
                    Text(
                        text = title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = calmForestColor(),
                    selectedTextColor = if (jadeSpace) LiaJadeText else MaterialTheme.colorScheme.onSurface,
                    indicatorColor = if (jadeSpace) androidx.compose.ui.graphics.Color(0xFF274A3D) else calmSageContainerColor(),
                    unselectedIconColor = if (jadeSpace) LiaJadeText else MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = if (jadeSpace) LiaJadeText else MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}
