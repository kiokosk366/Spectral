package dev.monoide

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.input.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import java.util.concurrent.Executors

private val Bg = Color(0xFF090A0C)
private val Panel = Color(0xFF111216)
private val Stroke = Color(0xFF282B32)
private val Muted = Color(0xFF858995)
private val White = Color(0xFFF2F3F5)
private val Blue = Color(0xFF83B4FF)
private val Gold = Color(0xFFE8C98A)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Python.isStarted()) Python.start(AndroidPlatform(this))
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize(), color = Bg) { IdeScreen(this) } } }
    }
}

private enum class Tab { EDITOR, CONSOLE }

@Composable
private fun IdeScreen(context: Context) {
    var code by remember { mutableStateOf("print(\"Hello, World!\")\nprint(\"Python is awesome.\")\n") }
    var console by remember { mutableStateOf("Ready. Run your Python file to see output here.") }
    var title by remember { mutableStateOf("Hello, World!") }
    var subtitle by remember { mutableStateOf("Python is awesome.") }
    var tab by remember { mutableStateOf(Tab.EDITOR) }
    var panelWeight by remember { mutableFloatStateOf(0.53f) }
    var running by remember { mutableStateOf(false) }
    var fileName by remember { mutableStateOf("main.py") }
    var menu by remember { mutableStateOf(false) }
    val undo = remember { mutableStateListOf<String>() }
    val redo = remember { mutableStateListOf<String>() }
    val worker = remember { Executors.newSingleThreadExecutor() }
    val main = remember { Handler(Looper.getMainLooper()) }

    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let {
            runCatching { context.contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> r.readText() } ?: error("Cannot read file") }
                .onSuccess { text ->
                    undo.clear(); redo.clear(); code = text
                    fileName = it.lastPathSegment?.substringAfterLast('/')?.takeIf { n -> n.endsWith(".py") } ?: "opened.py"
                    console = "Opened $fileName"
                }.onFailure { console = "Open failed: ${it.message}" }
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-python")) { uri: Uri? ->
        uri?.let {
            runCatching { context.contentResolver.openOutputStream(it)?.bufferedWriter()?.use { w -> w.write(code) } ?: error("Cannot save file") }
                .onSuccess { console = "Saved $fileName" }.onFailure { console = "Save failed: ${it.message}" }
        }
    }
    DisposableEffect(Unit) { onDispose { worker.shutdown() } }

    Column(Modifier.fillMaxSize().background(Bg).padding(horizontal = 10.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().height(62.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clip(RoundedCornerShape(18.dp)).background(Panel).border(1.dp, Stroke, RoundedCornerShape(18.dp)).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(fileName, color = White, fontSize = 18.sp)
                Text("  ⌄", color = Muted, fontSize = 20.sp)
            }
            Spacer(Modifier.width(10.dp))
            Row(Modifier.clip(RoundedCornerShape(18.dp)).background(Panel).padding(10.dp)) {
                Text("↶", color = if (undo.isEmpty()) Muted else White, fontSize = 25.sp,
                    modifier = Modifier.clickable(enabled = undo.isNotEmpty()) { redo.add(code); code = undo.removeAt(undo.lastIndex) }.padding(horizontal = 5.dp))
                Text("↷", color = if (redo.isEmpty()) Muted else White, fontSize = 25.sp,
                    modifier = Modifier.clickable(enabled = redo.isNotEmpty()) { undo.add(code); code = redo.removeAt(redo.lastIndex) }.padding(horizontal = 5.dp))
            }
            Spacer(Modifier.weight(1f))
            HeaderButton("▶") {
                if (!running) {
                    running = true
                    val snapshot = code
                    worker.execute {
                        val result = runCatching { runPython(snapshot) }.getOrElse { "Execution error:\n${it.message}" }
                        main.post {
                            console = result.ifBlank { "Process finished with exit code 0." }
                            val lines = result.lines().filter { it.isNotBlank() }
                            if (lines.isNotEmpty()) {
                                title = lines.first().take(45)
                                subtitle = lines.getOrNull(1)?.take(70) ?: "Python executed successfully."
                            }
                            running = false
                        }
                    }
                }
            }
            Spacer(Modifier.width(9.dp))
            Box {
                HeaderButton("⋮") { menu = true }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Open Python file") }, onClick = { menu = false; open.launch(arrayOf("text/*", "application/octet-stream")) })
                    DropdownMenuItem(text = { Text("Save as…") }, onClick = { menu = false; save.launch(fileName) })
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Panel)
            .border(1.dp, Stroke, RoundedCornerShape(26.dp)).padding(20.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (running) "🟢 Running..." else "Preview", color = Muted)
                Text("⤢", color = Muted, fontSize = 24.sp)
            }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, color = White, fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Text(subtitle, color = Muted, fontSize = 19.sp, textAlign = TextAlign.Center)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().weight(panelWeight).clip(RoundedCornerShape(27.dp)).background(Panel)
            .border(1.dp, Stroke, RoundedCornerShape(27.dp))) {
            Box(Modifier.fillMaxWidth().height(18.dp).pointerInput(Unit) {
                detectDragGestures { c, d -> c.consume(); panelWeight = (panelWeight - d.y / size.height * 0.7f).coerceIn(0.22f, 0.78f) }
            }, contentAlignment = Alignment.Center) {
                Box(Modifier.width(70.dp).height(5.dp).clip(CircleShape).background(Color(0xFF777A84)))
            }
            Row(Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                TabButton("</>", "Editor", tab == Tab.EDITOR) { tab = Tab.EDITOR }
                Spacer(Modifier.width(18.dp))
                TabButton(">_", "Console", tab == Tab.CONSOLE) { tab = Tab.CONSOLE }
                Spacer(Modifier.weight(1f))
                Text("×", color = Muted, fontSize = 29.sp, modifier = Modifier.clickable { panelWeight = 0.22f })
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(Stroke))
            if (tab == Tab.EDITOR) {
                Editor(code, onCode = { changed ->
                    if (changed != code) {
                        undo.add(code); if (undo.size > 100) undo.removeAt(0)
                        redo.clear(); code = changed
                    }
                }, Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp, bottom = 10.dp))
            } else {
                Text(console, Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
                    color = White, fontFamily = FontFamily.Monospace, fontSize = 14.sp, lineHeight = 22.sp)
            }
        }
    }
}

@Composable
private fun HeaderButton(label: String, onClick: () -> Unit) {
    Box(Modifier.size(62.dp).clip(RoundedCornerShape(19.dp)).background(Panel)
        .border(1.dp, Stroke, RoundedCornerShape(19.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = White, fontSize = 25.sp)
    }
}

@Composable
private fun TabButton(icon: String, label: String, selected: Boolean, onClick: () -> Unit) {
    Column(Modifier.width(110.dp).fillMaxHeight().clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(icon, color = if (selected) White else Muted, fontSize = 19.sp)
            Spacer(Modifier.width(8.dp))
            Text(label, color = if (selected) White else Muted, fontSize = 17.sp)
        }
        Spacer(Modifier.height(9.dp))
        Box(Modifier.fillMaxWidth().height(2.dp).background(if (selected) White else Color.Transparent))
    }
}


@Composable
private fun Editor(value: String, onCode: (String) -> Unit, modifier: Modifier) {
    var field by remember { mutableStateOf(TextFieldValue(value, selection = TextRange(value.length))) }
    val scroll = rememberScrollState()

    // Sync external changes (opening a file, undo/redo) without resetting the cursor
    // on ordinary keystrokes.
    LaunchedEffect(value) {
        if (field.text != value) {
            val cursor = field.selection.start.coerceIn(0, value.length)
            field = TextFieldValue(value, selection = TextRange(cursor))
        }
    }

    val candidates = remember(field.text, field.selection) {
        pythonCompletions(field.text, field.selection.start)
    }

    Column(modifier) {
        if (candidates.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 56.dp, end = 8.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                candidates.forEach { candidate ->
                    Text(
                        candidate.label,
                        color = Blue,
                        fontSize = 12.sp,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1A1C21))
                            .clickable {
                                val replacement = replaceCompletion(field, candidate)
                                field = replacement
                                onCode(replacement.text)
                            }
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Row(Modifier.weight(1f)) {
            val lineCount = field.text.count { it == '\n' } + 1
            Column(
                Modifier.width(54.dp).verticalScroll(scroll),
                horizontalAlignment = Alignment.End
            ) {
                repeat(lineCount) { index ->
                    Text(
                        "${index + 1}",
                        color = Muted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(end = 12.dp, bottom = 8.dp)
                    )
                }
            }

            BasicTextField(
                value = field,
                onValueChange = { incoming ->
                    val adjusted = applyEditorTypingRules(field, incoming)
                    field = adjusted
                    onCode(adjusted.text)
                },
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                textStyle = TextStyle(
                    color = White,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 15.sp,
                    lineHeight = 27.sp
                ),
                cursorBrush = SolidColor(White),
                visualTransformation = PythonHighlight,
                keyboardOptions = KeyboardOptions(autoCorrect = false, capitalization = KeyboardCapitalization.None),
                decorationBox = { inner ->
                    Box {
                        if (field.text.isEmpty()) {
                            Text("Write Python here…", color = Muted, fontFamily = FontFamily.Monospace)
                        }
                        inner()
                    }
                }
            )
        }
    }
}

private data class Completion(
    val label: String,
    val start: Int,
    val end: Int
)

private fun pythonCompletions(text: String, cursor: Int): List<Completion> {
    val safeCursor = cursor.coerceIn(0, text.length)
    val prefix = text.substring(0, safeCursor)
    val token = Regex("[A-Za-z_][A-Za-z0-9_]*$")
        .find(prefix)?.value ?: return emptyList()
    if (token.length < 1) return emptyList()

    val tokenStart = safeCursor - token.length
    val builtins = listOf(
        "abs", "all", "any", "bool", "dict", "enumerate", "filter", "float",
        "input", "int", "isinstance", "len", "list", "map", "max", "min",
        "open", "print", "range", "repr", "reversed", "round", "set", "sorted",
        "str", "sum", "tuple", "type", "zip"
    )
    val keywords = listOf(
        "and", "as", "assert", "async", "await", "break", "class", "continue",
        "def", "del", "elif", "else", "except", "False", "finally", "for",
        "from", "global", "if", "import", "in", "is", "lambda", "nonlocal",
        "not", "or", "pass", "raise", "return", "True", "try", "while",
        "with", "yield", "None"
    )

    // Lightweight local symbol discovery: function/class declarations, assignments,
    // and imported names are offered alongside Python's common built-ins.
    val localSymbols = buildSet {
        Regex("""(?m)^\s*(?:async\s+)?def\s+([A-Za-z_]\w*)""").findAll(text).forEach { add(it.groupValues[1]) }
        Regex("""(?m)^\s*class\s+([A-Za-z_]\w*)""").findAll(text).forEach { add(it.groupValues[1]) }
        Regex("""(?m)^\s*([A-Za-z_]\w*)\s*(?::[^=\n]+)?=""").findAll(text).forEach { add(it.groupValues[1]) }
        Regex("""(?m)^\s*import\s+([A-Za-z_]\w*)""").findAll(text).forEach { add(it.groupValues[1]) }
        Regex("""(?m)^\s*from\s+\S+\s+import\s+([A-Za-z_]\w*)""").findAll(text).forEach { add(it.groupValues[1]) }
    }

    return (localSymbols + builtins + keywords)
        .asSequence()
        .filter { it.startsWith(token) && it != token }
        .distinct()
        .sortedWith(compareBy<String>({ if (it in localSymbols) 0 else if (it in builtins) 1 else 2 }, { it }))
        .take(5)
        .map { Completion(it, tokenStart, safeCursor) }
        .toList()
}

private fun replaceCompletion(
    current: TextFieldValue,
    completion: Completion
): TextFieldValue {
    val updated = buildString {
        append(current.text.substring(0, completion.start))
        append(completion.label)
        append(current.text.substring(completion.end))
    }
    val cursor = completion.start + completion.label.length
    return TextFieldValue(updated, selection = TextRange(cursor))
}

private fun applyEditorTypingRules(
    old: TextFieldValue,
    incoming: TextFieldValue
): TextFieldValue {
    val inserted = incoming.text.length - (old.text.length - old.selection.length)
    if (inserted <= 0 || incoming.selection.collapsed.not()) return incoming

    val cursor = incoming.selection.start.coerceIn(0, incoming.text.length)
    val before = incoming.text.substring(0, cursor)
    val after = incoming.text.substring(cursor)

    // Auto-close common paired delimiters when a single opener is typed.
    val opener = before.lastOrNull()
    val closer = when (opener) {
        '(' -> ')'
        '[' -> ']'
        '{' -> '}'
        '"' -> '"'
        '\'' -> '\''
        else -> null
    }
    if (closer != null && after.firstOrNull() != closer && inserted == 1) {
        val updated = before + closer + after
        return TextFieldValue(updated, selection = TextRange(cursor))
    }

    // Enter preserves the current line's indentation and adds one level after ':'.
    if (incoming.text.count { it == '\n' } > old.text.count { it == '\n' }) {
        val lineStart = old.text.lastIndexOf('\n', old.selection.start - 1) + 1
        val linePrefix = old.text.substring(lineStart, old.selection.start.coerceIn(lineStart, old.text.length))
        val indent = linePrefix.takeWhile { it == ' ' || it == '\t' }
        val extra = if (linePrefix.trimEnd().endsWith(":")) "    " else ""
        val insertedNewlinePosition = before.lastIndexOf('\n')
        if (insertedNewlinePosition >= 0) {
            val indentation = indent + extra
            val updated = before + indentation + after
            return TextFieldValue(updated, selection = TextRange(before.length + indentation.length))
        }
    }
    return incoming
}

private val PythonHighlight = VisualTransformation { text ->
    val s = text.text
    val styled = buildAnnotatedString {
        append(s)
        val rules = listOf(
            Regex("#[^\\n]*") to Color(0xFF7D8791),
            Regex("\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'") to Gold,
            Regex("\\b(def|class|return|if|elif|else|for|while|in|import|from|as|try|except|finally|with|lambda|pass|break|continue|and|or|not|is|None|True|False)\\b") to Blue,
            Regex("\\b\\d+(?:\\.\\d+)?\\b") to Color(0xFFB9A0E8),
            Regex("\\b(print|input|len|range|str|int|float|list|dict|set|tuple|open|enumerate|zip)\\b(?=\\s*\\()") to Color(0xFF8FD4C1)
        )
        rules.forEach { (regex, color) ->
            regex.findAll(s).forEach { m -> addStyle(SpanStyle(color = color), m.range.first, m.range.last + 1) }
        }
    }
    TransformedText(styled, OffsetMapping.Identity)
}

private fun runPython(source: String): String {
    return Python.getInstance().getModule("runner").callAttr("run", source).toString()
}
