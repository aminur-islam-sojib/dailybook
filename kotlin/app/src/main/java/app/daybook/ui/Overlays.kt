package app.daybook.ui

import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// ─── Snackbar ──────────────────────────────────────────────────────────────

/**
 * One message at a time at the bottom of the screen, with an optional Undo.
 * Call Snackbar.show() from anywhere; SnackbarHost sits on top of every screen.
 */
object Snackbar {
    data class Snack(val id: Long, val message: String, val actionLabel: String?, val onAction: (() -> Unit)?)

    private var nextId = 1L
    val current = MutableStateFlow<Snack?>(null)

    fun show(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
        current.value = Snack(nextId++, message, actionLabel, onAction)
    }

    fun hide() {
        current.value = null
    }

    const val HIDE_AFTER_MS = 5000L
    /** With TalkBack on, reaching the Undo button takes longer. */
    const val HIDE_AFTER_MS_SCREEN_READER = 15000L
    /** Space left for the Home screen's bottom buttons. */
    val BOTTOM_OFFSET = 100.dp
}

@Composable
fun SnackbarHost() {
    val t = LocalTheme.current
    val snack by Snackbar.current.collectAsState()
    val view = LocalView.current
    val context = LocalContext.current
    LaunchedEffect(snack?.id) {
        val s = snack ?: return@LaunchedEffect
        // A view that appears with its text already set isn't reliably read out, so say it.
        @Suppress("DEPRECATION")
        view.announceForAccessibility(if (s.actionLabel != null) "${s.message}. ${s.actionLabel} available." else s.message)
        val am = context.getSystemService(AccessibilityManager::class.java)
        delay(if (am?.isTouchExplorationEnabled == true) Snackbar.HIDE_AFTER_MS_SCREEN_READER else Snackbar.HIDE_AFTER_MS)
        if (Snackbar.current.value?.id == s.id) Snackbar.hide()
    }
    Box(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 16.dp, end = 16.dp, bottom = Snackbar.BOTTOM_OFFSET),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = snack != null,
            enter = fadeIn(tween(160)) + slideInVertically(tween(160)) { it / 2 },
            exit = fadeOut(tween(120)) + slideOutVertically(tween(120)) { it / 2 },
        ) {
            val s = remember(snack?.id) { snack } ?: return@AnimatedVisibility
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(Radius.tile))
                    .background(t.c.ink)
                    .padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppText(s.message, Modifier.weight(1f).padding(vertical = 10.dp), TypeVariant.Label, t.c.onInk, maxLines = 2)
                if (s.actionLabel != null) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                // Hide first: the action may show a new message.
                                Snackbar.hide()
                                s.onAction?.invoke()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        androidx.compose.foundation.text.BasicText(
                            s.actionLabel,
                            style = t.type(TypeVariant.Label).copy(color = t.c.primary, fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
        }
    }
}

// ─── Bottom sheet ──────────────────────────────────────────────────────────

/**
 * A sheet that slides up from the bottom over a dimmed screen. It grows with
 * its content, rides above the phone keyboard, never goes under the status
 * bar, and scrolls only when it's taller than the space. Tap outside, press
 * Back or drag the handle down to close.
 */
@Composable
fun BottomSheet(visible: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val t = LocalTheme.current
    BackHandler(enabled = visible, onBack = onDismiss)
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(t.c.scrim)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            )
        }
        AnimatedVisibility(
            visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(250)) { it },
            exit = slideOutVertically(tween(200)) { it },
        ) {
            val drag = remember { Animatable(0f) }
            val scope = rememberCoroutineScope()
            val closeDistance = with(LocalDensity.current) { 120.dp.toPx() }
            Column(
                Modifier
                    .statusBarsPadding()
                    .offset { IntOffset(0, drag.value.roundToInt()) }
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = Radius.card, topEnd = Radius.card))
                    .background(t.c.bg)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
            ) {
                // The handle: drag it down to close.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .draggable(
                            rememberDraggableState { dy -> scope.launch { drag.snapTo((drag.value + dy).coerceAtLeast(0f)) } },
                            Orientation.Vertical,
                            onDragStopped = { velocity ->
                                if (drag.value > closeDistance || velocity > 2000f) onDismiss()
                                drag.animateTo(0f)
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(width = 32.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(t.c.textFaint))
                }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 12.dp), content = content)
            }
        }
    }
}

// ─── Swipe to delete ───────────────────────────────────────────────────────

/**
 * Swipe a row left past 80 dp to delete it (a red "Delete" shows behind).
 * TalkBack users get a "Delete" action instead.
 */
@Composable
fun SwipeToDelete(onDelete: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val t = LocalTheme.current
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val threshold = with(density) { 80.dp.toPx() }
    BoxWithConstraints(
        modifier.semantics { customActions = listOf(CustomAccessibilityAction("Delete") { onDelete(); true }) },
    ) {
        val width = constraints.maxWidth.toFloat()
        if (offset.value < 0f) {
            Row(Modifier.matchParentSize(), horizontalArrangement = Arrangement.End) {
                Column(
                    Modifier
                        .padding(start = 8.dp)
                        .width(96.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(Radius.tile))
                        .background(t.c.expense),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon("trash-can-outline", 22.dp, t.c.onPrimary)
                    Spacer(Modifier.height(2.dp))
                    androidx.compose.foundation.text.BasicText(
                        "Delete",
                        style = t.type(TypeVariant.Small).copy(color = t.c.onPrimary, fontWeight = FontWeight.Bold),
                    )
                }
            }
        }
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .pointerInput(onDelete) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (offset.value < -threshold) {
                                    offset.animateTo(-width, tween(150))
                                    onDelete()
                                    offset.snapTo(0f)
                                } else {
                                    offset.animateTo(0f)
                                }
                            }
                        },
                        onDragCancel = { scope.launch { offset.animateTo(0f) } },
                    ) { change, dx ->
                        change.consume()
                        // Friction like the React Native swipe: the row moves slower than the finger.
                        scope.launch { offset.snapTo((offset.value + dx / 1.5f).coerceIn(-width, 0f)) }
                    }
                },
        ) { content() }
    }
}
