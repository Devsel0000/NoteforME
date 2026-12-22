package com.noteforme

import android.annotation.SuppressLint
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import java.text.DateFormat
import java.util.Date
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    var onStopSave: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        S.res = resources
        AppFonts.setResources(resources)
        // 무거운 텍스처/폰트 초기화는 백그라운드에서 워밍업하여 초기 화면 진입 지연을 없앰
        lifecycleScope.launch(Dispatchers.Default) {
            InkTextures.init(resources)
            AppFonts.init(resources)
        }
        val store = Store.get(this)
        setContent {
            NoteTheme {
                var open by remember { mutableStateOf<NoteMeta?>(null) }
                Box(Modifier.fillMaxSize().background(pal.bg).safeDrawingPadding()) {
                    AnimatedContent(
                        targetState = open,
                        transitionSpec = {
                            if (targetState != null) {
                                (fadeIn(tween(260)) + scaleIn(initialScale = 0.95f, animationSpec = tween(260)))
                                    .togetherWith(fadeOut(tween(200)) + scaleOut(targetScale = 1.03f, animationSpec = tween(200)))
                            } else {
                                (fadeIn(tween(220)) + scaleIn(initialScale = 1.03f, animationSpec = tween(220)))
                                    .togetherWith(fadeOut(tween(220)) + scaleOut(targetScale = 0.95f, animationSpec = tween(220)))
                            }
                        },
                        label = "screen_transition"
                    ) { note ->
                        if (note == null) Library(store) { open = it }
                        else {
                            EditorScreen(store, note) { open = null }
                        }
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        onStopSave?.invoke()
    }

    override fun onStop() {
        super.onStop()
        onStopSave?.invoke()
    }
}


private val SUPPORTED_DOC_TYPES = arrayOf("*/*")
private const val ALL = "" // 사이드바 "모든 노트" 줄
private const val TRASH = "#trash" // 폴더 자리에 들어가는 휴지통 표시

@SuppressLint("UnusedContentLambdaTargetStateParameter") // 폴더 전환 애니메이션은 장식: 내용은 바깥 상태(shown/subs)를 그대로 읽음
@Composable
private fun Library(store: Store, open: (NoteMeta) -> Unit) {
    val host = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val snacker = remember { Snacker(host, scope) }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalSnacker provides snacker) { LibraryContent(store, open) }
        AppSnackHost(host, Modifier.align(Alignment.BottomCenter).padding(bottom = 80.dp)) // 만들기 버튼 위로
    }
}

@OptIn(androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
private fun LibraryContent(store: Store, open: (NoteMeta) -> Unit) {
    var folder by remember { mutableStateOf<String?>(null) }
    var collapsedFolders by remember { mutableStateOf(setOf<String>()) }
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
    val inTrash = folder == TRASH
    LaunchedEffect(store.folders.toList()) { if (folder != null && folder != TRASH && store.folders.none { it.id == folder }) folder = null } // 지워진 폴더
    val ctx = LocalContext.current
    val snack = LocalSnacker.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val into = folder
        store.launchBusy(S.get(R.string.lib_importing)) {
            uris.forEachIndexed { i, u ->
                if (uris.size > 1) store.busy = S.get(R.string.lib_importing_n, i + 1, uris.size)
                try {
                    store.importDocument(ctx.contentResolver, u, displayName(ctx, u), into)
                } catch (e: Exception) {
                    snack.show(S.get(R.string.lib_can_t_open_the, e.message), error = true)
                }
            }
        }
    }

    var showBackupDialog by remember { mutableStateOf(false) }
    val exportBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        store.launchBusy(S.get(R.string.lib_backing_up)) {
            try {
                withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri)!!.use { store.exportBackup(it) } }
                snack.show(S.get(R.string.lib_all_data_was_backed))
            } catch (e: Exception) {
                snack.show(S.get(R.string.lib_backup_failed, e.message), error = true)
            }
        }
    }
    val importBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        store.launchBusy(S.get(R.string.lib_restoring)) {
            try {
                val r = withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)!!.use { store.importBackup(it) } }
                val done = S.get(R.string.lib_restored_note_s_added, r.added, r.updated)
                if (r.skipped > 0) snack.show(done + "\n" + S.get(R.string.lib_restore_skipped, r.skipped), error = true) else snack.show(done)
            } catch (e: Exception) {
                snack.show(S.get(R.string.lib_restore_failed, e.message), error = true)
            }
        }
    }

    if (showBackupDialog) {
        BackupRestoreDialog(
            onDismiss = { showBackupDialog = false },
            onBackup = {
                showBackupDialog = false
                exportBackupLauncher.launch("NoteforME_Backup_${System.currentTimeMillis()}.zip")
            },
            onRestore = {
                showBackupDialog = false
                importBackupLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
            }
        )
    }

    store.busy?.let { AlertDialog(onDismissRequest = {}, confirmButton = {}, text = { Text(it, fontSize = Type.bodyLarge) }) } // 끝날 때까지 목록을 잠금
    store.recovery?.let { r ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text(S.get(R.string.lib_list_recovered), fontWeight = FontWeight.Bold) },
            text = { Text(S.get(if (r.fromCopy) R.string.lib_list_recovered_copy else R.string.lib_list_recovered_files, r.notes), fontSize = Type.body) },
            confirmButton = { TextButton(onClick = { store.recovery = null }) { Text(S.get(R.string.lib_ok)) } },
        )
    }

    val config = LocalConfiguration.current
    val compact = config.screenWidthDp < 600  // 폰 레이아웃 기준(Compact)
    val isPortrait = config.orientation == Configuration.ORIENTATION_PORTRAIT
    // B5: 폭 등급(Expanded ≥ 840dp)일 때만 상시 사이드바. 그 외(세로 태블릿·분할 화면·접힌 폴더블)는 토글 오버레이.
    val wide = androidx.compose.material3.windowsizeclass.WindowSizeClass.calculateFromSize(androidx.compose.ui.unit.DpSize(config.screenWidthDp.dp, config.screenHeightDp.dp)).widthSizeClass == androidx.compose.material3.windowsizeclass.WindowWidthSizeClass.Expanded
    var sidebarOpen by remember { mutableStateOf(false) }

    val notesSnapshot = store.notes.toList()
    val foldersSnapshot = store.folders.toList()
    val liveCount = remember(notesSnapshot) { notesSnapshot.count { it.trashed == 0L } }
    val folderNoteCounts = remember(notesSnapshot) {
        notesSnapshot.asSequence().filter { it.trashed == 0L }.groupingBy { it.folderId }.eachCount()
    }
    val childFolderCounts = remember(foldersSnapshot) {
        foldersSnapshot.groupingBy { it.parentId }.eachCount()
    }

    if (!compact && !wide && sidebarOpen) {
        BackHandler { sidebarOpen = false }
    }

    @Composable
    fun SidebarView(modifier: Modifier = Modifier, onClose: (() -> Unit)? = null) {
        Column(
            modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "NoteforME",
                    fontSize = Type.title,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    modifier = Modifier.weight(1f)
                )
                if (onClose != null) {
                    IconBtn(Ico.CLOSE, S.get(R.string.lib_close_sidebar), onClose, modifier = Modifier.size(36.dp), tint = pal.muted, size = Dim.iconMedium)
                }
            }

            // 폴더를 길게 눌러 끌기: 다른 폴더 위/아래 가장자리 = 그 앞/뒤, 가운데 = 그 안, "모든 노트" = 최상위
            val target = if (dragId != null) dropTarget() else null
            FolderRow(
                S.get(R.string.lib_all_notes), Ico.NOTES, liveCount, folder == null, 0, null, {},
                Modifier.onGloballyPositioned { rows[ALL] = it.boundsInRoot() },
                hint = if (dragId != null && target != null && target.first == null) 0 else null,
            ) {
                folder = null
                if (!wide) sidebarOpen = false
            }
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 20.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(S.get(R.string.lib_folders), Modifier.weight(1f), fontSize = Type.caption, color = pal.muted, fontWeight = FontWeight.SemiBold)
                IconBtn(Ico.PLUS, S.get(R.string.lib_new_folder), { createIn(null) }, Modifier.size(36.dp), tint = pal.muted, size = Dim.iconMedium)
            }
            // 폴더 트리: 접기/펴기 지원
            for ((f, depth) in store.tree(collapsed = collapsedFolders)) {
                val hasChildren = (childFolderCounts[f.id] ?: 0) > 0
                val isCollapsed = f.id in collapsedFolders
                FolderRow(
                    f.name, Ico.FOLDER, folderNoteCounts[f.id] ?: 0, folder == f.id, depth, f to store, { createIn(f.id) },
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
                    isCollapsed = isCollapsed,
                    onToggleCollapse = if (hasChildren) { { collapsedFolders = if (isCollapsed) collapsedFolders - f.id else collapsedFolders + f.id } } else null,
                ) {
                    folder = f.id
                    if (!wide) sidebarOpen = false
                }
            }
            if (store.folders.isEmpty()) DashedButton(S.get(R.string.lib_create_a_new_folder), Ico.FOLDER_PLUS, Modifier.fillMaxWidth().padding(top = 4.dp)) { createIn(null) }
            FolderRow(S.get(R.string.lib_trash), Ico.TRASH, store.trashedNotes.size, inTrash, 0, null, {}, Modifier.padding(top = 12.dp)) {
                folder = TRASH
                if (!wide) sidebarOpen = false
            }
            Spacer(Modifier.weight(1f).height(24.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.medium)).background(pal.line.copy(alpha = 0.5f))
                    .clickable(role = Role.Button) { showBackupDialog = true }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LineIcon(Ico.DOWNLOAD, pal.accent, size = Dim.iconMedium)
                Text(S.get(R.string.lib_back_up_and_restore), fontSize = Type.body, fontWeight = FontWeight.Medium)
            }
        }
    }

    if (compact) {
        PhoneLibrary(store, folder, { folder = it }, query, { query = it }, ::createIn, open, onBackupClick = { showBackupDialog = true }) { picker.launch(SUPPORTED_DOC_TYPES) }
    } else Box(Modifier.fillMaxSize()) {
        val cur = store.folders.find { it.id == folder }
        val contentPaddingH = if (isPortrait) 20.dp else 32.dp
        val contentPaddingV = if (isPortrait) 16.dp else 24.dp

        Row(Modifier.fillMaxSize()) {
            if (wide) {
                // 가로 모드 태블릿: 좌측 고정 사이드바
                val line = pal.line
                SidebarView(
                    Modifier.width(260.dp).fillMaxHeight()
                        .drawBehind { drawLine(line, Offset(size.width, 0f), Offset(size.width, size.height), 1.dp.toPx()) }
                        .padding(16.dp, 20.dp)
                )
            }

            // 본문 영역
            Column(
                Modifier.weight(1f).fillMaxHeight().padding(horizontal = contentPaddingH, vertical = contentPaddingV),
                verticalArrangement = Arrangement.spacedBy(if (isPortrait) 16.dp else 24.dp)
            ) {
                if (!wide) {
                    // [세로 모드 태블릿: 2줄 헤더]
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // 사이드바 토글 버튼 (폴더 아이콘)
                            IconBtn(Ico.FOLDER, S.get(R.string.lib_open_folder_list), { sidebarOpen = true },
                                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(Radius.medium)).background(pal.surface).border(1.dp, pal.line, RoundedCornerShape(Radius.medium)),
                                tint = pal.accent)

                            Column(Modifier.weight(1f)) {
                                if (cur != null) Row(
                                    Modifier.clip(RoundedCornerShape(Radius.small)).clickable(role = Role.Button) { folder = cur.parentId }.padding(end = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    LineIcon(Ico.BACK, pal.muted, size = 14.dp)
                                    Text(store.path(cur.parentId).ifEmpty { S.get(R.string.lib_all_notes) }, fontSize = Type.caption, color = pal.muted)
                                }
                                Text(
                                    cur?.name ?: if (inTrash) S.get(R.string.lib_trash) else S.get(R.string.lib_all_notes),
                                    fontSize = Type.display,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.5).sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (inTrash) EmptyTrashButton(store)
                            if (!inTrash) OutlinedButton(
                                onClick = { picker.launch(SUPPORTED_DOC_TYPES) },
                                modifier = Modifier.heightIn(min = 42.dp),
                                shape = RoundedCornerShape(Radius.medium),
                                border = BorderStroke(1.dp, pal.line),
                                colors = ButtonDefaults.outlinedButtonColors(containerColor = pal.surface, contentColor = pal.text),
                                contentPadding = PaddingValues(horizontal = 12.dp)
                            ) {
                                LineIcon(Ico.PDF, pal.text, size = 17.dp)
                                Spacer(Modifier.width(6.dp))
                                Text(S.get(R.string.lib_import), fontSize = Type.body)
                            }
                            if (SampleData.available) OutlinedButton(onClick = { scope.launch(Dispatchers.IO) { SampleData.create(store, (ctx as MainActivity).getPreferences(Context.MODE_PRIVATE)) } }) { Text("샘플 데이터 (디버그)", fontSize = Type.body) }
                            if (!inTrash) Button(
                                onClick = { open(store.newNote(folder)) },
                                modifier = Modifier.heightIn(min = 42.dp),
                                shape = RoundedCornerShape(Radius.medium),
                                contentPadding = PaddingValues(horizontal = 14.dp)
                            ) {
                                LineIcon(Ico.PLUS, LocalContentColor.current, size = 17.dp, weight = 2.2f)
                                Spacer(Modifier.width(6.dp))
                                Text(S.get(R.string.lib_new_note), fontSize = Type.body, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        // 2행: 전체 너비 검색창
                        SearchField(query, { query = it }, Modifier.fillMaxWidth())
                    }
                } else {
                    // [가로 모드 태블릿: 1줄 헤더]
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            if (cur != null) Row(
                                Modifier.clip(RoundedCornerShape(Radius.small)).clickable(role = Role.Button) { folder = cur.parentId }.padding(end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LineIcon(Ico.BACK, pal.muted, size = Dim.iconSmall)
                                Text(store.path(cur.parentId).ifEmpty { S.get(R.string.lib_all_notes) }, fontSize = Type.body, color = pal.muted)
                            }
                            Text(cur?.name ?: if (inTrash) S.get(R.string.lib_trash) else S.get(R.string.lib_all_notes), fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        SearchField(query, { query = it }, Modifier.width(260.dp))
                        if (inTrash) EmptyTrashButton(store)
                        if (!inTrash) OutlinedButton(
                            onClick = { picker.launch(SUPPORTED_DOC_TYPES) }, Modifier.heightIn(min = 44.dp),
                            shape = RoundedCornerShape(Radius.medium), border = BorderStroke(1.dp, pal.line),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = pal.surface, contentColor = pal.text),
                        ) {
                            LineIcon(Ico.PDF, pal.text, size = Dim.iconMedium)
                            Spacer(Modifier.width(8.dp))
                            Text(S.get(R.string.lib_import_document), fontSize = Type.bodyLarge)
                        }
                        if (SampleData.available) OutlinedButton(onClick = { scope.launch(Dispatchers.IO) { SampleData.create(store, (ctx as MainActivity).getPreferences(Context.MODE_PRIVATE)) } }) { Text("샘플 데이터 (디버그)", fontSize = Type.body) }
                        if (!inTrash) Button(onClick = { open(store.newNote(folder)) }, Modifier.heightIn(min = 44.dp), shape = RoundedCornerShape(Radius.medium)) {
                            LineIcon(Ico.PLUS, LocalContentColor.current, size = Dim.iconMedium, weight = 2.2f)
                            Spacer(Modifier.width(8.dp))
                            Text(S.get(R.string.lib_new_note), fontSize = Type.bodyLarge, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // 검색 및 필터링 결과 카드 그리드
                val shown = remember(notesSnapshot, folder, query, inTrash) {
                    if (inTrash) notesSnapshot.filter { it.trashed > 0L && it.title.contains(query, ignoreCase = true) }.sortedByDescending { it.trashed }
                    else notesSnapshot
                        .filter { it.trashed == 0L && (query.isNotEmpty() || folder == null || it.folderId == folder) && it.title.contains(query, ignoreCase = true) }
                        .sortedByDescending { it.updated }
                }
                val subs = remember(foldersSnapshot, folder, query, inTrash) {
                    if (folder == null || query.isNotEmpty() || inTrash) emptyList() else store.children(folder)
                }
                if (shown.isEmpty() && subs.isEmpty() && (folder == null || query.isNotEmpty() || inTrash)) {
                    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        LineIcon(if (query.isEmpty()) Ico.NOTES else Ico.SEARCH, pal.muted, size = 40.dp, weight = 1.4f)
                        Spacer(Modifier.height(12.dp))
                        Text(if (query.isNotEmpty()) S.get(R.string.lib_no_notes_match, query) else if (inTrash) S.get(R.string.lib_the_trash_is_empty) else S.get(R.string.lib_no_notes_yet), fontSize = Type.bodyLarge, fontWeight = FontWeight.SemiBold)
                        if (query.isEmpty() && !inTrash) Text(S.get(R.string.lib_create_a_note_or), fontSize = Type.body, color = pal.muted)
                    }
                    return@Box
                }

                @Suppress("UnusedContentLambdaTargetStateParameter") // 폴더 전환 연출만: 내용은 바깥 상태를 읽음
                AnimatedContent(
                    targetState = folder,
                    transitionSpec = {
                        (fadeIn(tween(220)) + scaleIn(initialScale = 0.94f, animationSpec = tween(220)))
                            .togetherWith(fadeOut(tween(160)))
                    },
                    label = "folder_grid",
                    modifier = Modifier.weight(1f),
                ) { _ ->
                    val cardMinWidth = if (isPortrait) 155.dp else 180.dp
                    val gridSpacing = if (isPortrait) 16.dp else 24.dp
                    LazyVerticalGrid(
                        GridCells.Adaptive(cardMinWidth),
                        horizontalArrangement = Arrangement.spacedBy(gridSpacing),
                        verticalArrangement = Arrangement.spacedBy(gridSpacing + 4.dp)
                    ) {
                        items(subs, key = { "f" + it.id }) { f ->
                            Row(
                                Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(Radius.medium)).background(pal.surface)
                                    .border(1.dp, pal.line, RoundedCornerShape(Radius.medium)).clickable(role = Role.Button) { folder = f.id }.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                LineIcon(Ico.FOLDER, pal.accent, size = 24.dp)
                                Column {
                                    Text(f.name, fontSize = Type.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(S.get(R.string.lib_folder_s_note_s, childFolderCounts[f.id] ?: 0, folderNoteCounts[f.id] ?: 0), fontSize = Type.caption, color = pal.muted)
                                }
                            }
                        }
                        if (folder != null && !inTrash && query.isEmpty()) {
                            item(key = "newSub") { DashedButton(S.get(R.string.lib_subfolders), Ico.FOLDER_PLUS, Modifier.fillMaxWidth().height(68.dp)) { createIn(folder) } }
                            item(key = "newNoteInFolder") { DashedButton(S.get(R.string.lib_new_note), Ico.PLUS, Modifier.fillMaxWidth().height(68.dp)) { open(store.newNote(folder)) } }
                            item(key = "gap", span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(0.dp)) } // 폴더 줄과 노트 줄 분리
                        }
                        items(shown, key = { it.id }) { NoteCard(store, it, inTrash) { if (!inTrash) open(it) } }
                    }
                }
            }
        }

        // 세로 모드 태블릿: 오버레이 사이드바 (딤 배경 + 슬라이딩 드로어)
        if (!wide && sidebarOpen) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable { sidebarOpen = false }
            ) {
                Box(
                    Modifier.width(280.dp).fillMaxHeight()
                        .shadow(16.dp)
                        .background(pal.surface)
                        .clickable(enabled = false) { }
                        .padding(16.dp, 20.dp)
                ) {
                    SidebarView(Modifier.fillMaxSize(), onClose = { sidebarOpen = false })
                }
            }
        }
    }
    if (newFolder) NameDialog(newFolderParent?.let { S.get(R.string.lib_subfolder_inside, store.path(it)) } ?: S.get(R.string.lib_new_folder_2), "", { newFolder = false }) {
        store.folders += Folder(uid(), it, newFolderParent)
        store.saveIndex()
    }
}

@Composable
private fun FolderRow(
    name: String, icon: String, count: Int, selected: Boolean, depth: Int, edit: Pair<Folder, Store>?, addSub: () -> Unit,
    modifier: Modifier = Modifier, hint: Int? = null, dim: Boolean = false,
    isCollapsed: Boolean = false, onToggleCollapse: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val accent = pal.accent
    Row(
        modifier.fillMaxWidth().heightIn(min = Dim.touch)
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
            .clip(RoundedCornerShape(Radius.medium))
            .background(if (selected) pal.accentSoft else Color.Transparent)
            .clickable(onClick = onClick, role = Role.Button).padding(start = 12.dp + 16.dp * depth),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onToggleCollapse != null) {
            Box(
                Modifier.size(width = 32.dp, height = Dim.touch).clickable(onClick = onToggleCollapse, role = Role.Button)
                    .semantics { contentDescription = S.get(R.string.lib_subfolders); stateDescription = if (isCollapsed) S.get(R.string.lib_collapsed) else S.get(R.string.lib_expanded) },
                contentAlignment = Alignment.Center,
            ) {
                Text(if (isCollapsed) "▶" else "▼", fontSize = 9.sp, color = pal.muted)
            }
            Spacer(Modifier.width(2.dp))
        } else if (edit != null) {
            Spacer(Modifier.width(22.dp))
        }
        LineIcon(icon, if (selected || edit != null) pal.accent else pal.muted, size = 19.dp)
        Spacer(Modifier.width(8.dp))
        Text(name, Modifier.weight(1f), fontSize = Type.bodyLarge, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("$count", fontSize = Type.body, color = pal.muted, modifier = Modifier.padding(end = if (edit == null) 12.dp else 0.dp))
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
        IconBtn(Ico.MORE, S.get(R.string.lib_folder_menu), { menu = true }, Modifier.size(40.dp), tint = pal.muted, weight = 2.6f)
        Menu(menu, { menu = false }) {
            MenuItem(S.get(R.string.lib_new_subfolder), Ico.FOLDER_PLUS, onClick = addSub)
            MenuItem(S.get(R.string.lib_rename), Ico.EDIT) { renaming = true }
            MenuItem(S.get(R.string.lib_move), Ico.MOVE) { moving = true }
            MenuItem(S.get(R.string.lib_delete_folder_contents_move), Ico.TRASH, danger = true) { store.deleteFolder(f) }
        }
    }
    if (moving) FolderPicker(
        store, S.get(R.string.lib_move_2, f.name), S.get(R.string.lib_top_level), f.parentId, store.subtree(f.id) + f.parentId, S.get(R.string.lib_move_3), { moving = false },
    ) { to -> store.placeFolder(f.id, store.folders.find { it.id == to }, 0) }
    if (renaming) NameDialog(S.get(R.string.lib_folder_name), f.name, { renaming = false }) { n ->
        store.folders[store.folders.indexOfFirst { it.id == f.id }] = f.copy(name = n)
        store.saveIndex()
    }
}

@Composable
private fun NoteCard(store: Store, n: NoteMeta, trashed: Boolean = false, onOpen: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<String?>(null) } // "move" / "copy"
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val snack = LocalSnacker.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // ponytail: 썸네일 대신 자리표시. 첫 페이지 미리보기는 노트 저장 시 작은 PNG로 남기면 됨
        val cachedThumb = remember(n.id, n.updated, store.thumbTick) {
            synchronized(store.noteThumbCache) { store.noteThumbCache.get(n.id)?.second }
        }
        val thumb by produceState<ImageBitmap?>(cachedThumb, n.id, n.updated, store.thumbTick) {
            if (cachedThumb != null) {
                value = cachedThumb
                return@produceState
            }
            value = withContext(Dispatchers.IO) {
                val f = store.thumbFile(n.id)
                if (!f.exists()) try { // 썸네일 기능 전에 만든 노트 (첫 페이지만 빠르게 파싱)
                    store.writeThumb(n, store.loadFirstPage(n))
                } catch (e: Exception) {
                    Log.w("NoteforME", "썸네일 생성 실패 ${n.id}", e)
                }
                BitmapFactory.decodeFile(f.path)?.let { bmp ->
                    val ib = bmp.asImageBitmap()
                    synchronized(store.noteThumbCache) { store.noteThumbCache.put(n.id, bmp to ib) }
                    ib
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().aspectRatio(3f / 4f).shadow(3.dp, RoundedCornerShape(Radius.medium))
                .background(pal.surface, RoundedCornerShape(Radius.medium)).clip(RoundedCornerShape(Radius.medium)).clickable(onClick = onOpen, role = Role.Button), // 가로 슬라이드의 위아래 여백이 하얗게 튀지 않게
            contentAlignment = Alignment.Center,
        ) {
            thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            if (n.pdfId != null) Text(
                "PDF", fontSize = Type.caption, fontWeight = FontWeight.Bold, color = pal.danger,
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).background(pal.dangerSoft, RoundedCornerShape(Radius.small)).padding(6.dp, 2.dp),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(n.title, fontSize = Type.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val folderName = store.path(n.folderId) // 좁은 카드에서는 뒤쪽이 줄어드니 날짜를 먼저, 폴더는 있을 때만
                val date = if (trashed) S.get(R.string.lib_day_s_left, (TRASH_DAYS - (System.currentTimeMillis() - n.trashed) / 86_400_000L).coerceAtLeast(0)) else DateFormat.getDateInstance(DateFormat.SHORT).format(Date(n.updated))
                Text(S.get(R.string.lib_note_meta, n.pages, date) + if (folderName.isEmpty()) "" else " · $folderName", fontSize = Type.caption, color = pal.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box {
                IconBtn(Ico.MORE, S.get(R.string.lib_note_menu), { menu = true }, Modifier.size(44.dp), tint = pal.muted, weight = 2.6f)
                Menu(menu, { menu = false }) {
                    if (trashed) {
                        MenuItem(S.get(R.string.lib_restore), Ico.UNDO) { store.restore(n) }
                        MenuItem(S.get(R.string.lib_delete_permanently), Ico.TRASH, danger = true) { deleting = true }
                    } else {
                        MenuItem(S.get(R.string.lib_rename), Ico.EDIT) { renaming = true }
                        MenuItem(S.get(R.string.lib_move), Ico.MOVE) { picking = "move" }
                        MenuItem(S.get(R.string.lib_copy), Ico.COPY) { picking = "copy" }
                        MenuItem(S.get(R.string.lib_delete), Ico.TRASH, danger = true) {
                            store.trash(n)
                            snack.show(S.get(R.string.lib_moved_to_trash_kept, TRASH_DAYS), actionLabel = S.get(R.string.lib_undo)) { store.restore(n) }
                        }
                    }
                }
            }
        }
    }
    if (renaming) NameDialog(S.get(R.string.lib_note_name), n.title, { renaming = false }) { store.update(n.copy(title = it)) }
    when (picking) {
        "move" -> FolderPicker(store, S.get(R.string.lib_move_2, n.title), S.get(R.string.lib_no_folder), n.folderId, setOf(n.folderId), S.get(R.string.lib_move_3), { picking = null }) {
            store.update(n.copy(folderId = it))
        }
        "copy" -> FolderPicker(store, S.get(R.string.lib_copy_2, n.title), S.get(R.string.lib_no_folder), n.folderId, emptySet(), S.get(R.string.lib_copy_here), { picking = null }) { to ->
            scope.launch {
                try {
                    store.copyNote(n, to)
                } catch (e: Exception) {
                    snack.show(S.get(R.string.lib_copy_failed, e.message), error = true)
                }
            }
        }
    }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text(S.get(R.string.lib_delete_permanently_2, n.title)) },
        text = { Text(S.get(R.string.lib_ink_and_the_imported)) },
        confirmButton = { TextButton(onClick = { deleting = false; store.delete(n) }) { Text(S.get(R.string.lib_delete), color = pal.danger) } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text(S.get(R.string.lib_cancel)) } },
    )
}

@Composable
private fun PhoneLibrary(
    store: Store, folder: String?, setFolder: (String?) -> Unit, query: String, setQuery: (String) -> Unit,
    createIn: (String?) -> Unit, open: (NoteMeta) -> Unit, onBackupClick: () -> Unit, importPdf: () -> Unit,
) {
    var fab by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var searching by remember { mutableStateOf(false) }
    val cur = store.folders.find { it.id == folder }
    val inTrash = folder == TRASH
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (cur != null || inTrash) IconBtn(Ico.BACK, S.get(R.string.lib_back), { setFolder(cur?.parentId) }, size = Dim.iconLarge, weight = 2f)
                Column(Modifier.weight(1f).padding(start = if (cur == null && !inTrash) 4.dp else 0.dp)) {
                    if (cur != null) Text(store.path(cur.parentId).ifEmpty { S.get(R.string.lib_all_notes) }, fontSize = Type.caption, color = pal.muted, maxLines = 1)
                    Text(cur?.name ?: if (inTrash) S.get(R.string.lib_trash) else "NoteforME", fontSize = Type.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (inTrash) EmptyTrashButton(store)
                else {
                    IconBtn(Ico.DOWNLOAD, S.get(R.string.lib_backup), onBackupClick, size = Dim.iconLarge)
                    IconBtn(Ico.TRASH, S.get(R.string.lib_trash), { setFolder(TRASH) }, size = Dim.iconLarge)
                }
                IconBtn(if (searching) Ico.CLOSE else Ico.SEARCH, S.get(R.string.lib_search_notes), { searching = !searching; if (!searching) setQuery("") }, size = Dim.iconLarge, state = onOff(searching))
                if (cur != null) FolderMenu(cur, store) { createIn(cur.id) }
            }
            if (searching) SearchField(query, setQuery, Modifier.fillMaxWidth().padding(vertical = 8.dp))
            val subs = if (query.isNotEmpty() || inTrash) emptyList() else store.children(folder)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (f in subs) Row(
                    Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(Radius.large)).background(pal.surface).border(1.dp, pal.line, RoundedCornerShape(Radius.large))
                        .clickable(role = Role.Button) { setFolder(f.id) }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LineIcon(Ico.FOLDER, pal.accent, size = Dim.iconSmall)
                    Text(f.name, fontSize = Type.body, maxLines = 1)
                }
                if (query.isEmpty() && !inTrash) DashedButton(if (folder == null) S.get(R.string.lib_folders) else S.get(R.string.lib_subfolders), Ico.FOLDER_PLUS, Modifier, radius = Radius.large) { createIn(folder) }
            }
            val shown = if (inTrash) store.trashedNotes.filter { it.title.contains(query, ignoreCase = true) }.sortedByDescending { it.trashed }
            else store.live
                .filter { (query.isNotEmpty() || it.folderId == folder) && it.title.contains(query, ignoreCase = true) }
                .sortedByDescending { it.updated }
            if (shown.isEmpty()) Text(
                if (query.isNotEmpty()) S.get(R.string.lib_no_notes_match, query) else if (inTrash) S.get(R.string.lib_the_trash_is_empty) else S.get(R.string.lib_no_notes_tap_at),
                fontSize = Type.body, color = pal.muted, modifier = Modifier.padding(top = 24.dp),
            )
            LazyVerticalGrid(GridCells.Adaptive(150.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
                contentPadding = PaddingValues(bottom = 96.dp)) {
                items(shown, key = { it.id }) { NoteCard(store, it, inTrash) { if (!inTrash) open(it) } }
            }
        }
        if (!inTrash) Column(Modifier.align(Alignment.BottomEnd).padding(16.dp, 24.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (fab) {
                if (SampleData.available) FabItem("샘플 데이터 만들기 (디버그)", Ico.CHECK) {
                    fab = false
                    scope.launch(Dispatchers.IO) { SampleData.create(store, (ctx as MainActivity).getPreferences(Context.MODE_PRIVATE)) }
                }
                FabItem(S.get(R.string.lib_import_document), Ico.PDF) { fab = false; importPdf() }
                FabItem(S.get(R.string.lib_new_note), Ico.NOTES) { fab = false; open(store.newNote(folder)) }
            }
            Box(
                Modifier.size(56.dp).shadow(6.dp, RoundedCornerShape(Radius.large)).background(pal.accent, RoundedCornerShape(Radius.large))
                    .clip(RoundedCornerShape(Radius.large)).clickable(role = Role.Button) { fab = !fab }.semantics { contentDescription = if (fab) S.get(R.string.lib_close_create_menu) else S.get(R.string.lib_create) },
                contentAlignment = Alignment.Center,
            ) { LineIcon(if (fab) Ico.CLOSE else Ico.PLUS, pal.onAccent, size = 24.dp, weight = 2.2f) }
        }
    }
}

@Composable
private fun EmptyTrashButton(store: Store) {
    var ask by remember { mutableStateOf(false) }
    if (store.trashedNotes.isNotEmpty()) TextButton(onClick = { ask = true }) { Text(S.get(R.string.lib_empty), color = pal.danger) }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text(S.get(R.string.lib_empty_trash)) },
        text = { Text(S.get(R.string.lib_note_s_will_be, store.trashedNotes.size)) },
        confirmButton = { TextButton(onClick = { ask = false; store.emptyTrash() }) { Text(S.get(R.string.lib_delete_permanently), color = pal.danger) } },
        dismissButton = { TextButton(onClick = { ask = false }) { Text(S.get(R.string.lib_cancel)) } },
    )
}

@Composable
private fun FabItem(label: String, icon: String, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 44.dp).shadow(4.dp, RoundedCornerShape(Radius.medium)).background(pal.surface, RoundedCornerShape(Radius.medium))
            .clip(RoundedCornerShape(Radius.medium)).clickable(onClick = onClick, role = Role.Button).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LineIcon(icon, pal.text, size = Dim.iconMedium)
        Text(label, fontSize = Type.body)
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier, hint: String = S.get(R.string.lib_search_notes)) {
    BasicTextField(
        value, onChange, modifier.height(44.dp), singleLine = true,
        textStyle = TextStyle(fontSize = Type.bodyLarge, color = pal.text), cursorBrush = SolidColor(pal.accent),
        decorationBox = { field ->
            Row(
                Modifier.fillMaxSize().clip(RoundedCornerShape(Radius.medium)).background(pal.surface)
                    .border(1.dp, pal.line, RoundedCornerShape(Radius.medium)).padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LineIcon(Ico.SEARCH, pal.muted, size = Dim.iconMedium)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(hint, fontSize = Type.bodyLarge, color = pal.muted)
                    field()
                }
                if (value.isNotEmpty()) IconBtn(Ico.CLOSE, S.get(R.string.lib_clear_input), { onChange("") }, Modifier.size(36.dp), tint = pal.muted, size = Dim.iconSmall)
            }
        },
    )
}

@Composable
private fun DashedButton(label: String, icon: String, modifier: Modifier, radius: Dp = Radius.medium, onClick: () -> Unit) {
    val c = pal.muted
    Row(
        modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(radius))
            .drawBehind {
                val w = 1.dp.toPx() // 선이 모서리에서 잘리지 않게 반 굵기만큼 안쪽에
                drawRoundRect(
                    c.copy(alpha = 0.5f), Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(radius.toPx() - w / 2),
                    style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                )
            }
            .clickable(onClick = onClick, role = Role.Button).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        LineIcon(icon, c, size = Dim.iconMedium)
        Text(label, fontSize = Type.body, color = c)
    }
}

/**
 * 폴더 고르기 창 (이동/복사). 폴더가 많아도 스크롤과 검색으로.
 * current: 지금 있는 곳 (표시만), disabled: 고를 수 없는 곳 (null = 최상위)
 */
@Composable
private fun FolderPicker(
    store: Store, title: String, rootLabel: String, current: String?, disabled: Set<String?>, confirm: String,
    dismiss: () -> Unit, pick: (String?) -> Unit,
) {
    var chosen by remember { mutableStateOf(false) }
    var sel by remember { mutableStateOf<String?>(null) }
    var q by remember { mutableStateOf("") }
    val rows: List<Pair<Folder?, Int>> =
        if (q.isEmpty()) listOf<Pair<Folder?, Int>>(null to 0) + store.tree()
        else store.folders.filter { it.name.contains(q, ignoreCase = true) }.map { it to 0 }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (store.folders.size > 6) SearchField(q, { q = it }, Modifier.fillMaxWidth(), S.get(R.string.lib_search_folders))
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
                    items(rows, key = { it.first?.id ?: ALL }) { (f, depth) ->
                        val id = f?.id
                        val on = chosen && sel == id
                        val enabled = id !in disabled
                        Row(
                            Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(Radius.medium))
                                .background(if (on) pal.accentSoft else Color.Transparent)
                                .clickable(enabled) { sel = id; chosen = true }
                                .alpha(if (enabled) 1f else 0.4f)
                                .padding(start = 12.dp + 18.dp * depth, end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            LineIcon(if (f == null) Ico.NOTES else Ico.FOLDER, if (on) pal.accent else pal.muted, size = 19.dp)
                            Text(
                                if (f == null) rootLabel else if (q.isEmpty()) f.name else store.path(f.id),
                                Modifier.weight(1f), fontSize = Type.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                            )
                            if (id == current) Text(S.get(R.string.lib_current_location), fontSize = Type.caption, color = pal.muted)
                            if (on) LineIcon(Ico.CHECK, pal.accent, size = Dim.iconMedium, weight = 2.2f)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { pick(sel); dismiss() }, enabled = chosen) { Text(confirm) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(S.get(R.string.lib_cancel)) } },
    )
}

@Composable
fun NameDialog(title: String, initial: String, dismiss: () -> Unit, done: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = { OutlinedTextField(text, { text = it }, singleLine = true) },
        confirmButton = { TextButton(onClick = { if (text.isNotBlank()) done(text.trim()); dismiss() }) { Text(S.get(R.string.lib_ok)) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(S.get(R.string.lib_cancel)) } },
    )
}

private fun displayName(ctx: android.content.Context, uri: Uri): String =
    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    } ?: S.get(R.string.lib_documents)

@Composable
private fun BackupRestoreDialog(
    onDismiss: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(S.get(R.string.lib_back_up_and_restore_2), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(S.get(R.string.lib_save_or_restore_notes), fontSize = Type.body, color = pal.muted)
                Text(S.get(R.string.lib_notes_in_the_backup), fontSize = Type.body, color = pal.muted)
                Text(S.get(R.string.lib_notes_you_deleted_after), fontSize = Type.body, color = pal.danger)
                OutlinedButton(
                    onClick = onBackup,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(Radius.medium)
                ) {
                    LineIcon(Ico.DOWNLOAD, pal.accent, size = Dim.iconMedium)
                    Spacer(Modifier.width(8.dp))
                    Text(S.get(R.string.lib_create_full_backup_file), color = pal.text)
                }
                OutlinedButton(
                    onClick = onRestore,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(Radius.medium)
                ) {
                    LineIcon(Ico.PDF, pal.accent, size = Dim.iconMedium)
                    Spacer(Modifier.width(8.dp))
                    Text(S.get(R.string.lib_restore_from_a_backup), color = pal.text)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(S.get(R.string.lib_close)) }
        }
    )
}
