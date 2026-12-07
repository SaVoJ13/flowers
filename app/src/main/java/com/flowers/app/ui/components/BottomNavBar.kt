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
        screen = Screen.Lia,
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

    NavigationBar(
        modifier = modifier,
        containerColor = calmCardSurfaceColor(),
        tonalElevation = 2.dp
    ) {
        items.forEach { item ->
            val selected = currentRoute == item.screen.route ||
                (item.isLia && currentRoute?.startsWith("lia") == true)
            val title = stringResource(item.titleRes)
            NavigationBarItem(
                selected = selected,
                onClick = {
                    val targetRoute = if (item.isLia) Screen.Lia.createRoute() else item.screen.route
                    if (!selected) {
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
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                    indicatorColor = calmSageContainerColor(),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}
