package codehax.challenge

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import codehax.data.PROGRAM_MAIN
import codehax.data.ProgramInfo
import codehax.design.BottomPanel
import codehax.design.CodeFont
import codehax.design.LocalStyle
import codehax.design.ThemeButton
import codehax.design.ThemeId
import codehax.design.codeSp
import codehax.design.scanlines
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private enum class ProgramSheet { NEW, MENU, RENAME, DELETE }

internal enum class FilesSheet { LIST, NEW, MENU, RENAME, DELETE }

@Composable
internal fun SandboxList(
    programs: List<ProgramInfo>?,
    onEvent: (SandboxEvent) -> Unit,
    onTheme: () -> Unit,
) {
    val style = LocalStyle.current
    var sheet by rememberSaveable { mutableStateOf<ProgramSheet?>(null) }
    var target by rememberSaveable { mutableLongStateOf(0) }
    val asked = programs?.find { it.id == target }
    val close = { sheet = null }

    Surface(Modifier.fillMaxSize().scanlines(style), color = style.colors.bg) {
        Box(Modifier.safeDrawingPadding().imePadding()) {
            val covered = if (sheet != null) Modifier.clearAndSetSemantics {} else Modifier
            Column(Modifier.fillMaxSize().then(covered), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val title = stringResource(R.string.sandbox_title)
                    Text(
                        if (style.id == ThemeId.TERMINAL) "> $title" else title,
                        Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    ThemeButton(onTheme)
                }
                LazyColumn(
                    Modifier
                        .weight(1f)
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (programs == null) return@LazyColumn
                    if (programs.isEmpty()) {
                        item { Empty() }
                        return@LazyColumn
                    }
                    item {
                        Text(
                            stringResource(R.string.sandbox_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = style.colors.muted,
                        )
                    }
                    items(programs, key = { it.id }) { program ->
                        ProgramRow(
                            program,
                            onOpen = { onEvent(SandboxEvent.Open(program.id)) },
                            onMore = {
                                target = program.id
                                sheet = ProgramSheet.MENU
                            },
                        )
                    }
                }
                MainButton(
                    "+ " + stringResource(R.string.sandbox_new),
                    Modifier.widthIn(max = 640.dp).padding(16.dp, 10.dp),
                    enabled = programs != null,
                ) { sheet = ProgramSheet.NEW }
            }
            when (sheet) {
                ProgramSheet.NEW -> NewProgram(programs.orEmpty().map { it.name }, onEvent, close)
                ProgramSheet.MENU ->
                    if (asked != null) {
                        val copy = stringResource(R.string.sandbox_copy_name, asked.name)
                        BottomPanel(asked.name, close) {
                            Choice(stringResource(R.string.sandbox_rename)) { sheet = ProgramSheet.RENAME }
                            Choice(stringResource(R.string.sandbox_copy)) {
                                onEvent(SandboxEvent.Copy(asked.id, copy))
                                close()
                            }
                            Choice(stringResource(R.string.sandbox_delete), style.colors.fail) {
                                sheet = ProgramSheet.DELETE
                            }
                        }
                    }
                ProgramSheet.RENAME ->
                    if (asked != null) {
                        NameSheet(
                            title = stringResource(R.string.sandbox_rename),
                            label = stringResource(R.string.sandbox_name),
                            initial = asked.name,
                            action = stringResource(R.string.sandbox_save),
                            valid = { it.isNotBlank() },
                            onClose = close,
                        ) {
                            onEvent(SandboxEvent.Rename(asked.id, it))
                            close()
                        }
                    }
                ProgramSheet.DELETE ->
                    if (asked != null) {
                        ConfirmDelete(asked.name, close) {
                            onEvent(SandboxEvent.Delete(asked.id))
                            close()
                        }
                    }
                null -> Unit
            }
        }
    }
}

@Composable
private fun Empty() {
    val style = LocalStyle.current
    Column(
        Modifier.fillMaxWidth().padding(top = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("> _", Modifier.clearAndSetSemantics {}, fontFamily = CodeFont, color = style.colors.accent)
        Text(stringResource(R.string.sandbox_empty), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.sandbox_empty_about),
            style = MaterialTheme.typography.bodyMedium,
            color = style.colors.muted,
        )
    }
}

@Composable
private fun ProgramRow(
    program: ProgramInfo,
    onOpen: () -> Unit,
    onMore: () -> Unit,
) {
    val style = LocalStyle.current
    val files = pluralStringResource(R.plurals.sandbox_files, program.files, program.files)
    val zone = ZoneId.systemDefault()
    val edited = Instant.ofEpochMilli(program.editedAt).atZone(zone).toLocalDate()
    val days =
        ChronoUnit.DAYS
            .between(edited, LocalDate.now(zone))
            .toInt()
            .coerceAtLeast(0)
    val ago =
        when (days) {
            0 -> stringResource(R.string.sandbox_today)
            1 -> stringResource(R.string.sandbox_yesterday)
            else -> pluralStringResource(R.plurals.sandbox_days, days, days)
        }
    val more = stringResource(R.string.sandbox_more, program.name)
    Row(
        Modifier
            .fillMaxWidth()
            .background(style.colors.surface, style.cardShape)
            .border(1.dp, style.colors.line, style.cardShape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .selectable(false, role = Role.Button, onClick = onOpen)
                .heightIn(min = 64.dp)
                .padding(12.dp),
        ) {
            Text(program.name, style = MaterialTheme.typography.titleSmall)
            Text("$files · $ago", style = MaterialTheme.typography.bodySmall, color = style.colors.muted)
        }
        IconButton(onMore) {
            Text("⋯", Modifier.semantics { contentDescription = more }, color = style.colors.muted)
        }
    }
}

@Composable
private fun NewProgram(
    taken: List<String>,
    onEvent: (SandboxEvent) -> Unit,
    onClose: () -> Unit,
) {
    val style = LocalStyle.current
    val base = stringResource(R.string.sandbox_default_name)
    val suggested = generateSequence(1) { it + 1 }.map { if (it == 1) base else "$base $it" }.first { it !in taken }
    var name by rememberSaveable { mutableStateOf(suggested) }
    var example by rememberSaveable { mutableStateOf(SandboxExample.BLANK) }
    val spanish = spanish()
    BottomPanel(stringResource(R.string.sandbox_new), onClose) {
        NameField(name, stringResource(R.string.sandbox_name)) { name = it }
        Text(
            stringResource(R.string.sandbox_start_with),
            style = MaterialTheme.typography.titleSmall,
            color = style.colors.muted,
        )
        SandboxExample.entries.forEach {
            val chosen = it == example
            val border =
                BorderStroke(if (chosen) 2.dp else 1.dp, if (chosen) style.colors.accent else style.colors.line)
            Row(
                Modifier
                    .fillMaxWidth()
                    .border(border, style.cardShape)
                    .selectable(chosen, role = Role.RadioButton) { example = it }
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(it.title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(it.about),
                        style = MaterialTheme.typography.bodySmall,
                        color = style.colors.muted,
                    )
                }
                if (chosen) Text("✔", Modifier.clearAndSetSemantics {}, color = style.colors.accent)
            }
        }
        MainButton(stringResource(R.string.sandbox_create), enabled = name.isNotBlank()) {
            onEvent(SandboxEvent.Create(name, example.files(spanish)))
            onClose()
        }
    }
}

/** The list of the open program's files, and what is asked about one of them. */
@Composable
internal fun FileSheets(
    sheet: FilesSheet?,
    target: String,
    editor: ChallengeUiState,
    side: Boolean,
    onSheet: (FilesSheet?, String) -> Unit,
    onEvent: (SandboxEvent) -> Unit,
) {
    val style = LocalStyle.current
    val names = editor.allFiles.map { it.name }
    val close = { onSheet(null, "") }
    when (sheet) {
        FilesSheet.LIST ->
            BottomPanel(stringResource(R.string.challenge_files), close, side) {
                Text(
                    stringResource(R.string.sandbox_files_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = style.colors.muted,
                )
                editor.allFiles.forEach { file ->
                    FileRow(
                        file,
                        open = file.name == editor.file,
                        onOpen = {
                            onEvent(SandboxEvent.Editor(ChallengeEvent.FileSelected(file.name)))
                            close()
                        },
                        onMore = { onSheet(FilesSheet.MENU, file.name) },
                    )
                }
                OutlinedChoice(stringResource(R.string.sandbox_new_file), style.colors.accent) {
                    onSheet(FilesSheet.NEW, "")
                }
            }
        FilesSheet.NEW ->
            NameSheet(
                title = stringResource(R.string.sandbox_new_file),
                label = stringResource(R.string.sandbox_file_name),
                initial = "",
                action = stringResource(R.string.sandbox_create),
                valid = { fileName(it, names) != null },
                rule = stringResource(R.string.sandbox_file_rule),
                side = side,
                onClose = close,
            ) {
                onEvent(SandboxEvent.AddFile(it))
                close()
            }
        FilesSheet.MENU ->
            BottomPanel(target, close, side) {
                Choice(stringResource(R.string.sandbox_rename)) { onSheet(FilesSheet.RENAME, target) }
                Choice(stringResource(R.string.sandbox_delete), style.colors.fail) {
                    onSheet(FilesSheet.DELETE, target)
                }
            }
        FilesSheet.RENAME ->
            NameSheet(
                title = stringResource(R.string.sandbox_rename),
                label = stringResource(R.string.sandbox_file_name),
                initial = target,
                action = stringResource(R.string.sandbox_save),
                valid = { fileName(it, names - target) != null },
                rule = stringResource(R.string.sandbox_file_rule),
                side = side,
                onClose = close,
            ) {
                onEvent(SandboxEvent.RenameFile(target, it))
                close()
            }
        FilesSheet.DELETE ->
            ConfirmDelete(target, close, side) {
                onEvent(SandboxEvent.DeleteFile(target))
                close()
            }
        null -> Unit
    }
}

@Composable
private fun FileRow(
    file: CodeFile,
    open: Boolean,
    onOpen: () -> Unit,
    onMore: () -> Unit,
) {
    val style = LocalStyle.current
    val colors = style.colors
    val main = file.name == PROGRAM_MAIN
    val lines =
        file.code.text
            .trimEnd('\n')
            .count { it == '\n' } + 1
    val more = stringResource(R.string.sandbox_more, file.name)
    val border = BorderStroke(if (open) 2.dp else 1.dp, if (open) colors.accent else colors.line)
    Row(
        Modifier.fillMaxWidth().border(border, style.cardShape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .selectable(open, role = Role.Button, onClick = onOpen)
                .heightIn(min = 56.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(file.name, fontFamily = CodeFont, fontSize = codeSp(14))
            val about = pluralStringResource(R.plurals.challenge_file_lines, lines, lines)
            Text(
                if (main) "$about · " + stringResource(R.string.sandbox_runs_last) else about,
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }
        if (!main) {
            IconButton(onMore) {
                Text("⋯", Modifier.semantics { contentDescription = more }, color = colors.muted)
            }
        }
    }
}

@Composable
private fun NameField(
    value: String,
    label: String,
    onChange: (String) -> Unit,
) {
    val colors = LocalStyle.current.colors
    OutlinedTextField(
        value,
        onChange,
        Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        shape = LocalStyle.current.cardShape,
        colors =
            OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.accent,
                unfocusedBorderColor = colors.line,
                focusedLabelColor = colors.accent,
                unfocusedLabelColor = colors.muted,
                cursorColor = colors.accent,
            ),
    )
}

/** @param rule what a name has to be, said while what is typed will not do */
@Composable
private fun NameSheet(
    title: String,
    label: String,
    initial: String,
    action: String,
    valid: (String) -> Boolean,
    onClose: () -> Unit,
    rule: String? = null,
    side: Boolean = false,
    onDone: (String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial) }
    BottomPanel(title, onClose, side) {
        NameField(name, label) { name = it }
        if (rule != null && name.isNotEmpty() && !valid(name)) {
            Text(rule, color = LocalStyle.current.colors.hint, style = MaterialTheme.typography.bodySmall)
        }
        MainButton(action, enabled = valid(name)) { onDone(name) }
    }
}

@Composable
private fun ConfirmDelete(
    name: String,
    onClose: () -> Unit,
    side: Boolean = false,
    onDelete: () -> Unit,
) {
    val colors = LocalStyle.current.colors
    BottomPanel(stringResource(R.string.sandbox_delete_question, name), onClose, side) {
        Text(
            stringResource(R.string.sandbox_delete_about),
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
        )
        OutlinedChoice(stringResource(R.string.sandbox_keep), colors.accent, onClick = onClose)
        OutlinedChoice(stringResource(R.string.sandbox_delete), colors.fail, onClick = onDelete)
    }
}

@Composable
private fun MainButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val style = LocalStyle.current
    Button(
        onClick,
        modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
        enabled = enabled,
        shape = style.buttonShape,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = style.colors.accent,
                contentColor = style.colors.onAccent,
                disabledContainerColor = style.colors.surface,
                disabledContentColor = style.colors.muted,
            ),
    ) { Text(text) }
}

@Composable
private fun OutlinedChoice(
    text: String,
    color: Color,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick,
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
        shape = LocalStyle.current.buttonShape,
        border = BorderStroke(1.dp, color),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
    ) { Text(text) }
}

@Composable
private fun Choice(
    text: String,
    color: Color = LocalStyle.current.colors.text,
    onClick: () -> Unit,
) = OutlinedChoice(text, color, onClick)
