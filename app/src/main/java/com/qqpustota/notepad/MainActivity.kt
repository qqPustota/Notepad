package com.qqpustota.notepad

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NotepadApp(intent) }
    }
}

private data class Snapshot(val text: String)
private data class EditorTab(
    val id: Int,
    var text: String = "",
    var savedText: String = "",
    var title: String = "Безымянный",
    var uri: Uri? = null,
    var encoding: String = "UTF-8",
    var savedEncoding: String = "UTF-8",
    val undo: MutableList<Snapshot> = mutableListOf(),
    val redo: MutableList<Snapshot> = mutableListOf()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotepadApp(incoming: Intent?) {
    val context = LocalContext.current
    var editorValue by remember { mutableStateOf(TextFieldValue("")) }
    val text = editorValue.text
    val editorFocusRequester = remember { FocusRequester() }
    var savedText by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("Безымянный") }
    var currentUri by remember { mutableStateOf<Uri?>(null) }
    var encoding by remember { mutableStateOf("UTF-8") }
    var savedEncoding by remember { mutableStateOf("UTF-8") }
    var pendingNewDocument by remember { mutableStateOf(false) }
    var fontSize by remember { mutableIntStateOf(16) }
    var wordWrap by remember { mutableStateOf(true) }
    var showLineNumbers by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var createDialog by remember { mutableStateOf(false) }
    var fileName by remember { mutableStateOf("Новый документ.txt") }
    var searchDialog by remember { mutableStateOf(false) }
    var replaceMode by remember { mutableStateOf(false) }
    var searchText by remember { mutableStateOf("") }
    var replaceText by remember { mutableStateOf("") }
    var gotoDialog by remember { mutableStateOf(false) }
    var gotoLine by remember { mutableStateOf("1") }
    var statusDialog by remember { mutableStateOf(false) }
    var encodingDialog by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    val undo = remember { mutableStateListOf<Snapshot>() }
    val redo = remember { mutableStateListOf<Snapshot>() }
    var lastIncomingHandled by remember { mutableStateOf(false) }
    var nextTabId by remember { mutableIntStateOf(1) }
    val tabs = remember { mutableStateListOf(EditorTab(0)) }
    var activeTabId by remember { mutableIntStateOf(0) }
    fun storeActiveTab() {
        val tab = tabs.firstOrNull { it.id == activeTabId } ?: return
        tab.text = text; tab.savedText = savedText; tab.title = title
        tab.uri = currentUri; tab.encoding = encoding; tab.savedEncoding = savedEncoding
        tab.undo.clear(); tab.undo.addAll(undo)
        tab.redo.clear(); tab.redo.addAll(redo)
    }
    fun activateTab(id: Int) {
        storeActiveTab()
        val tab = tabs.firstOrNull { it.id == id } ?: return
        activeTabId = id
        editorValue = TextFieldValue(tab.text); savedText = tab.savedText
        title = tab.title; currentUri = tab.uri
        encoding = tab.encoding; savedEncoding = tab.savedEncoding
        undo.clear(); undo.addAll(tab.undo)
        redo.clear(); redo.addAll(tab.redo)
    }
    fun addTab() {
        storeActiveTab()
        val tab = EditorTab(id = nextTabId++)
        tabs.add(tab); activeTabId = tab.id
        editorValue = TextFieldValue(""); savedText = ""; title = "Безымянный"
        currentUri = null; encoding = "UTF-8"; savedEncoding = "UTF-8"
        undo.clear(); redo.clear()
    }
    fun closeTab(id: Int) {
        val index = tabs.indexOfFirst { it.id == id }
        if (index < 0 || tabs.size <= 1) return
        if (id == activeTabId) storeActiveTab()
        tabs.removeAt(index)
        if (id == activeTabId) {
            val next = tabs[index.coerceAtMost(tabs.lastIndex)]
            activeTabId = next.id
            editorValue = TextFieldValue(next.text); savedText = next.savedText
            title = next.title; currentUri = next.uri
            encoding = next.encoding; savedEncoding = next.savedEncoding
            undo.clear(); undo.addAll(next.undo)
            redo.clear(); redo.addAll(next.redo)
        }
    }
    LaunchedEffect(text, savedText, title, currentUri, encoding, savedEncoding) { storeActiveTab() }
    val dirty = text != savedText || encoding != savedEncoding
    var discardDialog by remember { mutableStateOf(false) }
    var pendingDiscardAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun requestDiscard(action: () -> Unit) {
        if (dirty) { pendingDiscardAction = action; discardDialog = true } else action()
    }

    fun pushUndo() {
        if (undo.lastOrNull()?.text != text) {
            undo.add(Snapshot(text))
            if (undo.size > 100) undo.removeAt(0)
            redo.clear()
        }
    }
    fun openUri(uri: Uri) {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                input.copyTo(out)
                out.toByteArray()
            } ?: error("Не удалось прочитать файл")
            val decoded = when {
                bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> {
                    encoding = "UTF-16 LE"; String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16LE)
                }
                bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> {
                    encoding = "UTF-16 BE"; String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
                }
                bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() -> {
                    encoding = "UTF-8"; String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8)
                }
                else -> {
                    val evenNuls = bytes.indices.count { it % 2 == 0 && bytes[it] == 0.toByte() }
                    val oddNuls = bytes.indices.count { it % 2 == 1 && bytes[it] == 0.toByte() }
                    if (bytes.size > 8 && (evenNuls + oddNuls) > bytes.size / 8) {
                        if (oddNuls > evenNuls) {
                            encoding = "UTF-16 LE"; String(bytes, StandardCharsets.UTF_16LE)
                        } else {
                            encoding = "UTF-16 BE"; String(bytes, StandardCharsets.UTF_16BE)
                        }
                    } else {
                        if (bytes.any { it == 0.toByte() }) error("Файл содержит бинарные данные и не похож на обычный текст.")
                        try {
                            val decoder = StandardCharsets.UTF_8.newDecoder()
                                .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                                .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                            encoding = "UTF-8"
                            decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString()
                        } catch (_: Exception) {
                            error("Файл не является корректным UTF-8. Поддерживаются UTF-8 и UTF-16 LE/BE.")
                        }
                    }
                }
            }
            editorValue = TextFieldValue(decoded)
            savedText = decoded
            currentUri = uri
            savedEncoding = encoding
            title = uri.lastPathSegment?.substringAfterLast('/') ?: "Документ"
            undo.clear(); redo.clear()
        } catch (e: Exception) { notice = "Не удалось открыть файл: ${e.message}" }
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } catch (_: Exception) {}
            openUri(uri)
        }
    }
    fun encodedBytes(): ByteArray = when (encoding) {
        "UTF-16 LE" -> text.toByteArray(StandardCharsets.UTF_16LE).let { byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + it }
        "UTF-16 BE" -> text.toByteArray(StandardCharsets.UTF_16BE).let { byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + it }
        else -> text.toByteArray(StandardCharsets.UTF_8)
    }
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            val creatingNew = pendingNewDocument
            try {
                val output = context.contentResolver.openOutputStream(uri, "wt") ?: error("Не удалось открыть файл для записи")
                output.use { it.write(if (creatingNew) ByteArray(0) else encodedBytes()) }
                if (creatingNew) {
                    editorValue = TextFieldValue("")
                    savedText = ""
                    encoding = "UTF-8"
                    savedEncoding = "UTF-8"
                    undo.clear(); redo.clear()
                    title = fileName
                } else {
                    savedText = text
                    savedEncoding = encoding
                    title = uri.lastPathSegment?.substringAfterLast('/') ?: fileName
                }
                currentUri = uri
                pendingNewDocument = false
                notice = "Файл сохранён"
            } catch (e: Exception) {
                pendingNewDocument = false
                notice = "Ошибка сохранения: ${e.message}"
            }
        } else {
            pendingNewDocument = false
        }
    }
    fun printCurrentDocument() {
        try {
            val printTitle = title.ifBlank { "Notepad" }
            val escaped = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            val html = """
                <!doctype html>
                <html><head><meta charset="utf-8"><style>
                @page { margin: 18mm; }
                body { font-family: monospace; font-size: 11pt; color: #111; }
                pre { white-space: pre-wrap; overflow-wrap: anywhere; }
                </style></head><body><pre>$escaped</pre></body></html>
            """.trimIndent()
            val webView = WebView(context)
            webView.settings.javaScriptEnabled = false
            webView.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    val manager = context.getSystemService(android.content.Context.PRINT_SERVICE) as PrintManager
                    manager.print(printTitle, view.createPrintDocumentAdapter(printTitle), PrintAttributes.Builder().build())
                }
            }
            webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
        } catch (e: Exception) {
            notice = "Не удалось открыть печать: ${e.message}"
        }
    }

    fun saveCurrent() {
        val uri = currentUri
        if (uri == null) saveLauncher.launch(if (title.contains('.')) title else "$title.txt")
        else try {
            val output = context.contentResolver.openOutputStream(uri, "wt") ?: error("Не удалось открыть файл для записи")
            output.use { it.write(encodedBytes()) }
            savedText = text; savedEncoding = encoding; notice = "Файл сохранён"
        } catch (e: Exception) { notice = "Ошибка сохранения: ${e.message}" }
    }
    LaunchedEffect(incoming) {
        if (!lastIncomingHandled && incoming != null) {
            lastIncomingHandled = true
            when (incoming.action) {
                Intent.ACTION_VIEW, Intent.ACTION_EDIT -> incoming.data?.let { openUri(it) }
                Intent.ACTION_SEND -> {
                    @Suppress("DEPRECATION")
                    val shared: Uri? = if (android.os.Build.VERSION.SDK_INT >= 33) {
                        incoming.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    } else {
                        incoming.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
                    }
                    if (shared != null) openUri(shared) else {
                        editorValue = TextFieldValue(incoming.getStringExtra(Intent.EXTRA_TEXT).orEmpty())
                        savedText = ""
                        currentUri = null
                        title = "Безымянный"
                        undo.clear(); redo.clear()
                    }
                }
            }
        }
    }

    MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF0067C0), surface = Color(0xFFF8F9FB))) {
        Scaffold(
            modifier = Modifier.onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.isCtrlPressed) {
                    when (event.key) {
                        Key.N -> { requestDiscard { fileName = "Новый документ.txt"; createDialog = true }; true }
                        Key.O -> { requestDiscard { openLauncher.launch(arrayOf("*/*")) }; true }
                        Key.S -> { saveCurrent(); true }
                        Key.P -> { printCurrentDocument(); true }
                        Key.A -> { editorValue = editorValue.copy(selection = TextRange(0, text.length)); editorFocusRequester.requestFocus(); true }
                        Key.F -> { replaceMode = false; searchDialog = true; true }
                        Key.H -> { replaceMode = true; searchDialog = true; true }
                        Key.Z -> { if (undo.isNotEmpty()) { redo.add(Snapshot(text)); editorValue = TextFieldValue(undo.removeAt(undo.lastIndex).text) }; true }
                        Key.Y -> { if (redo.isNotEmpty()) { undo.add(Snapshot(text)); editorValue = TextFieldValue(redo.removeAt(redo.lastIndex).text) }; true }
                        Key.Equals -> { fontSize = (fontSize + 1).coerceAtMost(36); true }
                        Key.Minus -> { fontSize = (fontSize - 1).coerceAtLeast(10); true }
                        else -> false
                    }
                } else false
            },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Image(painterResource(R.drawable.ic_launcher_user), contentDescription = "Notepad", modifier = Modifier.size(28.dp))
                                Column {
                                    Text(title + if (dirty) " *" else "", fontSize = 17.sp)
                                    Text("Блокнот", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { requestDiscard { fileName = "Новый документ.txt"; createDialog = true } }) { Icon(Icons.Default.Add, "Создать") }
                        IconButton(onClick = { requestDiscard { openLauncher.launch(arrayOf("*/*")) } }) { Icon(Icons.Default.FolderOpen, "Открыть") }
                        IconButton(onClick = { saveCurrent() }) { Icon(Icons.Default.Save, "Сохранить") }
                        Box {
                            IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, "Меню") }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(text = { Text("Сохранить как…") }, onClick = { menuOpen = false; fileName = if (title.contains('.')) title else "$title.txt"; saveLauncher.launch(fileName) }, leadingIcon = { Icon(Icons.Default.SaveAs, null) })
                                HorizontalDivider()
                                DropdownMenuItem(text = { Text("Печать…") }, onClick = { menuOpen = false; printCurrentDocument() }, leadingIcon = { Icon(Icons.Default.Print, null) })
                                DropdownMenuItem(text = { Text("Найти…") }, onClick = { menuOpen = false; replaceMode = false; searchDialog = true }, leadingIcon = { Icon(Icons.Default.Search, null) })
                                DropdownMenuItem(text = { Text("Заменить…") }, onClick = { menuOpen = false; replaceMode = true; searchDialog = true }, leadingIcon = { Icon(Icons.Default.FindReplace, null) })
                                DropdownMenuItem(text = { Text("Перейти к строке…") }, onClick = { menuOpen = false; gotoDialog = true })
                                HorizontalDivider()
                                DropdownMenuItem(text = { Text(if (wordWrap) "Отключить перенос строк" else "Включить перенос строк") }, onClick = { wordWrap = !wordWrap; menuOpen = false })
                                DropdownMenuItem(text = { Text(if (showLineNumbers) "Скрыть номера строк" else "Показать номера строк") }, onClick = { showLineNumbers = !showLineNumbers; menuOpen = false })
                                DropdownMenuItem(text = { Text("Кодировка: $encoding") }, onClick = { menuOpen = false; encodingDialog = true })
                                DropdownMenuItem(text = { Text("Статистика документа") }, onClick = { menuOpen = false; statusDialog = true })
                            }
                        }
                    }
                )
            },
            bottomBar = {
                Row(Modifier.fillMaxWidth().background(Color(0xFFE9EDF2)).padding(horizontal = 12.dp, vertical = 7.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Строка ${text.substring(0, editorValue.selection.start.coerceIn(0, text.length)).count { it == '\n' } + 1}  •  ${text.substring(0, editorValue.selection.start.coerceIn(0, text.length)).substringAfterLast('\n').length + 1}  •  ${text.length} символов", fontSize = 11.sp, color = Color.DarkGray)
                    Text("$encoding  •  Android", fontSize = 11.sp, color = Color.DarkGray)
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).background(Color.White)) {
                Row(
                    Modifier.fillMaxWidth().background(Color(0xFFE7EBF0)).horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEach { tab ->
                        val selected = tab.id == activeTabId
                        val tabDirty = if (tab.id == activeTabId) dirty else tab.text != tab.savedText || tab.encoding != tab.savedEncoding
                        val tabTitle = if (tab.id == activeTabId) title else tab.title
                        Surface(
                            color = if (selected) Color.White else Color.Transparent,
                            shape = MaterialTheme.shapes.small,
                            onClick = { if (!selected) activateTab(tab.id) },
                            modifier = Modifier.padding(end = 4.dp)
                        ) {
                            Row(
                                Modifier.widthIn(min = 104.dp, max = 210.dp).padding(start = 10.dp, end = 2.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    (if (tabDirty) "● " else "") + tabTitle,
                                    modifier = Modifier.weight(1f, fill = false),
                                    maxLines = 1,
                                    fontSize = 12.sp,
                                    color = if (selected) Color(0xFF202124) else Color(0xFF555B64)
                                )
                                IconButton(onClick = {
                                    if (tabs.size > 1) {
                                        if (tabDirty || (tab.id == activeTabId && dirty)) {
                                            pendingDiscardAction = { closeTab(tab.id) }
                                            discardDialog = true
                                        } else closeTab(tab.id)
                                    }
                                }, enabled = tabs.size > 1, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Close, "Закрыть вкладку", modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }
                    IconButton(onClick = { addTab() }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Add, "Новая вкладка")
                    }
                }
                Row(Modifier.fillMaxWidth().background(Color(0xFFF2F4F7)).padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (undo.isNotEmpty()) { redo.add(Snapshot(text)); editorValue = TextFieldValue(undo.removeAt(undo.lastIndex).text) } }, enabled = undo.isNotEmpty()) { Icon(Icons.Default.Undo, "Отменить") }
                    IconButton(onClick = { if (redo.isNotEmpty()) { undo.add(Snapshot(text)); editorValue = TextFieldValue(redo.removeAt(redo.lastIndex).text) } }, enabled = redo.isNotEmpty()) { Icon(Icons.Default.Redo, "Повторить") }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { fontSize = (fontSize - 1).coerceAtLeast(10) }) { Icon(Icons.Default.Remove, "Уменьшить") }
                    Text("$fontSize", fontSize = 12.sp)
                    IconButton(onClick = { fontSize = (fontSize + 1).coerceAtMost(36) }) { Icon(Icons.Default.Add, "Увеличить") }
                }
                Row(Modifier.fillMaxSize()) {
                    if (showLineNumbers) {
                        val count = text.count { it == '\n' } + 1
                        Column(Modifier.background(Color(0xFFF7F8FA)).padding(horizontal = 7.dp, vertical = 10.dp)) {
                            (1..count.coerceAtMost(5000)).forEach { Text("$it", color = Color.LightGray, fontSize = fontSize.sp, lineHeight = (fontSize + 6).sp) }
                        }
                    }
                    BasicTextField(
                        value = editorValue,
                        onValueChange = { newValue: TextFieldValue -> pushUndo(); editorValue = newValue },
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp).focusRequester(editorFocusRequester)
                            .verticalScroll(rememberScrollState())
                            .then(if (!wordWrap) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
                        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = fontSize.sp, lineHeight = (fontSize + 6).sp, color = Color(0xFF202124)),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        decorationBox = { inner ->
                            Box {
                                if (text.isEmpty()) Text("Начните вводить текст…", color = Color.LightGray, fontSize = fontSize.sp)
                                inner()
                            }
                        }
                    )
                }
            }
        }
    }

    if (discardDialog) AlertDialog(
        onDismissRequest = { discardDialog = false; pendingDiscardAction = null },
        title = { Text("Несохранённые изменения") },
        text = { Text("В документе есть несохранённые изменения. Продолжить без сохранения?") },
        confirmButton = { TextButton(onClick = {
            discardDialog = false
            val action = pendingDiscardAction
            pendingDiscardAction = null
            action?.invoke()
        }) { Text("Не сохранять") } },
        dismissButton = { TextButton(onClick = { discardDialog = false; pendingDiscardAction = null }) { Text("Отмена") } }
    )

    if (createDialog) AlertDialog(
        onDismissRequest = { createDialog = false },
        title = { Text("Создать текстовый файл") },
        text = {
            Column {
                Text("Имя файла и расширение", fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = fileName, onValueChange = { fileName = it }, singleLine = true, placeholder = { Text("Новый документ.txt") })
                Text("Расширение можно изменить прямо в имени файла.", fontSize = 11.sp, color = Color.Gray)
            }
        },
        confirmButton = { TextButton(onClick = {
            val name = fileName.trim().ifBlank { "Новый документ.txt" }
            pendingNewDocument = true
            createDialog = false
            saveLauncher.launch(name)
        }) { Text("Создать и сохранить") } },
        dismissButton = { TextButton(onClick = { createDialog = false }) { Text("Отмена") } }
    )

    if (searchDialog) AlertDialog(
        onDismissRequest = { searchDialog = false },
        title = { Text(if (replaceMode) "Найти и заменить" else "Найти") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = searchText, onValueChange = { searchText = it }, label = { Text("Найти") }, singleLine = true)
                if (replaceMode) OutlinedTextField(value = replaceText, onValueChange = { replaceText = it }, label = { Text("Заменить на") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (searchText.isNotEmpty()) {
                    if (replaceMode) { pushUndo(); editorValue = TextFieldValue(text.replace(searchText, replaceText)) }
                    else {
                        val index = text.indexOf(searchText)
                        val count = Regex(Regex.escape(searchText)).findAll(text).count()
                        if (index >= 0) {
                            editorValue = editorValue.copy(selection = TextRange(index, index + searchText.length))
                            notice = "Найдено совпадений: $count. Выделено первое совпадение."
                            editorFocusRequester.requestFocus()
                        } else notice = "Совпадений не найдено"
                    }
                }
                searchDialog = false
            }) { Text(if (replaceMode) "Заменить все" else "Найти") }
        },
        dismissButton = { TextButton(onClick = { searchDialog = false }) { Text("Закрыть") } }
    )

    if (gotoDialog) AlertDialog(
        onDismissRequest = { gotoDialog = false },
        title = { Text("Перейти к строке") },
        text = { OutlinedTextField(value = gotoLine, onValueChange = { gotoLine = it.filter(Char::isDigit) }, label = { Text("Номер строки") }, singleLine = true) },
        confirmButton = { TextButton(onClick = {
            val lines = text.split('\n')
            val n = (gotoLine.toIntOrNull() ?: 1).coerceIn(1, lines.size)
            val pos = lines.take(n - 1).sumOf { it.length + 1 }.coerceAtMost(text.length)
            editorValue = editorValue.copy(selection = TextRange(pos))
            gotoDialog = false
            editorFocusRequester.requestFocus()
            notice = "Переход к строке $n"
        }) { Text("Перейти") } },
        dismissButton = { TextButton(onClick = { gotoDialog = false }) { Text("Отмена") } }
    )

    if (encodingDialog) AlertDialog(
        onDismissRequest = { encodingDialog = false },
        title = { Text("Кодировка файла") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("UTF-8", "UTF-16 LE", "UTF-16 BE").forEach { option ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = encoding == option, onClick = { encoding = option })
                        Text(option, modifier = Modifier.padding(start = 8.dp))
                    }
                }
                Text("Выбранная кодировка будет применяться при следующем сохранении.", fontSize = 12.sp, color = Color.Gray)
            }
        },
        confirmButton = { TextButton(onClick = { encodingDialog = false }) { Text("Готово") } }
    )

    if (statusDialog) AlertDialog(
        onDismissRequest = { statusDialog = false },
        title = { Text("Статистика документа") },
        text = { Text("Символов: ${text.length}\nСлов: ${text.trim().split(Regex("\\s+")).count { it.isNotBlank() }}\nСтрок: ${text.count { it == '\n' } + 1}\nКодировка: $encoding") },
        confirmButton = { TextButton(onClick = { statusDialog = false }) { Text("ОК") } }
    )
    if (notice != null) AlertDialog(onDismissRequest = { notice = null }, text = { Text(notice.orEmpty()) }, confirmButton = { TextButton(onClick = { notice = null }) { Text("ОК") } })
}
