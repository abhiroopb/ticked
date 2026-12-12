package app.ticked.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ticked.AppViewModel
import app.ticked.Screen
import app.ticked.data.Checklist
import app.ticked.data.Item
import app.ticked.data.ListStyle
import app.ticked.data.Run
import app.ticked.data.progressOf
import app.ticked.logic.RunView
import kotlinx.coroutines.delay

/** Colours for one run screen: the list's own look, or black and signal yellow for the emergency list. */
private data class RunLook(
    val bg: Color,
    val fg: Color,
    val dim: Color,
    val accent: Color,
    val tickFill: Color,
    val tickOutline: Color,
    val track: Color,
    val headerBg: Color,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RunScreen(list: Checklist, run: Run?, vm: AppViewModel) {
    if (run == null) {
        LaunchedEffect(Unit) { vm.back() }
        return
    }
    val emergency = list.style == ListStyle.EMERGENCY
    val scheme = MaterialTheme.colorScheme
    val hue = listColor(list.color)
    val look = if (emergency) {
        RunLook(Color.Black, Color.White, Color(0xFFBDBDBD), Signal, Signal, Color.White, Color(0xFF333333), Color.Black)
    } else {
        RunLook(scheme.background, scheme.onBackground, scheme.onSurfaceVariant, hue, Lime, scheme.outline, scheme.surfaceContainerHighest, scheme.background)
    }
    val haptics = rememberHaptics()
    val p = progressOf(list, run)
    var menu by remember { mutableStateOf(false) }
    var confirmFinish by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var dismissed by remember { mutableStateOf(false) }
    var celebrate by remember { mutableStateOf(false) }

    // Ticked items sink to the bottom of their group a moment after the tick, so the row under a thumb never jumps.
    // With TalkBack on, rows stay put: moving the focused row would skip the rows below it.
    val context = LocalContext.current
    val talkback = remember { context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true }
    var settled by remember { mutableStateOf(run.checked) }
    // With TalkBack on, a row ticked on this visit stays on screen, so "Hide completed" never takes away the focused row;
    // ticks only leave the settled set (an untick or Untick everything). Rows ticked before the visit stay hidden.
    LaunchedEffect(run.checked) { delay(650); settled = if (talkback) settled intersect run.checked else run.checked }
    // "Hide completed" is remembered per list. Rows leave on the same beat as they would have sunk.
    val hide = list.hideCompleted
    val hidden = RunView.hiddenCount(list, settled)

    LaunchedEffect(p.complete) {
        if (p.complete) {
            delay(220)
            haptics.celebrate()
            celebrate = true
        } else {
            celebrate = false
            dismissed = false
        }
    }

    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    fun toggle(item: Item, sectionItems: List<Item>) {
        val nowChecked = item.id !in run.checked
        if (!nowChecked) haptics.untick()
        else {
            val sectionDone = sectionItems.all { it.id == item.id || it.id in run.checked }
            val allDone = p.done + 1 >= p.total
            if (sectionDone && !allDone && sectionItems.size > 1) haptics.sectionDone() else haptics.tick()
        }
        vm.toggle(list.id, item.id)
    }

    var barHeight by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    // Where the big progress bar ends inside the head. Once it scrolls under the pinned bar, the pinned bar takes over:
    // it shows the title, the count and a thin progress bar, so where the run stands is never more than a glance away.
    var progressEnd by remember { mutableIntStateOf(Int.MAX_VALUE) }
    val collapsed by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > progressEnd } }
    val title = if (emergency) "Evacuate" else run.name.ifBlank { list.name }
    // The thin bar's strip is always there and only fades, so the list never jumps when the bar takes over.
    val pinnedAlpha by animateFloatAsState(if (collapsed) 1f else 0f, tween(160), label = "pinned")
    val chip = hide && hidden > 0

    Column(Modifier.fillMaxSize().background(look.bg)) {
        // The pinned bar: back, the run at a glance once scrolled, and the menu, always one tap away.
        // Group headers stick just under it, and it sits below the status bar so nothing slides under the clock.
        Surface(color = look.bg, contentColor = look.fg, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to lists", tint = look.fg) }
                    Box(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        androidx.compose.animation.AnimatedVisibility(collapsed, enter = fadeIn(tween(160)), exit = fadeOut(tween(120))) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    title,
                                    // A step smaller while the hidden chip shares the row, so a long name keeps a few words.
                                    style = if (chip) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                                    color = look.fg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "${p.done}/${p.total}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = look.dim,
                                    maxLines = 1,
                                    modifier = Modifier.semantics { contentDescription = "${p.done} of ${p.total} ${if (emergency) "done" else "ticked"}" },
                                )
                            }
                        }
                    }
                    if (chip) {
                        AnimatedVisibility(collapsed, enter = fadeIn(tween(160)), exit = fadeOut(tween(120))) {
                            HiddenChip(hidden, look, onShow = { vm.setHideCompleted(list.id, false) })
                        }
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More", tint = look.fg) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text(if (hide) "Show completed" else "Hide completed") },
                                leadingIcon = { Icon(if (hide) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, null) },
                                onClick = { menu = false; vm.setHideCompleted(list.id, !hide) },
                            )
                            DropdownMenuItem(text = { Text("Untick everything") }, onClick = { menu = false; vm.uncheckAll(list.id) })
                            DropdownMenuItem(text = { Text("Edit this list") }, onClick = { menu = false; vm.open(Screen.Edit(list.id)) })
                            DropdownMenuItem(text = { Text("Stop without saving") }, onClick = { menu = false; confirmDiscard = true })
                        }
                    }
                }
                ProgressBar(
                    p.fraction,
                    if (p.complete) look.tickFill else look.accent,
                    look.track,
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 8.dp).graphicsLayer { alpha = pinnedAlpha },
                    height = if (emergency) 8.dp else 6.dp,
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(bottom = with(LocalDensity.current) { barHeight.toDp() } + 24.dp),
            ) {
                item(key = "head") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                        if (emergency) {
                            Text("Evacuate", style = MaterialTheme.typography.displayMedium, color = look.fg)
                            Text(list.name, style = MaterialTheme.typography.titleLarge, color = look.dim)
                        } else {
                            Text(
                                run.name.ifBlank { list.name },
                                style = MaterialTheme.typography.displaySmall,
                                color = look.fg,
                            )
                            val sub = listOfNotNull(if (run.name.isNotBlank()) list.name else null, run.date?.let { longDate(it) })
                            if (sub.isNotEmpty()) Text(sub.joinToString(" · "), style = MaterialTheme.typography.titleMedium, color = look.dim)
                        }
                        Spacer(Modifier.height(18.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            CountText(p.done, look.fg)
                            Text(
                                " of ${p.total} ${if (emergency) "done" else "ticked"}",
                                style = MaterialTheme.typography.titleLarge,
                                color = look.dim,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        ProgressBar(
                            p.fraction,
                            if (p.complete) look.tickFill else look.accent,
                            look.track,
                            // positionInParent is the y inside the head item only while the head Column has no top padding.
                            Modifier.fillMaxWidth().onPlaced { progressEnd = (it.positionInParent().y + it.size.height).toInt() },
                            height = if (emergency) 18.dp else 14.dp,
                        )
                        Spacer(Modifier.height(12.dp))
                        if (hide && p.total > 0) {
                            HiddenBar(hidden, look, big = emergency, onShow = { vm.setHideCompleted(list.id, false) })
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                }
                var number = 0
                list.sections.forEach { section ->
                    val ids = section.items.map { it.id }
                    val doneHere = ids.count { it in run.checked }
                    val ordered = RunView.rows(section.items, settled, hideCompleted = hide, keepOrder = emergency || talkback)
                    val showHeader = section.title.isNotBlank() || list.sections.size > 1
                    // A group whose rows are all hidden drops its header too; the bar above counts what is hidden.
                    if (showHeader && ordered.isNotEmpty()) {
                        stickyHeader(key = "s:" + section.id) {
                            SectionHeader(section.title.ifBlank { "Other" }, doneHere, ids.size, look, emergency)
                        }
                    }
                    val numbers = section.items.associate { it.id to ++number }
                    items(ordered, key = { "i:" + it.id }) { item ->
                        TickRow(
                            item = item,
                            checked = item.id in run.checked,
                            number = if (emergency) numbers[item.id] else null,
                            look = look,
                            big = emergency,
                            // Fades only play when a row comes or goes (hiding, showing, deletes); sinking is a move and slides.
                            modifier = Modifier.animateItem(fadeInSpec = tween(220), fadeOutSpec = tween(220)),
                            onToggle = { toggle(item, section.items) },
                        )
                    }
                }
                // Also at the foot of the list, where the ticked rows would have sunk, unless nothing is left to scroll past.
                if (hidden in 1 until p.total) {
                    item(key = "hidden-foot") {
                        HiddenBar(hidden, look, big = emergency, onShow = { vm.setHideCompleted(list.id, false) }, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
                    }
                }
                if (p.total == 0) {
                    item {
                        Text(
                            "This list has nothing on it yet. Add items from the menu: Edit this list.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = look.dim,
                            modifier = Modifier.padding(20.dp),
                        )
                    }
                }
            }

            // Finish bar
            Surface(
                color = look.bg,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { barHeight = it.height },
            ) {
                Box(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp)) {
                    val ready = p.complete
                    Button(
                        onClick = { if (ready) vm.finishRun(list.id) else confirmFinish = true },
                        colors = if (ready) ButtonDefaults.buttonColors(containerColor = look.tickFill, contentColor = Ink)
                        else ButtonDefaults.buttonColors(containerColor = if (emergency) Color(0xFF262626) else scheme.secondaryContainer, contentColor = look.fg),
                        contentPadding = PaddingValues(vertical = if (emergency) 22.dp else 18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (ready) "Finish and reset" else "Finish with ${p.total - p.done} left",
                            fontSize = if (emergency) 20.sp else 17.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            if (!emergency && celebrate && !dismissed) Confetti(run.id + p.done, listOf(Lime, Tangerine, hue, Color(0xFF2D8CFF), Color(0xFFFF4F8B)))

            androidx.compose.animation.AnimatedVisibility(
                visible = celebrate && !dismissed,
                enter = slideInVertically(spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
                exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(180)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Celebration(
                    emergency = emergency,
                    title = run.name.ifBlank { list.name },
                    detail = listOfNotNull("${p.done} of ${p.total}", duration(System.currentTimeMillis() - run.startedAt)).joinToString(" · "),
                    onFinish = { vm.finishRun(list.id) },
                    onKeep = { dismissed = true },
                )
            }
        }
    }

    if (confirmFinish) {
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            title = { Text("Finish with ${p.total - p.done} left?") },
            text = { Text("This run goes into history as ${p.done} of ${p.total}, and the list resets for next time.") },
            confirmButton = { TextButton(onClick = { confirmFinish = false; vm.finishRun(list.id) }) { Text("Finish") } },
            dismissButton = { TextButton(onClick = { confirmFinish = false }) { Text("Keep going") } },
        )
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Stop without saving?") },
            text = { Text("The ticks are cleared and nothing goes into history.") },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; vm.discardRun(list.id) }) { Text("Stop") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep going") } },
        )
    }
}

/**
 * Shown while "Hide completed" is on: how many ticked rows are out of sight, and Show to bring them all back in one tap.
 */
@Composable
private fun HiddenBar(hidden: Int, look: RunLook, big: Boolean, onShow: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(look.track)
            .heightIn(min = if (big) 60.dp else 52.dp).padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.VisibilityOff, null, tint = look.dim, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            when (hidden) {
                0 -> "Completed items hide as you tick"
                1 -> "1 completed item hidden"
                else -> "$hidden completed items hidden"
            },
            fontSize = if (big) 18.sp else 16.sp,
            fontWeight = FontWeight.Medium,
            color = look.fg,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = onShow,
            modifier = Modifier.semantics { contentDescription = if (hidden == 0) "Turn off Hide completed" else "Show completed items" },
        ) {
            Text(if (hidden == 0) "Turn off" else "Show", fontSize = if (big) 18.sp else 16.sp, fontWeight = FontWeight.SemiBold, color = look.fg)
        }
    }
}

/** The pinned bar's short form of [HiddenBar]: the hidden count, and a tap brings them all back. */
@Composable
private fun HiddenChip(hidden: Int, look: RunLook, onShow: () -> Unit) {
    Row(
        Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClick = onShow)
            .semantics(mergeDescendants = true) { contentDescription = "$hidden completed ${if (hidden == 1) "item" else "items"} hidden. Show them" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.clip(RoundedCornerShape(16.dp)).background(look.track).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.VisibilityOff, null, tint = look.dim, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("$hidden hidden", style = MaterialTheme.typography.labelLarge, color = look.fg, maxLines = 1)
        }
    }
}

/** The done count, which pops each time it changes. */
@Composable
private fun CountText(n: Int, color: Color) {
    var last by remember { mutableStateOf(n) }
    var bump by remember { mutableStateOf(false) }
    LaunchedEffect(n) { if (n != last) { bump = true; delay(90); bump = false; last = n } }
    val s by animateFloatAsState(if (bump) 1.14f else 1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium), label = "count")
    Text(
        "$n",
        style = MaterialTheme.typography.displayLarge,
        color = color,
        modifier = Modifier.graphicsLayer { scaleX = s; scaleY = s; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 1f) },
    )
}

@Composable
private fun SectionHeader(title: String, done: Int, total: Int, look: RunLook, big: Boolean) {
    val complete = total > 0 && done >= total
    val badge by animateFloatAsState(if (complete) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium), label = "badge")
    Row(
        Modifier.fillMaxWidth().background(look.headerBg).semantics(mergeDescendants = true) { heading() }
            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = if (big) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
            color = look.fg,
            modifier = Modifier.weight(1f),
        )
        if (badge > 0.01f) {
            Box(
                Modifier.size(26.dp).graphicsLayer { scaleX = badge; scaleY = badge }.clip(CookieShape()).background(look.tickFill),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Check, "Group done", tint = Ink, modifier = Modifier.size(16.dp)) }
            Spacer(Modifier.width(8.dp))
        }
        Text("$done/$total", style = MaterialTheme.typography.titleMedium, color = if (complete) look.fg else look.dim)
    }
}

@Composable
private fun TickRow(
    item: Item,
    checked: Boolean,
    number: Int?,
    look: RunLook,
    big: Boolean,
    modifier: Modifier,
    onToggle: () -> Unit,
) {
    val textColor by animateColorAsState(if (checked) look.dim.copy(alpha = 0.7f) else look.fg, tween(180), label = "text")
    val src = remember { MutableInteractionSource() }
    Row(
        modifier
            .fillMaxWidth()
            .toggleable(value = checked, interactionSource = src, indication = ripple(color = look.accent), role = Role.Checkbox, onValueChange = { onToggle() })
            .heightIn(min = if (big) 76.dp else 60.dp)
            .padding(horizontal = 20.dp, vertical = if (big) 12.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TickBox(
            checked = checked,
            size = if (big) 44.dp else 34.dp,
            fill = look.tickFill,
            outline = look.tickOutline,
        )
        Spacer(Modifier.width(if (big) 18.dp else 14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                (if (number != null) "$number.  " else "") + item.text,
                fontSize = if (big) 24.sp else 18.sp,
                lineHeight = if (big) 30.sp else 24.sp,
                fontWeight = if (big) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                textDecoration = if (checked && !big) TextDecoration.LineThrough else null,
            )
            if (item.note.isNotBlank()) {
                Text(
                    linkified(item.note, look.accent),
                    style = MaterialTheme.typography.bodyMedium,
                    color = look.dim,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun Celebration(emergency: Boolean, title: String, detail: String, onFinish: () -> Unit, onKeep: () -> Unit) {
    val popAnim = remember { Animatable(0.3f) }
    LaunchedEffect(Unit) { popAnim.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow)) }
    val pop = popAnim.value
    val container = if (emergency) Signal else Lime
    Surface(
        color = container,
        contentColor = Ink,
        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.navigationBarsPadding().padding(24.dp)) {
            Box(Modifier.size(84.dp).graphicsLayer { scaleX = pop; scaleY = pop; rotationZ = (1 - pop) * -40f }.clip(CookieShape()).background(Ink), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, null, tint = container, modifier = Modifier.size(52.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text(if (emergency) "Everything's done. Go." else "All ticked off.", style = MaterialTheme.typography.displaySmall, color = Ink)
            Text("$title · $detail", style = MaterialTheme.typography.titleMedium, color = Ink.copy(alpha = 0.75f))
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onFinish,
                colors = ButtonDefaults.buttonColors(containerColor = Ink, contentColor = Color.White),
                contentPadding = PaddingValues(vertical = 18.dp),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Finish and reset", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
            TextButton(onClick = onKeep, modifier = Modifier.fillMaxWidth()) { Text("Keep it open", color = Ink, fontSize = 16.sp) }
        }
    }
}

private val urlPattern = Regex("""https?://\S+""")

/** A note with its web links tappable. */
private fun linkified(note: String, color: Color): AnnotatedString = buildAnnotatedString {
    var at = 0
    urlPattern.findAll(note).forEach { m ->
        append(note.substring(at, m.range.first))
        val url = m.value.trimEnd('.', ',', ')')
        withLink(LinkAnnotation.Url(url, TextLinkStyles(SpanStyle(color = color, textDecoration = TextDecoration.Underline)))) {
            append(url)
        }
        at = m.range.first + url.length
    }
    append(note.substring(at))
}
