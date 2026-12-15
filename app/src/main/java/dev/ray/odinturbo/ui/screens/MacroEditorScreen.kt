package dev.ray.odinturbo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import dev.ray.odinturbo.engine.Engine
import dev.ray.odinturbo.engine.Recorder
import dev.ray.odinturbo.model.ActionType
import dev.ray.odinturbo.model.Btn
import dev.ray.odinturbo.model.ConfigStore
import dev.ray.odinturbo.model.MacroMode
import dev.ray.odinturbo.model.ActKind
import dev.ray.odinturbo.model.MacroAction
import dev.ray.odinturbo.model.Slot
import dev.ray.odinturbo.model.chordLabel
import dev.ray.odinturbo.ui.CaptureGamepadKeys
import dev.ray.odinturbo.ui.Nav
import dev.ray.odinturbo.ui.theme.Badge
import dev.ray.odinturbo.ui.theme.Brutal
import dev.ray.odinturbo.ui.theme.BrutalButton
import dev.ray.odinturbo.ui.theme.BrutalCard
import dev.ray.odinturbo.ui.theme.BrutalChip
import dev.ray.odinturbo.ui.theme.BrutalRadio
import dev.ray.odinturbo.ui.theme.BrutalType
import dev.ray.odinturbo.ui.theme.ButtonGlyph
import dev.ray.odinturbo.ui.theme.Grow
import dev.ray.odinturbo.ui.theme.SectionTitle
import dev.ray.odinturbo.ui.theme.Segmented
import dev.ray.odinturbo.ui.theme.brutalBorder
import dev.ray.odinturbo.ui.theme.gamepadEntry
import kotlin.math.roundToInt

private class DraftStep(val id: Int, val act: MacroAction)

@Composable
fun MacroEditorScreen(slot: Slot, nav: Nav) {
    val cfg by ConfigStore.config.collectAsState()
    val profile = cfg.activeProfile
    val saved = profile.slot(slot).macro

    var nextId by remember(profile.id) { mutableIntStateOf(0) }
    val steps = remember(profile.id) {
        mutableStateListOf<DraftStep>().apply { saved.acts.forEach { add(DraftStep(nextId++, it)) } }
    }
    var name by remember(profile.id) { mutableStateOf(saved.name) }
    var mode by remember(profile.id) { mutableStateOf(saved.mode) }
    var editing by remember { mutableStateOf<Int?>(null) }
    val recording by Recorder.recording.collectAsState()
    val live by Recorder.live.collectAsState()
    var recordError by remember { mutableStateOf<String?>(null) }

    CaptureGamepadKeys(recording)

    fun stopRecording() {
        val rec = Recorder.stop()
        if (rec.isNotEmpty()) {
            steps.clear(); rec.forEach { steps.add(DraftStep(nextId++, it)) }
        }
    }
    val stopRequested by Recorder.stopRequested.collectAsState()
    LaunchedEffect(recording, stopRequested) { if (recording && stopRequested) stopRecording() }

    val draft = saved.withActs(steps.map { it.act }).copy(name = name.ifBlank { "Macro" }, mode = mode)
    val dirty = draft.acts != saved.acts || draft.name != saved.name || draft.mode != saved.mode
    val stillHeld = remember(steps.toList()) { heldAtEnd(steps.map { it.act }) }

    Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 10.dp)) {
        EditorHeader(slot, "Macro editor", ActionType.MACRO, nav)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // Left: action list
            BrutalCard(Modifier.weight(1.35f).fillMaxHeight()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NameField(name, { name = it }, Modifier.weight(1f))
                    Spacer(Modifier.width(12.dp))
                    Text("${steps.size} actions · ${draft.totalMs} ms", style = BrutalType.Label)
                }
                if (stillHeld.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Still down at the end: ${stillHeld.joinToString(" ") { it.label }} (released automatically)",
                        style = BrutalType.Small)
                }
                Spacer(Modifier.height(10.dp))
                StepList(steps, onEdit = { editing = it }, modifier = Modifier.weight(1f))
                Spacer(Modifier.height(10.dp))
                BrutalButton("+ Add action", {
                    steps.add(DraftStep(nextId++, suggestNext(steps.map { it.act })))
                    editing = steps.last().id
                }, fill = Brutal.Card, modifier = Modifier.fillMaxWidth())
            }

            // Right: record, playback mode, save
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    BrutalButton(
                        if (recording) "Stop recording" else "Record",
                        {
                            if (recording) stopRecording() else {
                                Engine.stopAll()
                                recordError = if (Recorder.start()) null else "Can't record: Shizuku input service not connected."
                            }
                        },
                        fill = if (recording) Brutal.Card else Brutal.Red,
                        style = BrutalType.Heading,
                        modifier = Modifier.fillMaxWidth().height(76.dp),
                        leading = { Box(Modifier.size(if (recording) 18.dp else 22.dp).background(if (recording) Brutal.Ink else Brutal.Card, if (recording) RoundedCornerShape(3.dp) else CircleShape).border(3.dp, Brutal.Ink, if (recording) RoundedCornerShape(3.dp) else CircleShape)) },
                    )
                    Spacer(Modifier.height(8.dp))
                    when {
                        recordError != null -> Text(recordError!!, style = BrutalType.Label.copy(color = Brutal.Red))
                        recording -> {
                            Text("Press the buttons on the controller (D-pad and sticks too). Press M1 or M2 to stop.", style = BrutalType.BodyMuted)
                            Spacer(Modifier.height(6.dp))
                            ArrowChips(live.takeLast(6).map { chordLabel(it) }, Brutal.Red)
                        }
                        else -> Text("Records buttons, D-pad and sticks as down / up actions with real timing. Tap an action to change it.", style = BrutalType.BodyMuted)
                    }
                    Spacer(Modifier.height(16.dp))
                    SectionTitle("When $slot is pressed")
                    Spacer(Modifier.height(8.dp))
                    listOf(
                        Triple(MacroMode.ONCE, "Play once", "Each press plays the macro once"),
                        Triple(MacroMode.LOOP_WHILE_HELD, "Loop while held", "Repeats until you let go"),
                        Triple(MacroMode.TAP_TOGGLE, "Tap to loop / tap to stop", "Press again to stop"),
                    ).forEach { (m, title, sub) ->
                        BrutalRadio(title, sub, mode == m, { mode = m }, Brutal.Cyan, Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                    }
                    Text("A new press while it plays cancels it.", style = BrutalType.Small)
                }
                Spacer(Modifier.height(10.dp))
                BrutalButton(
                    if (dirty) "Save macro" else "Saved ✓",
                    {
                        Engine.stopAll()
                        ConfigStore.updateProfile(profile.id) { p ->
                            p.withSlot(slot, p.slot(slot).copy(action = ActionType.MACRO, macro = draft))
                        }
                    },
                    fill = if (dirty) Brutal.Cyan else Brutal.Card,
                    enabled = !recording,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    val editIndex = steps.indexOfFirst { it.id == editing }
    if (editIndex >= 0) {
        ActionDialog(
            index = editIndex,
            act = steps[editIndex].act,
            onDismiss = { editing = null },
            onChange = { steps[editIndex] = DraftStep(steps[editIndex].id, it) },
            onMove = { by ->
                val to = editIndex + by
                if (to in steps.indices) steps.add(to, steps.removeAt(editIndex))
            },
            canMoveUp = editIndex > 0,
            canMoveDown = editIndex < steps.lastIndex,
            onDelete = { steps.removeAt(editIndex); editing = null },
            onInsertAfter = {
                val i = editIndex + 1
                steps.add(i, DraftStep(nextId++, suggestNext(steps.take(i).map { it.act })))
                editing = steps[i].id
            },
        )
    }
}

/**
 * The macro name. Shown as a button and only turned into a text field when chosen, so moving
 * over it with the D-pad does not open the keyboard or trap the focus.
 */
@Composable
private fun NameField(name: String, onChange: (String) -> Unit, modifier: Modifier) {
    var text by remember { mutableStateOf<TextFieldValue?>(null) } // non-null while editing
    val box = modifier.brutalBorder(Brutal.Card, radius = 6.dp, shadow = 0.dp, border = 2.dp)
    val editing = text
    if (editing == null) {
        Text(
            name.ifBlank { "Name" }, style = BrutalType.Title, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = box.clickable { text = TextFieldValue(name, TextRange(name.length)) }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    } else {
        val requester = remember { FocusRequester() }
        val focus = LocalFocusManager.current
        var hadFocus by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { requester.requestFocus() }
        BasicTextField(
            editing,
            { v -> if (v.text.length <= 32) { text = v; onChange(v.text) } },
            singleLine = true,
            textStyle = BrutalType.Title,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (!focus.moveFocus(FocusDirection.Down)) focus.clearFocus() }),
            modifier = box
                .focusRequester(requester)
                .onFocusChanged { if (it.isFocused) hadFocus = true else if (hadFocus) text = null }
                .onPreviewKeyEvent { e ->
                    val dir = when (e.key) {
                        Key.DirectionUp -> FocusDirection.Up
                        Key.DirectionDown -> FocusDirection.Down
                        else -> return@onPreviewKeyEvent false
                    }
                    if (e.type == KeyEventType.KeyDown) focus.moveFocus(dir)
                    true
                }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

/** Buttons pressed but never released by the end of the macro. */
private fun heldAtEnd(acts: List<MacroAction>): List<Btn> {
    val held = linkedSetOf<Btn>()
    for (a in acts) when (a.kind) {
        ActKind.PRESS -> held += a.btn
        ActKind.RELEASE -> held -= a.btn
        ActKind.TAP -> held -= a.btn
    }
    return held.toList()
}

/** A sensible new action: release the last still-held button, else tap A. */
private fun suggestNext(before: List<MacroAction>): MacroAction {
    val held = heldAtEnd(before)
    return if (held.isNotEmpty()) MacroAction(ActKind.RELEASE, held.last(), waitMs = 0)
    else MacroAction(ActKind.TAP, Btn.A, waitMs = 10, holdMs = 30)
}

private fun kindColor(k: ActKind) = when (k) {
    ActKind.PRESS -> Brutal.Orange
    ActKind.RELEASE -> Brutal.Card
    ActKind.TAP -> Brutal.Cyan
}

private fun kindText(k: ActKind) = when (k) {
    ActKind.PRESS -> "DOWN"
    ActKind.RELEASE -> "UP"
    ActKind.TAP -> "TAP"
}

@Composable
private fun StepList(steps: MutableList<DraftStep>, onEdit: (Int) -> Unit, modifier: Modifier) {
    var draggingId by remember { mutableStateOf<Int?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var rowHeight by remember { mutableFloatStateOf(1f) }
    val gapPx = with(androidx.compose.ui.platform.LocalDensity.current) { 6.dp.toPx() }

    LazyColumn(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(steps, key = { _, s -> s.id }) { index, draft ->
            val isDragging = draft.id == draggingId
            val currentIndex by rememberUpdatedState(index)
            val a = draft.act
            Row(
                Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragging) 1f else 0f)
                    .graphicsLayer { translationY = if (isDragging) dragOffset else 0f }
                    .onSizeChanged { rowHeight = it.height.toFloat() + gapPx }
                    .brutalBorder(if (isDragging) Brutal.Cyan else Brutal.Card, radius = 8.dp, shadow = if (isDragging) 5.dp else 3.dp, border = 2.5.dp)
                    .clickable { onEdit(draft.id) }
                    .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(28.dp).background(Brutal.Ink, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                    Text("${index + 1}", style = BrutalType.Label.copy(color = Brutal.Card))
                }
                Spacer(Modifier.width(10.dp))
                BrutalChip(a.btn.label, fill = Brutal.Card)
                Spacer(Modifier.width(8.dp))
                Badge(kindText(a.kind), kindColor(a.kind))
                Spacer(Modifier.width(12.dp))
                Text(
                    when (a.kind) {
                        ActKind.TAP -> "hold ${a.holdMs} · wait ${a.waitMs}"
                        else -> if (a.waitMs == 0) "next right away" else "wait ${a.waitMs} ms"
                    },
                    style = BrutalType.BodyMuted, modifier = Modifier.weight(1f), maxLines = 1,
                )
                // Drag handle
                Box(
                    Modifier.size(44.dp).pointerInput(draft.id) {
                        detectDragGestures(
                            onDragStart = { draggingId = draft.id; dragOffset = 0f },
                            onDragEnd = { draggingId = null; dragOffset = 0f },
                            onDragCancel = { draggingId = null; dragOffset = 0f },
                        ) { change, amount ->
                            change.consume()
                            dragOffset += amount.y
                            val from = currentIndex
                            val shift = (dragOffset / rowHeight).roundToInt()
                            val to = (from + shift).coerceIn(0, steps.lastIndex)
                            if (to != from) {
                                steps.add(to, steps.removeAt(from))
                                dragOffset -= (to - from) * rowHeight
                            }
                        }
                    },
                    contentAlignment = Alignment.Center,
                ) { Text("≡", style = BrutalType.Title) }
            }
        }
    }
}

@Composable
private fun ActionDialog(
    index: Int, act: MacroAction,
    onDismiss: () -> Unit, onChange: (MacroAction) -> Unit, onDelete: () -> Unit, onInsertAfter: () -> Unit,
    onMove: (Int) -> Unit, canMoveUp: Boolean, canMoveDown: Boolean,
) {
    // Landscape layout: buttons on the left, action + timing on the right (screen is ~835x470 dp).
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BrutalCard(Modifier.width(760.dp).gamepadEntry(), contentPadding = 12.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Action ${index + 1}", style = BrutalType.Title)
                Spacer(Modifier.width(12.dp))
                BrutalChip(a11y(act), fill = kindColor(act.kind))
                Grow()
                BrutalButton("↑ Earlier", { onMove(-1) }, fill = Brutal.Card, enabled = canMoveUp)
                Spacer(Modifier.width(8.dp))
                BrutalButton("↓ Later", { onMove(1) }, fill = Brutal.Card, enabled = canMoveDown)
            }
            Spacer(Modifier.height(4.dp))
            Row {
                Column {
                    SectionTitle("Button")
                    Spacer(Modifier.height(8.dp))
                    val rows = listOf(
                        listOf(Btn.A, Btn.B, Btn.X, Btn.Y, Btn.L1, Btn.R1),
                        listOf(Btn.L2, Btn.R2, Btn.L3, Btn.R3, Btn.START, Btn.SELECT),
                        Btn.dpad, Btn.leftStick, Btn.rightStick,
                    )
                    val labels = listOf("", "", "D-pad", "Left stick", "Right stick")
                    rows.forEachIndexed { i, row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            row.forEach { b ->
                                ButtonGlyph(b.label, b == act.btn, size = 46.dp, accent = kindColor(act.kind).let { if (act.kind == ActKind.RELEASE) Brutal.Yellow else it },
                                    round = !b.isDpad && b.ordinal <= Btn.Y.ordinal,
                                    onClick = { onChange(act.copy(btn = b)) })
                            }
                            if (labels[i].isNotEmpty()) Text(labels[i], style = BrutalType.Small, modifier = Modifier.padding(start = 4.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
                Spacer(Modifier.width(24.dp))
                Column(Modifier.weight(1f)) {
                    SectionTitle("Do")
                    Spacer(Modifier.height(8.dp))
                    Segmented(
                        listOf(ActKind.PRESS to "Down", ActKind.RELEASE to "Up", ActKind.TAP to "Tap"),
                        act.kind, { onChange(act.copy(kind = it)) }, accent = Brutal.Cyan,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        when (act.kind) {
                            ActKind.PRESS -> "Presses ${act.btn.label} and keeps it down until an Up action."
                            ActKind.RELEASE -> "Lets go of ${act.btn.label}."
                            ActKind.TAP -> "Presses ${act.btn.label}, holds it, then lets go."
                        },
                        style = BrutalType.Small,
                    )
                    Spacer(Modifier.height(6.dp))
                    if (act.kind == ActKind.TAP) {
                        MsStepper("Hold for", act.holdMs, 1, 5000) { onChange(act.copy(holdMs = it)) }
                        Spacer(Modifier.height(10.dp))
                    }
                    MsStepper("Then wait", act.waitMs, 0, 10_000) { onChange(act.copy(waitMs = it)) }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BrutalButton("Delete", onDelete, fill = Brutal.Red)
                        BrutalButton("+ After", onInsertAfter, fill = Brutal.Yellow)
                        Spacer(Modifier.weight(1f))
                        BrutalButton("Done", onDismiss, fill = Brutal.Cyan)
                    }
                }
            }
        }
    }
}

private fun a11y(a: MacroAction) = "${a.btn.label} ${kindText(a.kind)}"

@Composable
private fun MsStepper(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(label, style = BrutalType.Label)
            Spacer(Modifier.width(10.dp))
            Text("$value ms", style = BrutalType.Heading)
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrutalButton("−100", { onChange((value - 100).coerceIn(min, max)) }, fill = Brutal.Card)
            BrutalButton("−10", { onChange((value - 10).coerceIn(min, max)) }, fill = Brutal.Card)
            BrutalButton("+10", { onChange((value + 10).coerceIn(min, max)) }, fill = Brutal.Card)
            BrutalButton("+100", { onChange((value + 100).coerceIn(min, max)) }, fill = Brutal.Card)
        }
    }
}
