package codehax.challenge

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import codehax.content.Curriculum
import codehax.design.CodeFont
import codehax.design.LocalStyle
import codehax.design.codeSp
import codehax.editor.BLANK
import codehax.editor.Block
import codehax.editor.BlockKind
import codehax.editor.Branch
import codehax.editor.Part
import codehax.editor.addBlock
import codehax.editor.addBlockBranch
import codehax.editor.at
import codehax.editor.colorCode
import codehax.editor.cursorLine
import codehax.editor.deleteBlock
import codehax.editor.fill
import codehax.editor.insert
import codehax.editor.moveBlock
import codehax.editor.neighbour
import codehax.editor.words
import codehax.lang.Hax
import codehax.lang.Lexer
import codehax.lang.TokenType
import codehax.design.R as DesignR

private val GAP = 6.dp
private val TOUCH = 48.dp
private val RAIL = 16.dp

@Composable
private fun codeStyle(): TextStyle =
    TextStyle(
        fontFamily = CodeFont,
        fontSize = codeSp(14),
        lineHeight = codeSp(22),
        color = LocalStyle.current.colors.text,
        fontFeatureSettings = "liga 0, calt 0",
    )

/** The switch between the two ways of seeing one program. */
@Composable
internal fun ModeSwitch(
    blocks: Boolean,
    onPick: (Boolean) -> Unit,
) {
    val style = LocalStyle.current
    val colors = style.colors
    Column(Modifier.background(colors.editor)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .border(1.dp, colors.line, style.buttonShape)
                .selectableGroup(),
        ) {
            listOf(false to R.string.challenge_blocks_text, true to R.string.challenge_blocks_blocks)
                .forEach { (value, label) ->
                    val on = blocks == value
                    Box(
                        Modifier
                            .weight(1f)
                            .background(if (on) colors.accent else Color.Transparent, style.buttonShape)
                            .selectable(on, role = Role.RadioButton) { onPick(value) }
                            .defaultMinSize(minHeight = TOUCH),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            stringResource(label),
                            color = if (on) colors.onAccent else colors.muted,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
        }
        HorizontalDivider(color = colors.line)
    }
}

/** The program as blocks, with a mark where the next one goes. */
@Composable
internal fun BlockList(
    blocks: List<Block>,
    state: ChallengeUiState,
    view: BlockView,
    errorLine: Int?,
    onEvent: (ChallengeEvent) -> Unit,
    modifier: Modifier,
) {
    val colors = LocalStyle.current.colors
    val cursor = blocks.at(state.code.cursorLine)
    val list = rememberLazyListState()
    val height by remember { derivedStateOf { list.layoutInfo.viewportSize.height } }
    val index = blocks.indexOfFirst { it.line == cursor?.line }
    val focus = LocalFocusManager.current
    // The block being worked on stays in sight, also when the tray or the keyboard takes height.
    LaunchedEffect(index, view.open, state.jump?.id, height) {
        withFrameNanos {}
        val info = list.layoutInfo
        val item = info.visibleItemsInfo.find { it.index == index }
        val seen = item != null && item.offset >= 0 && item.offset + item.size <= info.viewportEndOffset
        if (seen || index < 0) return@LaunchedEffect
        // With the one before it for context, unless that leaves it cut off.
        list.scrollToItem((index - 1).coerceAtLeast(0))
        val placed = list.layoutInfo.visibleItemsInfo.find { it.index == index }
        if (placed == null || placed.offset + placed.size > list.layoutInfo.viewportEndOffset) list.scrollToItem(index)
    }
    LazyColumn(
        modifier.background(colors.editor),
        state = list,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
    ) {
        items(blocks, key = { it.line }) { block ->
            val here = block.line == cursor?.line
            BlockRow(
                block,
                open = view.open?.takeIf { it.line == block.line }?.index,
                selected = here && view.selected,
                wrong = errorLine == block.line + 1,
                onGap = { index ->
                    view.selected = false
                    view.open = GapAt(block.line, index)
                    onEvent(ChallengeEvent.CursorMoved(block.line))
                },
            ) {
                focus.clearFocus()
                view.selected = !(here && view.selected)
                view.open = null
                onEvent(ChallengeEvent.CursorMoved(block.line))
            }
            if (here && view.open == null) {
                val inside = block.kind == BlockKind.HEAD || block.kind == BlockKind.BRANCH
                Here(block.depth + if (inside) 1 else 0)
            }
        }
    }
}

/** A line for every block that holds this one, so that what is inside what can be seen. */
private fun Modifier.rails(
    depth: Int,
    color: Color,
) = drawBehind {
    repeat(depth) { i ->
        drawRect(color, Offset(RAIL.toPx() * i + 4.dp.toPx(), 0f), Size(3.dp.toPx(), size.height))
    }
}

@Composable
private fun Here(depth: Int) {
    val style = LocalStyle.current
    val colors = style.colors
    Box(Modifier.fillMaxWidth().rails(depth, colors.keyword.copy(alpha = 0.55f)).padding(start = RAIL * depth)) {
        Text(
            "＋ " + stringResource(R.string.challenge_blocks_here),
            color = colors.accent,
            style = MaterialTheme.typography.labelMedium,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .drawBehind {
                        val dashes = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
                        drawRect(colors.accent, style = Stroke(1.dp.toPx(), pathEffect = dashes))
                    }.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BlockRow(
    block: Block,
    open: Int?,
    selected: Boolean,
    wrong: Boolean,
    onGap: (Int) -> Unit,
    onPick: () -> Unit,
) {
    val style = LocalStyle.current
    val colors = style.colors
    val opening = block.kind != BlockKind.STATEMENT && block.kind != BlockKind.NOTE
    val border =
        when {
            wrong -> colors.fail
            selected -> colors.accent
            else -> colors.line
        }
    Box(
        Modifier
            .fillMaxWidth()
            .rails(block.depth, colors.keyword.copy(alpha = 0.55f))
            .padding(start = RAIL * block.depth, top = 2.dp, bottom = 2.dp),
    ) {
        FlowRow(
            Modifier
                .then(
                    if (block.kind ==
                        BlockKind.END
                    ) {
                        Modifier.defaultMinSize(minWidth = 96.dp)
                    } else {
                        Modifier.fillMaxWidth()
                    },
                ).background(colors.surface, style.cardShape)
                .border(if (selected || wrong) 2.dp else 1.dp, border, style.cardShape)
                .then(
                    if (opening) {
                        Modifier.drawBehind {
                            drawRect(colors.keyword, size = Size(4.dp.toPx(), size.height))
                        }
                    } else {
                        Modifier
                    },
                ).clickable(onClick = onPick)
                .semantics { this.selected = selected }
                .defaultMinSize(minHeight = TOUCH)
                .padding(horizontal = 10.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(GAP),
            verticalArrangement = Arrangement.Center,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            var index = 0
            block.parts.forEach { part ->
                when (part) {
                    is Part.Words ->
                        Text(colorCode(part.text, colors), style = codeStyle())
                    is Part.Gap -> {
                        val mine = index++
                        GapBox(part.text, open == mine) { onGap(mine) }
                    }
                }
            }
            if (block.fixed && block.kind == BlockKind.HEAD) {
                val fixed = stringResource(R.string.challenge_blocks_fixed)
                Box(Modifier.semantics { contentDescription = fixed }) { Lock(colors.muted) }
            }
        }
    }
}

@Composable
private fun GapBox(
    text: String,
    open: Boolean,
    onClick: () -> Unit,
) {
    val style = LocalStyle.current
    val colors = style.colors
    val spoken =
        if (text.isEmpty()) {
            stringResource(R.string.challenge_blocks_gap)
        } else {
            stringResource(R.string.challenge_blocks_gap_holds, text)
        }
    val border =
        when {
            open -> colors.accent
            text.isEmpty() -> colors.hint
            else -> colors.line
        }
    Box(
        Modifier
            .defaultMinSize(minWidth = TOUCH, minHeight = TOUCH)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = spoken }
            .padding(vertical = 5.dp)
            .background(colors.bg, style.cardShape)
            .border(if (open) 2.dp else 1.dp, border, style.cardShape)
            .defaultMinSize(minWidth = TOUCH, minHeight = 36.dp)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(colorCode(text.ifEmpty { BLANK.toString() }, colors), style = codeStyle())
    }
}

/** A key of the tray. */
@Composable
private fun Key(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    border: Color = LocalStyle.current.colors.line,
    color: Color = LocalStyle.current.colors.text,
) {
    val style = LocalStyle.current
    Box(
        modifier
            .defaultMinSize(minWidth = TOUCH, minHeight = TOUCH)
            .background(style.colors.bg, style.cardShape)
            .border(BorderStroke(1.dp, border), style.cardShape)
            .clickable(role = Role.Button, onClick = onClick)
            .then(if (description == null) Modifier else Modifier.semantics { contentDescription = description })
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = codeStyle().copy(color = color), maxLines = 1, softWrap = false)
    }
}

/** A block that can be added: the words on its key, its shape, and the word the player must have learned. */
private class Offer(
    val label: String,
    val shape: String,
    val word: String,
)

private val OFFERS =
    listOf(
        Offer("let", "let", "let"),
        Offer("x = …", "set", "let"),
        Offer("x += …", "add", "while"),
        Offer("if", "if", "if"),
        Offer("for in", "for", "for"),
        Offer("for from", "from", "for"),
        Offer("while", "while", "while"),
        Offer("repeat", "repeat", "repeat"),
        Offer("break", "break", "break"),
        Offer("continue", "continue", "continue"),
        Offer("func", "func", "func"),
        Offer("return", "return", "return"),
        Offer("print()", "print", "print"),
    )

/** The blocks there are to add, or, over them, the tools of the selected one, or the gap being filled. */
@Composable
internal fun BlockTray(
    blocks: List<Block>,
    state: ChallengeUiState,
    view: BlockView,
    onEvent: (ChallengeEvent) -> Unit,
    /** One row that scrolls, for when there is little height. */
    short: Boolean,
    withUndo: Boolean,
    onTools: () -> Unit,
    modifier: Modifier = Modifier,
    /** Room for the field of the gap and nothing else. */
    fieldOnly: Boolean = false,
) {
    val colors = LocalStyle.current.colors
    val gap = view.open?.let { at -> blocks.find { it.line == at.line }?.gaps?.getOrNull(at.index) }
    // A jump to a blank that stopped a run opens it.
    LaunchedEffect(state.jump?.id) {
        val line = state.blankLine ?: return@LaunchedEffect
        val index = blocks.find { it.line == line - 1 }?.gaps?.indexOfFirst { it.text.isEmpty() } ?: -1
        if (index >= 0) view.open = GapAt(line - 1, index)
    }
    Column(
        modifier
            .fillMaxWidth()
            .background(colors.surface)
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(GAP),
    ) {
        if (gap != null) {
            Filling(blocks, state, view, gap, onEvent, short, fieldOnly)
        } else {
            ToolRow(blocks, state, view, onEvent, withUndo)
            Palette(state, view, onEvent, short, onTools)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolRow(
    blocks: List<Block>,
    state: ChallengeUiState,
    view: BlockView,
    onEvent: (ChallengeEvent) -> Unit,
    withUndo: Boolean,
) {
    val colors = LocalStyle.current.colors
    val under = blocks.at(state.code.cursorLine).takeIf { view.selected }
    // An `end` stands for what it closes.
    val block = if (under?.kind == BlockKind.END) blocks.find { it.line == under.owner } else under
    val chosen = block?.takeIf { !it.fixed && it.kind != BlockKind.NOTE }
    val fixed = state.challenge.signature?.name
    val change = { value: TextFieldValue -> onEvent(ChallengeEvent.BlocksEdited(value)) }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(GAP),
        verticalArrangement = Arrangement.spacedBy(GAP),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(if (chosen == null) R.string.challenge_blocks_add else R.string.challenge_blocks_selected),
            color = colors.muted,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
        )
        if (withUndo) UndoRedo(state, onEvent)
        if (chosen == null) return@FlowRow
        if (chosen.kind == BlockKind.HEAD && chosen.words.startsWith("if")) {
            val learned = learned(state.challenge).map { it.text }
            Branch.entries
                .filter { it.word in learned }
                .forEach { branch ->
                    Key("+ ${branch.word}", {
                        view.selected = false
                        change(state.code.addBlockBranch(chosen.line, branch))
                    })
                }
        }
        if (blocks.neighbour(chosen, down = false) != null) {
            IconKey(DesignR.drawable.ic_back, R.string.challenge_blocks_up, turn = 90f) {
                change(state.code.moveBlock(chosen.line, down = false, fixed))
            }
        }
        if (blocks.neighbour(chosen, down = true) != null) {
            IconKey(DesignR.drawable.ic_back, R.string.challenge_blocks_down, turn = -90f) {
                change(state.code.moveBlock(chosen.line, down = true, fixed))
            }
        }
        IconKey(DesignR.drawable.ic_delete, R.string.challenge_blocks_delete) {
            view.selected = false
            change(state.code.deleteBlock(chosen.line, fixed))
        }
    }
}

@Composable
private fun IconKey(
    icon: Int,
    label: Int,
    turn: Float = 0f,
    onClick: () -> Unit,
) {
    val style = LocalStyle.current
    Box(
        Modifier
            .defaultMinSize(minWidth = TOUCH, minHeight = TOUCH)
            .background(style.colors.bg, style.cardShape)
            .border(1.dp, style.colors.line, style.cardShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), stringResource(label), Modifier.rotate(turn), tint = style.colors.text)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Palette(
    state: ChallengeUiState,
    view: BlockView,
    onEvent: (ChallengeEvent) -> Unit,
    short: Boolean,
    onTools: () -> Unit,
) {
    val colors = LocalStyle.current.colors
    val challenge = state.challenge
    val known = remember(challenge) { learned(challenge) }
    val words = known.map { it.text }.toSet()
    val new = known.filter { it.chapter == challenge.chapter }.map { it.text }.toSet()
    // Lists bring the first calls that stand on a line of their own, such as `push`.
    val calls = Curriculum.position(challenge.chapter) >= Curriculum.position("lists")
    val offers = OFFERS.filter { it.word in words } + listOfNotNull(Offer("name()", "call", "").takeIf { calls })

    @Composable
    fun keys() {
        if (state.toolkit) Key("import ▾", onTools, description = stringResource(R.string.tools_title))
        offers.forEach { offer ->
            Key(
                offer.label,
                {
                    view.selected = false
                    onEvent(ChallengeEvent.BlocksEdited(state.code.addBlock(offer.shape)))
                },
                description = stringResource(R.string.challenge_blocks_add_spoken, offer.label),
                border = if (offer.word in new) colors.hint else colors.line,
            )
        }
    }

    if (short) {
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(GAP)) { keys() }
    } else {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(GAP),
            verticalArrangement = Arrangement.spacedBy(GAP),
        ) { keys() }
    }
}

/** The names the code has made so far, which are what a gap most often needs. */
private fun names(state: ChallengeUiState): List<String> =
    Lexer(state.code.text)
        .lex()
        .tokens
        .filter { it.type == TokenType.IDENT }
        .map { it.text }
        .distinct()
        .filter { it != state.challenge.signature?.name && it !in Hax.builtinNames }

private val TIGHT = setOf("(", ")", "[", "]", ",", ".", "\"")

/** Puts a piece in at the cursor, with the spaces it is usually written with. */
private fun TextFieldValue.piece(piece: String): TextFieldValue {
    val before = text.take(selection.min)
    val space = before.isNotEmpty() && piece !in TIGHT && before.last() !in " ([.\""
    return insert(if (space) " $piece" else piece)
}

private val LAST_PIECE = Regex("""\s*([\p{L}\p{N}_]+|[=!<>]=|.)\s*$""")

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Filling(
    blocks: List<Block>,
    state: ChallengeUiState,
    view: BlockView,
    gap: Part.Gap,
    onEvent: (ChallengeEvent) -> Unit,
    /** Little height, with the keyboard up: the field and the two buttons share a row. */
    short: Boolean,
    fieldOnly: Boolean,
) {
    val style = LocalStyle.current
    val colors = style.colors
    val at = view.open ?: return
    val focus = LocalFocusManager.current
    // What is being typed, spaces and all. The code gets it trimmed, so it is only replaced when they differ.
    var typed by remember(at) { mutableStateOf(TextFieldValue(gap.text, TextRange(gap.text.length))) }
    val draft = if (typed.text.trim() == gap.text) typed else TextFieldValue(gap.text, TextRange(gap.text.length))
    val write = { value: TextFieldValue ->
        typed = value
        if (value.text.trim() != gap.text) onEvent(ChallengeEvent.BlocksEdited(state.code.fill(gap, value.text)))
    }
    val done = {
        focus.clearFocus()
        view.open = null
    }

    val nextLabel = stringResource(R.string.challenge_blocks_next)
    val doneLabel = stringResource(R.string.challenge_blocks_done)
    val hint = stringResource(R.string.challenge_blocks_type)

    @Composable
    fun buttons() {
        Key(nextLabel, {
            val all = blocks.flatMap { block -> block.gaps.mapIndexed { i, g -> GapAt(block.line, i) to g } }
            val here = all.indexOfFirst { it.first == at }
            val round = all.drop(here + 1) + all.take(here)
            val to = round.firstOrNull { it.second.text.isEmpty() } ?: round.firstOrNull()
            if (to != null) {
                view.open = to.first
                onEvent(ChallengeEvent.CursorMoved(to.first.line))
            }
        })
        Key(doneLabel, done, border = colors.accent, color = colors.accent)
    }

    @Composable
    fun field(modifier: Modifier) {
        BasicTextField(
            value = draft,
            onValueChange = write,
            textStyle = codeStyle(),
            cursorBrush = SolidColor(colors.accent),
            singleLine = true,
            // A password keyboard neither capitalises nor corrects what the player types.
            keyboardOptions =
                KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Done,
                ),
            keyboardActions = KeyboardActions(onDone = { done() }),
            modifier = modifier.semantics { contentDescription = hint },
            decorationBox = { field ->
                Box(
                    Modifier
                        .defaultMinSize(minHeight = TOUCH)
                        .background(colors.editor, style.cardShape)
                        .border(1.dp, colors.accent, style.cardShape)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (draft.text.isEmpty()) Text(hint, style = codeStyle().copy(color = colors.muted))
                    field()
                }
            },
        )
    }

    // The field stays where it is in both layouts: moved, it would lose the focus, and with it the
    // keyboard that made the height short.
    if (!short) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(GAP),
            verticalArrangement = Arrangement.spacedBy(GAP),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.challenge_blocks_fill),
                color = colors.muted,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            )
            buttons()
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(GAP), verticalAlignment = Alignment.CenterVertically) {
        field(Modifier.weight(1f))
        if (short) buttons()
    }
    val known = remember(state.challenge) { learned(state.challenge).map { it.text } }
    val names = remember(state.code.text) { names(state) }
    val values = names + listOf("0", "1") + listOf("true", "false").filter { it in known }
    val signs =
        barSymbols(state.challenge).filterNot { it in setOf("=", "+=", "->") } +
            listOfNotNull("%".takeIf { "if" in known }) +
            listOf("and", "or", "not").filter { it in known }
    val erase = stringResource(R.string.challenge_blocks_erase)

    @Composable
    fun keys(
        pieces: List<String>,
        color: Color,
    ) = pieces.forEach { piece -> Key(piece, { write(draft.piece(piece)) }, color = color) }

    @Composable
    fun backspace() {
        Key("⌫", {
            val left = draft.text.replace(LAST_PIECE, "")
            write(TextFieldValue(left, TextRange(left.length)))
        }, description = erase)
    }

    @Composable
    fun row(content: @Composable () -> Unit) =
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(GAP)) { content() }

    if (fieldOnly) return
    if (short) {
        row {
            keys(values, colors.accent)
            backspace()
            keys(signs, colors.text)
        }
    } else {
        row { keys(values, colors.accent) }
        row {
            backspace()
            keys(signs, colors.text)
        }
    }
}
