package app.daybook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant

/** A menu row and the screen it opens. */
private data class MenuItem(val icon: String, val label: String, val route: String)

private val ITEMS = listOf(
    MenuItem("cash-multiple", "Accounts", "accounts"),
    MenuItem("shape-outline", "Categories", "categories"),
    MenuItem("chart-box-outline", "Statistics", "stats"),
    MenuItem("account-cash-outline", "Lend & Borrow", "loans"),
    MenuItem("cog-outline", "Settings", "settings"),
    MenuItem("cloud-upload-outline", "Back up & restore", "backup"),
    MenuItem("tray-arrow-down", "Import CoinPie backup", "import"),
)

@Composable
fun MenuScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val t = LocalTheme.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(Modifier.fillMaxSize().background(t.c.bg)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = top + 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconButton("arrow-left", "Back", onBack)
            AppText("Menu", Modifier.semantics { heading() }, TypeVariant.Heading)
        }
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = bottom + 24.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface).padding(vertical = 4.dp),
            ) {
                ITEMS.forEach { item ->
                    val color = t.c.text
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clickable(role = Role.Button) { onOpen(item.route) }
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(item.icon, 24.dp, color)
                        AppText(item.label, Modifier.weight(1f), color = color)
                        Icon("chevron-right", 22.dp, t.c.textFaint)
                    }
                }
            }
        }
    }
}
