package com.noteforme

import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    var onStopSave: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = Store(filesDir)
        setContent {
            NoteTheme {
                var open by remember { mutableStateOf<NoteMeta?>(null) }
                Box(Modifier.fillMaxSize().background(pal.bg).safeDrawingPadding()) {
                    val note = open
                    if (note == null) Library(store) { open = it }
                    else {
                        BackHandler { open = null }
                        EditorScreen(store, note) { open = null }
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        onStopSave?.invoke()
    }
}


private const val ALL = "" // 사이드바 "모든 노트" 줄

@Composable
private fun Library(store: Store, open: (NoteMeta) -> Unit) {
    var folder by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var newFolder by remember { mutableStateOf(false) }
    var newFolderParent by remember { mutableStateOf<String?>(null) }
    fun createIn(parent: String?) { newFolderParent = parent; newFolder = true }
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val rows = remember { mutableMapOf<String, Rect>() } // 사이드바 줄 위치 (화면 좌표)
    val haptic = LocalHapticFeedback.current
    fun dropTarget(): Pair<Folder?, Int>? {
        val (id, r) = rows.entries.firstOrNull { (id, r) -> dragY in r.top..r.bottom && (id == ALL || store.folders.any { it.id == id }) } ?: return null
        if (id == ALL) return null to 0
        val fr = (dragY - r.top) / r.height
        return store.folders.first { it.id == id } to when { fr < 0.28f -> -1; fr > 0.72f -> 1; else -> 0 }
    }
    LaunchedEffect(store.folders.toList()) { if (folder != null && store.folders.none { it.id == folder }) folder = null } // 지워진 폴더
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        scope.launch {
            for (u in uris) try {
                store.importPdf(ctx.contentResolver, u, displayName(ctx, u), folder)
            } catch (e: Exception) {
                Toast.makeText(ctx, "PDF를 열 수 없습니다: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    if (LocalConfiguration.current.screenWidthDp < 600) {
        PhoneLibrary(store, folder, { folder = it }, query, { query = it }, ::createIn, open) { picker.launch(arrayOf("application/pdf")) }
    } else Row(Modifier.fillMaxSize()) {
        val line = pal.line
        Column(
            Modifier.width(260.dp).fillMaxHeight()
                .drawBehind { drawLine(line, Offset(size.width, 0f), Offset(size.width, size.height), 1.dp.toPx()) }
                .padding(16.dp, 20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text("NoteforME", fontSize = 21.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp, modifier = Modifier.padding(12.dp, 4.dp, 12.dp, 20.dp))
            // 폴더를 길게 눌러 끌기: 다른 폴더 위/아래 가장자리 = 그 앞/뒤, 가운데 = 그 안, "모든 노트" = 최상위
            val target = if (dragId != null) dropTarget() else null
            FolderRow(
                "모든 노트", Ico.NOTES, store.notes.size, folder == null, 0, null, {},
                Modifier.onGloballyPositioned { rows[ALL] = it.boundsInRoot() },
                hint = if (dragId != null && target != null && target.first == null) 0 else null,
            ) { folder = null }
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 20.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("폴더", Modifier.weight(1f), fontSize = 12.sp, color = pal.muted, fontWeight = FontWeight.SemiBold)
                IconButton(onClick = { createIn(null) }, Modifier.size(36.dp)) { LineIcon(Ico.PLUS, pal.muted, size = 18.dp) }
            }
            // ponytail: 트리는 항상 다 펼쳐 보임. 폴더가 많아지면 접기/펴기 추가
            for ((f, depth) in store.tree()) {
                FolderRow(
                    f.name, Ico.FOLDER, store.notes.count { it.folderId == f.id }, folder == f.id, depth, f to store, { createIn(f.id) },
                    Modifier.onGloballyPositioned { rows[f.id] = it.boundsInRoot() }
                        .pointerInput(f.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { o ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    dragId = f.id
                                    dragY = (rows[f.id]?.top ?: 0f) + o.y
                                },
                                onDrag = { c, d -> c.consume(); dragY += d.y },
                                onDragEnd = { dropTarget()?.let { (t, w) -> store.placeFolder(f.id, t, w) }; dragId = null },
                                onDragCancel = { dragId = null },
                            )
                        },
                    hint = target?.takeIf { it.first?.id == f.id }?.second,
                    dim = dragId == f.id,
                ) { folder = f.id }
            }
            if (store.folders.isEmpty()) DashedButton("새 폴더 만들기", Ico.FOLDER_PLUS, Modifier.fillMaxWidth().padding(top = 4.dp)) { createIn(null) }
            Spacer(Modifier.weight(1f).height(24.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(pal.line.copy(alpha = 0.5f)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LineIcon(Ico.CLOUD, pal.muted, size = 18.dp)
                Text("클라우드 동기화 · 준비 중", fontSize = 13.sp, color = pal.muted)
            }
        }

        Column(Modifier.weight(1f).padding(32.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            val cur = store.folders.find { it.id == folder }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    if (cur != null) Row(
                        Modifier.clip(RoundedCornerShape(6.dp)).clickable { folder = cur.parentId }.padding(end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LineIcon(Ico.BACK, pal.muted, size = 16.dp)
                        Text(store.path(cur.parentId).ifEmpty { "모든 노트" }, fontSize = 13.sp, color = pal.muted)
                    }
                    Text(cur?.name ?: "모든 노트", fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                SearchField(query, { query = it }, Modifier.width(260.dp))
                OutlinedButton(
                    onClick = { picker.launch(arrayOf("application/pdf")) }, Modifier.height(44.dp),
                    shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, pal.line),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = pal.surface, contentColor = pal.text),
                ) {
                    LineIcon(Ico.PDF, pal.text, size = 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("PDF 가져오기", fontSize = 15.sp)
                }
                Button(onClick = { open(store.newNote(folder)) }, Modifier.height(44.dp), shape = RoundedCornerShape(12.dp)) {
                    LineIcon(Ico.PLUS, LocalContentColor.current, size = 18.dp, weight = 2.2f)
                    Spacer(Modifier.width(8.dp))
                    Text("새 노트", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            // 검색 중에는 폴더와 상관없이 전체에서 찾음
            val shown = store.notes
                .filter { (query.isNotEmpty() || folder == null || it.folderId == folder) && it.title.contains(query, ignoreCase = true) }
                .sortedByDescending { it.updated }
            val subs = if (folder == null || query.isNotEmpty()) emptyList() else store.children(folder)
            if (shown.isEmpty() && subs.isEmpty() && (folder == null || query.isNotEmpty())) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    LineIcon(if (query.isEmpty()) Ico.NOTES else Ico.SEARCH, pal.muted, size = 40.dp, weight = 1.4f)
                    Spacer(Modifier.height(12.dp))
                    Text(if (query.isEmpty()) "아직 노트가 없습니다" else "'$query'에 맞는 노트가 없습니다", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    if (query.isEmpty()) Text("새 노트를 만들거나 PDF를 가져와 보세요", fontSize = 14.sp, color = pal.muted)
                }
                return@Column
            }
            LazyVerticalGrid(GridCells.Adaptive(180.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
                items(subs, key = { "f" + it.id }) { f ->
                    Row(
                        Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(12.dp)).background(pal.surface)
                            .border(1.dp, pal.line, RoundedCornerShape(12.dp)).clickable { folder = f.id }.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        LineIcon(Ico.FOLDER, pal.accent, size = 24.dp)
                        Column {
                            Text(f.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("폴더 ${store.children(f.id).size} · 노트 ${store.notes.count { it.folderId == f.id }}", fontSize = 12.sp, color = pal.muted)
                        }
                    }
                }
                if (folder != null && query.isEmpty()) {
                    item(key = "newSub") { DashedButton("하위 폴더", Ico.FOLDER_PLUS, Modifier.fillMaxWidth().height(68.dp)) { createIn(folder) } }
                    item(key = "gap", span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(0.dp)) } // 폴더 줄과 노트 줄 분리
                }
                items(shown, key = { it.id }) { NoteCard(store, it) { open(it) } }
            }
        }
    }
    if (newFolder) NameDialog(newFolderParent?.let { "하위 폴더 (${store.path(it)} 안)" } ?: "새 폴더", "", { newFolder = false }) {
        store.folders += Folder(uid(), it, newFolderParent)
        store.saveIndex()
    }
}

@Composable
private fun FolderRow(
    name: String, icon: String, count: Int, selected: Boolean, depth: Int, edit: Pair<Folder, Store>?, addSub: () -> Unit,
    modifier: Modifier = Modifier, hint: Int? = null, dim: Boolean = false, onClick: () -> Unit,
) {
    val accent = pal.accent
    Row(
        modifier.fillMaxWidth().height(44.dp)
            .alpha(if (dim) 0.4f else 1f)
            .drawWithContent { // 끌어 놓을 자리 표시: 앞/뒤 = 선, 안 = 테두리
                drawContent()
                val w = 3.dp.toPx()
                when (hint) {
                    -1 -> drawLine(accent, Offset(0f, w / 2), Offset(size.width, w / 2), w)
                    1 -> drawLine(accent, Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), w)
                    0 -> drawRoundRect(accent, cornerRadius = CornerRadius(10.dp.toPx()), style = Stroke(w))
                }
            }
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) pal.accentSoft else Color.Transparent)
            .clickable(onClick = onClick).padding(start = 12.dp + 16.dp * depth),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineIcon(icon, if (selected || edit != null) pal.accent else pal.muted, size = 19.dp)
        Spacer(Modifier.width(10.dp))
        Text(name, Modifier.weight(1f), fontSize = 15.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("$count", fontSize = 13.sp, color = pal.muted, modifier = Modifier.padding(end = if (edit == null) 12.dp else 0.dp))
        if (edit != null) FolderMenu(edit.first, edit.second, addSub)
    }
}

/** ⋯ 버튼 + 폴더 메뉴 (하위 폴더, 이름, 이동, 삭제) */
@Composable
private fun FolderMenu(f: Folder, store: Store, addSub: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menu = true }, Modifier.size(40.dp)) { LineIcon(Ico.MORE, pal.muted, weight = 2.6f) }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem({ Text("하위 폴더 만들기") }, { menu = false; addSub() })
            DropdownMenuItem({ Text("이름 변경") }, { menu = false; renaming = true })
            DropdownMenuItem({ Text("다른 폴더로 이동") }, { menu = false; moving = true })
            DropdownMenuItem({ Text("폴더 삭제 (내용은 위 폴더로)") }, { menu = false; store.deleteFolder(f) })
        }
        DropdownMenu(moving, { moving = false }) {
            val banned = store.subtree(f.id)
            if (f.parentId != null) DropdownMenuItem({ Text("→ 최상위") }, { moving = false; store.placeFolder(f.id, null, 0) })
            for ((t, _) in store.tree()) if (t.id !in banned && t.id != f.parentId) {
                DropdownMenuItem({ Text("→ ${store.path(t.id)}") }, { moving = false; store.placeFolder(f.id, t, 0) })
            }
        }
    }
    if (renaming) NameDialog("폴더 이름", f.name, { renaming = false }) { n ->
        store.folders[store.folders.indexOfFirst { it.id == f.id }] = f.copy(name = n)
        store.saveIndex()
    }
}

@Composable
private fun NoteCard(store: Store, n: NoteMeta, onOpen: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // ponytail: 썸네일 대신 자리표시. 첫 페이지 미리보기는 노트 저장 시 작은 PNG로 남기면 됨
        val thumb by produceState<ImageBitmap?>(null, n.updated, store.thumbTick) {
            value = withContext(Dispatchers.IO) {
                val f = store.thumbFile(n.id)
                if (!f.exists()) try { // 썸네일 기능 전에 만든 노트
                    store.writeThumb(n, store.loadNote(n)[0])
                } catch (e: Exception) {
                    Log.w("NoteforME", "썸네일 생성 실패 ${n.id}", e)
                }
                BitmapFactory.decodeFile(f.path)?.asImageBitmap()
            }
        }
        Box(
            Modifier.fillMaxWidth().aspectRatio(3f / 4f).shadow(3.dp, RoundedCornerShape(10.dp))
                .background(pal.surface, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp)).clickable(onClick = onOpen), // 가로 슬라이드의 위아래 여백이 하얗게 튀지 않게
            contentAlignment = Alignment.Center,
        ) {
            thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            if (n.pdfId != null) Text(
                "PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB3261E),
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).background(Color(0xFFFBEAE8), RoundedCornerShape(6.dp)).padding(6.dp, 2.dp),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(n.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val folderName = store.path(n.folderId).ifEmpty { "폴더 없음" }
                Text("$folderName · ${n.pages}쪽 · ${DateFormat.getDateInstance(DateFormat.SHORT).format(Date(n.updated))}", fontSize = 12.sp, color = pal.muted, maxLines = 1)
            }
            Box {
                IconButton(onClick = { menu = true }, Modifier.size(44.dp)) { LineIcon(Ico.MORE, pal.muted, weight = 2.6f) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("이름 변경") }, { menu = false; renaming = true })
                    if (n.folderId != null) DropdownMenuItem({ Text("→ 폴더 없음") }, { menu = false; store.update(n.copy(folderId = null)) })
                    for ((f, _) in store.tree()) if (f.id != n.folderId) {
                        DropdownMenuItem({ Text("→ ${store.path(f.id)}") }, { menu = false; store.update(n.copy(folderId = f.id)) })
                    }
                    DropdownMenuItem({ Text("삭제", color = pal.danger) }, { menu = false; deleting = true })
                }
            }
        }
    }
    if (renaming) NameDialog("노트 이름", n.title, { renaming = false }) { store.update(n.copy(title = it)) }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text("\"${n.title}\" 삭제") },
        text = { Text("필기와 가져온 PDF가 모두 지워집니다.") },
        confirmButton = { TextButton(onClick = { deleting = false; store.delete(n) }) { Text("삭제", color = pal.danger) } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("취소") } },
    )
}

@Composable
private fun PhoneLibrary(
    store: Store, folder: String?, setFolder: (String?) -> Unit, query: String, setQuery: (String) -> Unit,
    createIn: (String?) -> Unit, open: (NoteMeta) -> Unit, importPdf: () -> Unit,
) {
    var fab by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    val cur = store.folders.find { it.id == folder }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (cur != null) IconButton(onClick = { setFolder(cur.parentId) }) { LineIcon(Ico.BACK, pal.text, size = 22.dp, weight = 2f) }
                Column(Modifier.weight(1f).padding(start = if (cur == null) 4.dp else 0.dp)) {
                    if (cur != null) Text(store.path(cur.parentId).ifEmpty { "모든 노트" }, fontSize = 12.sp, color = pal.muted, maxLines = 1)
                    Text(cur?.name ?: "NoteforME", fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { searching = !searching; if (!searching) setQuery("") }) { LineIcon(if (searching) Ico.CLOSE else Ico.SEARCH, pal.text, size = 22.dp) }
                if (cur != null) FolderMenu(cur, store) { createIn(cur.id) }
            }
            if (searching) SearchField(query, setQuery, Modifier.fillMaxWidth().padding(vertical = 8.dp))
            val subs = if (query.isNotEmpty()) emptyList() else store.children(folder)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (f in subs) Row(
                    Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(pal.surface).border(1.dp, pal.line, RoundedCornerShape(18.dp))
                        .clickable { setFolder(f.id) }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LineIcon(Ico.FOLDER, pal.accent, size = 16.dp)
                    Text(f.name, fontSize = 14.sp, maxLines = 1)
                }
                if (query.isEmpty()) DashedButton(if (folder == null) "폴더" else "하위 폴더", Ico.FOLDER_PLUS, Modifier.height(36.dp)) { createIn(folder) }
            }
            val shown = store.notes
                .filter { (query.isNotEmpty() || it.folderId == folder) && it.title.contains(query, ignoreCase = true) }
                .sortedByDescending { it.updated }
            if (shown.isEmpty()) Text(
                if (query.isEmpty()) "노트가 없습니다. 오른쪽 아래 + 로 만들어 보세요" else "'$query'에 맞는 노트가 없습니다",
                fontSize = 14.sp, color = pal.muted, modifier = Modifier.padding(top = 24.dp),
            )
            LazyVerticalGrid(GridCells.Adaptive(150.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
                contentPadding = PaddingValues(bottom = 96.dp)) {
                items(shown, key = { it.id }) { NoteCard(store, it) { open(it) } }
            }
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(16.dp, 24.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (fab) {
                FabItem("PDF 가져오기", Ico.PDF) { fab = false; importPdf() }
                FabItem("새 노트", Ico.NOTES) { fab = false; open(store.newNote(folder)) }
            }
            Box(
                Modifier.size(56.dp).shadow(6.dp, RoundedCornerShape(18.dp)).background(pal.accent, RoundedCornerShape(18.dp))
                    .clip(RoundedCornerShape(18.dp)).clickable { fab = !fab }.semantics { contentDescription = if (fab) "만들기 메뉴 닫기" else "만들기" },
                contentAlignment = Alignment.Center,
            ) { LineIcon(if (fab) Ico.CLOSE else Ico.PLUS, if (pal.dark) Color(0xFF10163A) else Color.White, size = 24.dp, weight = 2.2f) }
        }
    }
}

@Composable
private fun FabItem(label: String, icon: String, onClick: () -> Unit) {
    Row(
        Modifier.height(44.dp).shadow(4.dp, RoundedCornerShape(12.dp)).background(pal.surface, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LineIcon(icon, pal.text, size = 18.dp)
        Text(label, fontSize = 14.sp)
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier) {
    BasicTextField(
        value, onChange, modifier.height(44.dp), singleLine = true,
        textStyle = TextStyle(fontSize = 15.sp, color = pal.text), cursorBrush = SolidColor(pal.accent),
        decorationBox = { field ->
            Row(
                Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(pal.surface)
                    .border(1.dp, pal.line, RoundedCornerShape(12.dp)).padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LineIcon(Ico.SEARCH, pal.muted, size = 18.dp)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text("노트 검색", fontSize = 15.sp, color = pal.muted)
                    field()
                }
                if (value.isNotEmpty()) IconButton(onClick = { onChange("") }, Modifier.size(36.dp)) { LineIcon(Ico.CLOSE, pal.muted, size = 16.dp) }
            }
        },
    )
}

@Composable
private fun DashedButton(label: String, icon: String, modifier: Modifier, onClick: () -> Unit) {
    val c = pal.muted
    Row(
        modifier.height(44.dp).clip(RoundedCornerShape(10.dp))
            .drawBehind {
                drawRoundRect(
                    c.copy(alpha = 0.5f), cornerRadius = CornerRadius(10.dp.toPx()),
                    style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                )
            }
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        LineIcon(icon, c, size = 18.dp)
        Text(label, fontSize = 14.sp, color = c)
    }
}

@Composable
fun NameDialog(title: String, initial: String, dismiss: () -> Unit, done: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = { OutlinedTextField(text, { text = it }, singleLine = true) },
        confirmButton = { TextButton(onClick = { if (text.isNotBlank()) done(text.trim()); dismiss() }) { Text("확인") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("취소") } },
    )
}

private fun displayName(ctx: android.content.Context, uri: Uri): String =
    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }?.removeSuffix(".pdf")?.removeSuffix(".PDF") ?: "PDF"
