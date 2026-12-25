package app.aaru.feature.lists

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import java.util.UUID
import kotlinx.coroutines.delay

/**
 * Dragging a row of [list], where each row is keyed by its title's id and nothing else is in the list. The rows
 * make way as it passes. What is dropped stays where it landed until the list itself says so.
 */
internal class Reorder(private val list: LazyListState) {
    private var top by mutableFloatStateOf(0f)

    /** The rows as the finger has them. Null when nothing is dragged, and the list's own order holds. */
    var rows by mutableStateOf<List<Member>?>(null)
        private set
    var dragged by mutableStateOf<UUID?>(null)
        private set

    private fun row(id: UUID?): LazyListItemInfo? = list.layoutInfo.visibleItemsInfo.find { it.key == id?.toString() }

    /** How far the dragged row is drawn from where the list has it. */
    fun shift(): Float = row(dragged)?.let { top - it.offset } ?: 0f

    fun start(member: Member, members: List<Member>) {
        val row = row(member.id) ?: return
        top = row.offset.toFloat()
        rows = members
        dragged = member.id
    }

    fun drag(by: Float) {
        top += by
        settle()
    }

    /** Puts the dragged row where its middle is. */
    private fun settle() {
        val order = rows.orEmpty()
        val from = order.indexOfFirst { it.id == dragged }
        val to = under()
        if (from < 0 || to == from || to !in order.indices) return
        // The list holds on to the row it shows first. If that one moves, it would scroll along with it.
        if (minOf(from, to) <= list.firstVisibleItemIndex) {
            list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        }
        rows = order.toMutableList().apply { add(to, removeAt(from)) }
    }

    /** Which row the middle of the dragged one is over, or -1. */
    private fun under(): Int {
        val middle = top + (row(dragged)?.size ?: 0) / 2
        return list.layoutInfo.visibleItemsInfo.find { middle >= it.offset && middle < it.offset + it.size }?.index
            ?: -1
    }

    /** Scrolls while the row is held over the top or the bottom, faster the further past it. */
    suspend fun follow() {
        while (true) {
            withFrameNanos { }
            val row = row(dragged) ?: continue
            val past = when {
                top < list.layoutInfo.viewportStartOffset -> top - list.layoutInfo.viewportStartOffset
                else -> (top + row.size - list.layoutInfo.viewportEndOffset).coerceAtLeast(0f)
            }
            if (past != 0f && list.scrollBy(past * SPEED) != 0f) settle()
        }
    }

    /** What was dragged, and the title it now stands before. Null when it is where it was. */
    fun drop(members: List<Member>): Pair<Member, UUID?>? {
        val order = rows.orEmpty()
        val at = order.indexOfFirst { it.id == dragged }
        dragged = null
        if (at < 0 || order.map { it.id } == members.map { it.id }) {
            rows = null
            return null
        }
        return order[at] to order.getOrNull(at + 1)?.id
    }

    fun forget() {
        if (dragged == null) rows = null
    }

    private companion object {
        const val SPEED = 0.15f
    }
}

@Composable
internal fun rememberReorder(list: LazyListState, members: List<Member>): Reorder {
    val reorder = remember(list) { Reorder(list) }
    LaunchedEffect(members) { reorder.forget() }
    LaunchedEffect(reorder.dragged) {
        if (reorder.dragged != null) {
            reorder.follow()
        } else {
            // A move that was refused at once leaves the list as it was, which says nothing new.
            delay(LONGEST_WAIT)
            reorder.forget()
        }
    }
    return reorder
}

/** The row that is dragged is over the others, and they make way for it. [row] is where it is in the list. */
internal fun Modifier.reordered(member: Member, reorder: Reorder, row: LazyItemScope): Modifier =
    if (reorder.dragged == member.id) {
        zIndex(1f).graphicsLayer { translationY = reorder.shift() }
    } else {
        with(row) { animateItem() }
    }

/** What a finger takes the row by. */
@Composable
internal fun Modifier.dragsRow(
    member: Member,
    members: List<Member>,
    reorder: Reorder,
    onMove: (Member, UUID?) -> Unit
): Modifier {
    val haptics = LocalHapticFeedback.current
    val now by rememberUpdatedState(members)
    val move by rememberUpdatedState(onMove)
    val held by rememberUpdatedState(member)
    val drop = { reorder.drop(now)?.let { (moved, before) -> move(moved, before) } }
    return pointerInput(member.id, reorder) {
        detectDragGestures(
            onDragStart = {
                haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                reorder.start(held, now)
            },
            onDragEnd = { drop() },
            onDragCancel = { drop() }
        ) { change, amount ->
            change.consume()
            reorder.drag(amount.y)
        }
    }
}

private const val LONGEST_WAIT = 1_000L
