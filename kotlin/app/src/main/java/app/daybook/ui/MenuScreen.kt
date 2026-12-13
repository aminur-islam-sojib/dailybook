package app.daybook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import app.daybook.ui.theme.Space
import app.daybook.ui.theme.TypeVariant

private data class MenuEntry(val icon: String, val label: String, val phase: String? = null, val onClick: (() -> Unit)? = null)

/** Navigation menu. Unbuilt screens stay disabled with their target phase until ported. */
@Composable
fun MenuScreen(
    onBack: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenBackupCheck: () -> Unit,
) {
    val t = LocalTheme.current
    val items = listOf(
        MenuEntry("cash-multiple", "Accounts", phase = "Phase 5"),
        MenuEntry("shape-outline", "Categories", onClick = onOpenCategories),
        MenuEntry("chart-box-outline", "Statistics", onClick = onOpenStats),
        MenuEntry("account-cash-outline", "Lend & Borrow", phase = "Phase 4"),
        MenuEntry("cog-outline", "Settings", phase = "Phase 6"),
        MenuEntry("cloud-upload-outline", "Back up & restore", onClick = onOpenBackupCheck),
        MenuEntry("tray-arrow-down", "Import CoinPie backup", phase = "Phase 6"),
    )

    Column(
        Modifier
            .fillMaxSize()
            .background(t.c.bg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            IconButton("arrow-left", "Back", onBack)
            AppText("Menu", Modifier.semantics { heading() }, TypeVariant.Heading)
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = Space.xs),
            verticalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.card))
                    .background(t.c.surface)
                    .padding(vertical = Space.xs),
            ) {
                for (item in items) {
                    val enabled = item.onClick != null
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clickable(enabled = enabled, role = Role.Button) { item.onClick?.invoke() }
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(item.icon, 24.dp, if (enabled) t.c.text else t.c.textFaint)
                        AppText(
                            item.label,
                            Modifier.weight(1f),
                            color = if (enabled) t.c.text else t.c.textFaint,
                        )
                        if (enabled) {
                            Icon("chevron-right", 22.dp, t.c.textFaint)
                        } else {
                            AppText(item.phase ?: "Coming soon", variant = TypeVariant.Small, color = t.c.textFaint)
                        }
                    }
                }
            }
        }
    }
}
