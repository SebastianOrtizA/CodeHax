package codehax.challenge

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import codehax.design.CodeFont
import codehax.design.LocalReducedMotion
import codehax.design.LocalStyle
import codehax.design.codeSp
import codehax.design.inlineCode
import codehax.lang.Refactored
import codehax.lang.Refusal

/** The helpers for what is selected, in the place of the symbol keys. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HelperKeys(
    picked: Picked,
    onEvent: (RefactorEvent) -> Unit,
) {
    val style = LocalStyle.current
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        @Composable
        fun helper(
            label: String,
            kind: ChangeKind,
        ) = OutlinedButton(
            onClick = { onEvent(RefactorEvent.Open(kind)) },
            shape = style.buttonShape,
            border = BorderStroke(1.dp, style.colors.accent),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = style.colors.accent),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        ) { Text(label) }
        if (picked.name != null) helper(stringResource(R.string.refactor_rename), ChangeKind.RENAME)
        if (picked.canExtractFunction) helper(stringResource(R.string.refactor_function), ChangeKind.FUNCTION)
        if (picked.offer != null) helper(stringResource(R.string.refactor_class), ChangeKind.CLASS)
        val back = stringResource(R.string.refactor_keys)
        TextButton(
            onClick = { onEvent(RefactorEvent.Dismiss) },
            modifier = Modifier.width(48.dp).heightIn(min = 48.dp).semantics { contentDescription = back },
        ) { Text("✕") }
    }
}

/** Says what was just changed, and offers to take it back. */
@Composable
internal fun MadeNotice(
    made: Made,
    onUndo: () -> Unit,
) {
    val style = LocalStyle.current
    val text =
        when (made.kind) {
            ChangeKind.RENAME -> stringResource(R.string.refactor_renamed, made.from, made.to)
            else -> stringResource(R.string.refactor_made, made.to)
        }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .background(style.colors.surface, style.cardShape)
            .border(1.dp, style.colors.pass, style.cardShape)
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "✔ $text",
            Modifier.weight(1f).padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
        TextButton(onClick = onUndo, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.undo))
        }
    }
}

private const val SHEET_MS = 240

/** The panel over the code where a helper is named, shown what it will do, and confirmed. */
@Composable
internal fun RefactorPanel(
    picked: Picked,
    sheet: RefactorSheet,
    onEvent: (RefactorEvent) -> Unit,
) {
    val style = LocalStyle.current
    val still = LocalReducedMotion.current
    val rise = remember { Animatable(if (still) 0f else 1f) }
    LaunchedEffect(Unit) { rise.animateTo(0f, tween(SHEET_MS)) }
    BackHandler { onEvent(RefactorEvent.Cancel) }
    val title =
        when (sheet.kind) {
            ChangeKind.RENAME -> stringResource(R.string.refactor_rename_title, picked.name.orEmpty())
            ChangeKind.FUNCTION -> stringResource(R.string.refactor_function)
            ChangeKind.CLASS -> stringResource(R.string.refactor_class)
        }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(remember { MutableInteractionSource() }, indication = null) { onEvent(RefactorEvent.Cancel) }
            .safeDrawingPadding()
            .imePadding(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        // With little height the buttons scroll with the rest.
        val short = maxHeight < 480.dp
        // The panel is outside the screen's surface, so it says its own colours.
        Surface(
            color = style.colors.surface,
            contentColor = style.colors.text,
            shape = style.cardShape,
            border = BorderStroke(1.dp, style.colors.accent),
            modifier =
                Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight * if (short) 1f else 0.92f)
                    .graphicsLayer { translationY = rise.value * size.height }
                    // A tap on the panel is not a tap beside it.
                    .clickable(remember { MutableInteractionSource() }, indication = null) {}
                    .semantics { paneTitle = title },
        ) {
            Column {
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    if (sheet.kind == ChangeKind.CLASS) Methods(picked, sheet, onEvent)
                    NameField(sheet, onEvent)
                    sheet.refused?.let { CannotCard(it) }
                    sheet.done?.let { Preview(picked, sheet, it) }
                    if (short) Buttons(sheet, onEvent)
                }
                if (!short) Buttons(sheet, onEvent, Modifier.padding(horizontal = 16.dp))
            }
        }
    }
}

@Composable
private fun Methods(
    picked: Picked,
    sheet: RefactorSheet,
    onEvent: (RefactorEvent) -> Unit,
) {
    Label(stringResource(R.string.refactor_moves))
    Column {
        picked.offer?.methods.orEmpty().forEach { method ->
            val chosen = method in sheet.chosen
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(chosen, role = Role.Checkbox) { onEvent(RefactorEvent.MethodToggled(method)) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Checkbox(checked = chosen, onCheckedChange = null)
                Text("$method()", style = TextStyle(fontFamily = CodeFont))
            }
        }
    }
}

@Composable
private fun Label(text: String) =
    Text(text, color = LocalStyle.current.colors.muted, style = MaterialTheme.typography.labelMedium)

@Composable
private fun NameField(
    sheet: RefactorSheet,
    onEvent: (RefactorEvent) -> Unit,
) {
    val style = LocalStyle.current
    val label =
        stringResource(
            when (sheet.kind) {
                ChangeKind.RENAME -> R.string.refactor_new_name
                ChangeKind.FUNCTION -> R.string.refactor_function_name
                ChangeKind.CLASS -> R.string.refactor_class_name
            },
        )
    val focus = remember { FocusRequester() }
    // A class is picked from its methods first, so the keyboard would only be in the way.
    if (sheet.kind != ChangeKind.CLASS) LaunchedEffect(Unit) { focus.requestFocus() }
    Label(label)
    BasicTextField(
        value = sheet.name,
        onValueChange = { onEvent(RefactorEvent.NameTyped(it)) },
        singleLine = true,
        textStyle = TextStyle(fontFamily = CodeFont, fontSize = codeSp(14), color = style.colors.text),
        cursorBrush = SolidColor(style.colors.accent),
        keyboardOptions =
            KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
        keyboardActions = KeyboardActions(onDone = { if (sheet.done != null) onEvent(RefactorEvent.Apply) }),
        modifier =
            Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .semantics { contentDescription = label },
        decorationBox = { field ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .background(style.colors.editor, style.cardShape)
                    .border(1.dp, style.colors.line, style.cardShape)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) { field() }
        },
    )
}

/** Why it cannot be done, in words. */
@Composable
private fun CannotCard(refused: Refactored.Refused) {
    val style = LocalStyle.current
    val names = refused.names
    val name = names.getOrElse(0) { "" }
    val text =
        when (refused.why) {
            Refusal.BROKEN -> stringResource(R.string.refactor_no_broken)
            Refusal.BAD_NAME -> stringResource(R.string.refactor_no_bad_name)
            Refusal.MEANS_SOMETHING -> stringResource(R.string.refactor_no_means_something, name)
            Refusal.TAKEN -> stringResource(R.string.refactor_no_taken, name)
            Refusal.KEPT -> stringResource(R.string.refactor_no_kept, name)
            Refusal.NOT_IN_FUNCTION -> stringResource(R.string.refactor_no_outside)
            Refusal.HALF_BLOCK -> stringResource(R.string.refactor_no_half)
            Refusal.HAS_RETURN -> stringResource(R.string.refactor_no_return)
            Refusal.LEAVES_LOOP -> stringResource(R.string.refactor_no_loop)
            Refusal.TWO_VALUES -> stringResource(R.string.refactor_no_two, name, names.getOrElse(1) { "" })
            Refusal.NOTHING_PICKED -> stringResource(R.string.refactor_no_nothing)
            Refusal.STAYS_BEHIND -> stringResource(R.string.refactor_no_behind, name, names.getOrElse(1) { "" })
            Refusal.SHARED ->
                stringResource(R.string.refactor_no_shared, name, names.getOrElse(1) { "" }, names.getOrElse(2) { "" })
            Refusal.WHOLE_SELF -> stringResource(R.string.refactor_no_self, name)
            Refusal.HAS_CHILDREN -> stringResource(R.string.refactor_no_children)
            Refusal.WOULD_BREAK -> stringResource(R.string.refactor_no_break)
        }
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, style.colors.fail, style.cardShape)
            .padding(12.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(
            "✘ " + stringResource(R.string.refactor_cannot),
            color = style.colors.fail,
            fontWeight = FontWeight.Bold,
        )
        Text(inlineCode(text))
    }
}

/** The lines that will change, and a sentence on what that amounts to. */
@Composable
private fun Preview(
    picked: Picked,
    sheet: RefactorSheet,
    done: Refactored.Done,
) {
    val style = LocalStyle.current
    Label(stringResource(R.string.refactor_preview))
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .background(style.colors.editor, style.cardShape)
            .border(1.dp, style.colors.line, style.cardShape),
    ) {
        val width = maxWidth
        Box(Modifier.horizontalScroll(rememberScrollState())) {
            // As wide as the longest line, so that every line is tinted all the way across.
            Column(Modifier.widthIn(min = width).width(IntrinsicSize.Max).padding(vertical = 6.dp)) {
                sheet.diff.forEach { file ->
                    if (sheet.diff.size > 1) Line(' ', file.file, style.colors.muted)
                    file.lines.forEach { line -> Line(line?.mark ?: ' ', line?.text ?: "⋯") }
                }
            }
        }
    }
    val said =
        when (sheet.kind) {
            ChangeKind.RENAME -> pluralStringResource(R.plurals.refactor_places, done.places, done.places)
            ChangeKind.FUNCTION -> {
                val takes = done.takes.joinToString(", ")
                val gives = done.gives
                when {
                    takes.isEmpty() && gives == null -> stringResource(R.string.refactor_takes_nothing_gives_nothing)
                    takes.isEmpty() -> stringResource(R.string.refactor_takes_nothing, gives.orEmpty())
                    gives == null -> stringResource(R.string.refactor_gives_nothing, takes)
                    else -> stringResource(R.string.refactor_takes_gives, takes, gives)
                }
            }
            ChangeKind.CLASS ->
                if (done.forwards >
                    0
                ) {
                    stringResource(R.string.refactor_forwards, picked.offer?.name.orEmpty())
                } else {
                    null
                }
        }
    said?.let { Label(it) }
}

@Composable
private fun Line(
    mark: Char,
    text: String,
    color: Color = Color.Unspecified,
) {
    val colors = LocalStyle.current.colors
    val tint =
        when (mark) {
            '+' -> colors.pass.copy(alpha = 0.16f)
            '−' -> colors.fail.copy(alpha = 0.14f)
            else -> Color.Transparent
        }
    val spoken =
        when (mark) {
            '+' -> stringResource(R.string.refactor_added, text)
            '−' -> stringResource(R.string.refactor_removed, text)
            else -> text
        }
    Row(
        Modifier
            .fillMaxWidth()
            .background(tint)
            .padding(horizontal = 6.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = spoken
            },
    ) {
        val code = TextStyle(fontFamily = CodeFont, fontSize = codeSp(12), fontFeatureSettings = "liga 0, calt 0")
        Text(
            mark.toString(),
            Modifier.widthIn(min = 16.dp),
            color = if (mark == '+') colors.pass else colors.fail,
            style = code,
        )
        Text(text, color = if (color == Color.Unspecified) colors.text else color, style = code, softWrap = false)
    }
}

@Composable
private fun Buttons(
    sheet: RefactorSheet,
    onEvent: (RefactorEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = LocalStyle.current
    Row(modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = { onEvent(RefactorEvent.Cancel) },
            shape = style.buttonShape,
            modifier = Modifier.weight(1f).heightIn(min = 52.dp),
        ) { Text(stringResource(R.string.refactor_cancel)) }
        Button(
            onClick = { onEvent(RefactorEvent.Apply) },
            enabled = sheet.done != null,
            shape = style.buttonShape,
            colors = ButtonDefaults.buttonColors(containerColor = style.colors.accent),
            modifier = Modifier.weight(1f).heightIn(min = 52.dp),
        ) { Text(stringResource(R.string.refactor_apply)) }
    }
}
