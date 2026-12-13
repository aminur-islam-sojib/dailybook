package app.daybook.ui

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.Space
import app.daybook.ui.theme.TypeVariant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

data class SnackMessage(
    val id: Long,
    val message: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
)

/** Global one-at-a-time snackbar controller (port of src/components/Snackbar.tsx). */
object SnackbarBus {
    private val nextId = AtomicLong(1)
    private val _current = MutableStateFlow<SnackMessage?>(null)
    val current: StateFlow<SnackMessage?> = _current.asStateFlow()

    fun show(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
        _current.value = SnackMessage(nextId.getAndIncrement(), message, actionLabel, onAction)
    }

    fun hide() {
        _current.value = null
    }
}

private const val HIDE_AFTER_MS = 5_000L
private const val HIDE_AFTER_MS_ACCESSIBILITY = 15_000L

@Composable
fun SnackbarHost(bottomOffset: Dp = 16.dp) {
    val t = LocalTheme.current
    val snack by SnackbarBus.current.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(snack?.id) {
        val item = snack ?: return@LaunchedEffect
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val timeout = if (am?.isTouchExplorationEnabled == true) HIDE_AFTER_MS_ACCESSIBILITY else HIDE_AFTER_MS
        delay(timeout)
        if (SnackbarBus.current.value?.id == item.id) SnackbarBus.hide()
    }

    Box(
        Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(horizontal = Space.lg, vertical = bottomOffset),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = snack != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
        ) {
            val item = snack ?: return@AnimatedVisibility
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(Radius.tile))
                    .background(t.c.ink)
                    .padding(start = Space.lg, end = Space.sm, top = Space.xs, bottom = Space.xs)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                AppText(
                    text = item.message,
                    modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                    variant = TypeVariant.Label,
                    color = t.c.onInk,
                    maxLines = 2,
                )
                if (item.actionLabel != null) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(Radius.tile))
                            .clickable(role = Role.Button) {
                                SnackbarBus.hide()
                                item.onAction?.invoke()
                            }
                            .padding(horizontal = Space.md, vertical = 10.dp),
                    ) {
                        BasicText(
                            text = item.actionLabel,
                            style = t.type(TypeVariant.Label).copy(color = t.c.primary, fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
        }
    }
}
