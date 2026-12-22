package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight

/**
 * The app held sideways (tablets; later the desktop): the portrait
 * screens rearranged for the width. The main screen has its tabs in a
 * rail down the left side instead of a bar at the bottom; a board shown
 * has the portrait parts turned: the board on the left, the symbols line
 * and its panel on the right, the bars across the full width.
 */
@Composable
fun LandscapeScreen(state: AnalysisState, modifier: Modifier = Modifier) {
    state.revision
    if (state.boardShown) {
        PortraitScreen(state, modifier, landscape = true)
        return
    }
    Row(modifier.fillMaxSize()) {
        HomeRail(state, ongoingTitle(state).second)
        HomeContent(state, Modifier.weight(1f).fillMaxHeight(), titleBar = false)
    }
    ScreenDialogs(state)
}

/** The portrait bottom tabs as a rail: same icons, badge and highlight. */
@Composable
private fun HomeRail(state: AnalysisState, myTurn: Int) {
    NavigationRail(
        modifier = Modifier.fillMaxHeight(),
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        // The activity already keeps the app clear of the system's bars.
        windowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        HomeTab.entries.forEach { tab ->
            NavigationRailItem(
                selected = state.homeTab == tab,
                onClick = { if (state.homeTab != tab) state.showTab(tab) },
                icon = { HomeTabIcon(tab, myTurn) },
                label = { Text(tab.name, fontWeight = if (state.homeTab == tab) FontWeight.Bold else null) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                    indicatorColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                ),
            )
        }
    }
}
