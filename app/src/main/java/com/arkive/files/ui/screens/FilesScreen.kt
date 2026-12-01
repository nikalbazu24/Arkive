package com.arkive.files.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ThumbnailUtils
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkive.files.core.ClipMode
import com.arkive.files.core.FileCategory
import com.arkive.files.core.FileEntry
import com.arkive.files.core.FileKind
import com.arkive.files.core.SortBy
import com.arkive.files.core.Storage
import com.arkive.files.core.ViewMode
import com.arkive.files.ui.ArkiveViewModel
import com.arkive.files.ui.UiState
import com.arkive.files.ui.components.IconSquareButton
import com.arkive.files.ui.components.PlatformPill
import com.arkive.files.ui.components.SoftButton
import com.arkive.files.ui.theme.LocalArk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun kindIcon(e: FileEntry): Pair<ImageVector, Color> = kindIcon(e.kind, e.platform?.color?.let { Color(it) })

fun kindIcon(kind: FileKind, platformColor: Color? = null): Pair<ImageVector, Color> = when (kind) {
    FileKind.FOLDER -> Icons.Rounded.Folder to (platformColor ?: Color(0xFFC9D2DE))
    FileKind.IMAGE -> Icons.Rounded.Image to Color(FileCategory.IMAGES.color)
    FileKind.VIDEO -> Icons.Rounded.Videocam to Color(FileCategory.VIDEOS.color)
    FileKind.AUDIO -> Icons.Rounded.MusicNote to Color(FileCategory.AUDIO.color)
    FileKind.ARCHIVE -> Icons.Rounded.Archive to Color(FileCategory.ARCHIVES.color)
    FileKind.APK -> Icons.Rounded.Android to Color(FileCategory.APKS.color)
    FileKind.PDF -> Icons.Rounded.PictureAsPdf to Color(FileCategory.DOCUMENTS.color)
    FileKind.TEXT -> Icons.AutoMirrored.Rounded.Article to Color(FileCategory.DOCUMENTS.color)
    FileKind.DOCUMENT -> Icons.Rounded.Description to Color(FileCategory.DOCUMENTS.color)
    FileKind.ROM -> Icons.Rounded.SportsEsports to (platformColor ?: Color(0xFFC9D2DE))
    FileKind.OTHER -> Icons.AutoMirrored.Rounded.InsertDriveFile to Color(0xFF9AA6B8)
}

private val thumbCache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

@Composable
fun rememberThumbnail(file: File, kind: FileKind, px: Int = 256): Bitmap? {
    if (kind != FileKind.IMAGE && kind != FileKind.VIDEO) return null
    val key = file.absolutePath + ":" + file.lastModified() + ":" + px
    val bmp by produceState<Bitmap?>(thumbCache.get(key), key) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val b = if (kind == FileKind.VIDEO) {
                        if (Build.VERSION.SDK_INT >= 29) ThumbnailUtils.createVideoThumbnail(file, Size(px, px), null) else null
                    } else {
                        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(file.absolutePath, opts)
                        var sample = 1
                        while (opts.outWidth / (sample * 2) >= px && opts.outHeight / (sample * 2) >= px) sample *= 2
                        BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
                    }
                    b?.also { thumbCache.put(key, it) }
                }.getOrNull()
            }
        }
    }
    return bmp
}

private val dateFmt = SimpleDateFormat("dd MMM yyyy · HH:mm", Locale("es"))

@Composable
fun FilesScreen(state: UiState, vm: ArkiveViewModel) {
    val c = LocalArk.current
    val entries = state.visibleEntries
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, top = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Header(state, vm)
            if (state.searchVisible) SearchField(state.searchQuery, vm::setSearch)
            state.clipboard?.let { clip ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.accent.copy(alpha = 0.14f))
                        .border(1.dp, c.accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp)).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(if (clip.mode == ClipMode.COPY) Icons.Rounded.ContentCopy else Icons.AutoMirrored.Rounded.ArrowForward, null, tint = c.accentText)
                    Text("${clip.files.size} elemento(s) para ${if (clip.mode == ClipMode.COPY) "copiar" else "mover"}", Modifier.weight(1f), fontWeight = FontWeight.Medium)
                    if (state.currentDir != null) SoftButton("Pegar aquí", vm::pasteHere, icon = Icons.Rounded.ContentPaste, tint = c.accentText)
                    SoftButton("Cancelar", vm::cancelClipboard, outlined = true)
                }
            }
            state.activeTask?.let { TaskCard(it, vm::cancelActiveTask) }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.accent) }
                    entries.isEmpty() -> EmptyState(if (state.searchQuery.isNotBlank()) "Nada coincide con “${state.searchQuery}”" else "Esta carpeta está vacía")
                    state.viewMode == ViewMode.GRID -> FileGrid(entries, state, vm)
                    else -> FileList(entries, state, vm)
                }
            }
        }
        AnimatedVisibility(
            state.selecting, modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
        ) { SelectionBar(state, vm) }
    }
}

@Composable
private fun Header(state: UiState, vm: ArkiveViewModel) {
    val c = LocalArk.current
    var sortOpen by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.currentDir != null || state.category != null) {
            IconSquareButton(Icons.Rounded.ArrowUpward, "Subir", { vm.navigateUp() })
        }
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val parts = state.locationTitle.split('/').filter { it.isNotBlank() }
            parts.forEachIndexed { i, p ->
                val last = i == parts.lastIndex
                Text(p, color = if (last) c.text else c.muted, fontSize = if (last) 24.sp else 15.sp,
                    fontWeight = if (last) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                if (!last) Text("›", color = c.muted)
            }
        }
        IconSquareButton(Icons.Rounded.Search, "Buscar", { vm.setSearchVisible(!state.searchVisible) }, active = state.searchVisible)
        Box {
            SoftButton(state.sortBy.label, { sortOpen = true }, icon = Icons.Rounded.Sort, outlined = true)
            DropdownMenu(sortOpen, { sortOpen = false }, containerColor = c.panel) {
                SortBy.entries.forEach { s ->
                    DropdownMenuItem(
                        text = { Text(s.label + if (s == state.sortBy) (if (state.ascending) "  ↑" else "  ↓") else "") },
                        onClick = { vm.setSort(s); sortOpen = false },
                    )
                }
            }
        }
        IconSquareButton(if (state.viewMode == ViewMode.LIST) Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.List, "Cambiar vista", vm::toggleViewMode)
        Surface(
            onClick = vm::startSelecting, shape = RoundedCornerShape(12.dp),
            color = if (state.selecting) c.accent else Color.Transparent, contentColor = if (state.selecting) c.onAccent else c.text,
            border = if (state.selecting) null else androidx.compose.foundation.BorderStroke(1.dp, c.border), modifier = Modifier.height(46.dp),
        ) {
            Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { Text("Seleccionar", fontWeight = FontWeight.Medium) }
        }
        Box {
            IconSquareButton(Icons.Rounded.MoreVert, "Más opciones", { moreOpen = true })
            DropdownMenu(moreOpen, { moreOpen = false }, containerColor = c.panel) {
                if (state.currentDir != null) DropdownMenuItem(text = { Text("Nueva carpeta") }, leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, null) },
                    onClick = { moreOpen = false; vm.requestNewFolder() })
                DropdownMenuItem(text = { Text("Seleccionar todo") }, leadingIcon = { Icon(Icons.Rounded.SelectAll, null) },
                    onClick = { moreOpen = false; vm.selectAll() })
                DropdownMenuItem(text = { Text(if (state.showHidden) "Ocultar archivos ocultos" else "Mostrar archivos ocultos") },
                    leadingIcon = { Icon(if (state.showHidden) Icons.Rounded.UnfoldLess else Icons.Rounded.Visibility, null) },
                    onClick = { moreOpen = false; vm.setShowHidden(!state.showHidden) })
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val c = LocalArk.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(
        Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(14.dp)).background(c.card).border(1.dp, c.border, RoundedCornerShape(14.dp)).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Rounded.Search, null, tint = c.muted)
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text("Buscar en esta carpeta", color = c.muted)
            BasicTextField(query, onChange, singleLine = true, textStyle = TextStyle(color = c.text, fontSize = 16.sp),
                cursorBrush = SolidColor(c.accent), modifier = Modifier.fillMaxWidth().focusRequester(focus))
        }
        if (query.isNotEmpty()) Icon(Icons.Rounded.Close, "Borrar", Modifier.clip(CircleShape).clickable { onChange("") }.padding(4.dp), tint = c.muted)
    }
}

@Composable
private fun EmptyState(text: String) {
    val c = LocalArk.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Rounded.Folder, null, Modifier.size(48.dp), tint = c.faint)
            Text(text, color = c.muted)
        }
    }
}

private fun meta(e: FileEntry): String = if (e.isDirectory) "${e.childCount} elementos" else Storage.formatBytes(e.size)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileList(entries: List<FileEntry>, state: UiState, vm: ArkiveViewModel) {
    val c = LocalArk.current
    LazyColumn(
        Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp, 18.dp, 0.dp, 0.dp)).background(c.card).border(1.dp, c.border, RoundedCornerShape(18.dp, 18.dp, 0.dp, 0.dp)),
        contentPadding = PaddingValues(bottom = if (state.selecting) 100.dp else 24.dp),
    ) {
        items(entries, key = { it.path }) { e ->
            val selected = e.path in state.selected
            val (icon, tint) = kindIcon(e)
            Row(
                Modifier.fillMaxWidth()
                    .background(if (selected) c.accent.copy(alpha = 0.12f) else Color.Transparent)
                    .combinedClickable(onClick = { vm.onEntryClick(e) }, onLongClick = { vm.onEntryLongClick(e) })
                    .heightIn(min = 62.dp).padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (state.selecting) SelectDot(selected)
                val thumb = rememberThumbnail(e.file, e.kind, 128)
                if (thumb != null) {
                    Image(thumb.asImageBitmap(), null, Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                } else {
                    Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(24.dp), tint = tint) }
                }
                Column(Modifier.weight(1f)) {
                    Text(e.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(dateFmt.format(Date(e.lastModified)), color = c.faint, fontSize = 12.sp, maxLines = 1)
                }
                e.platform?.let { if (!e.isDirectory || state.currentDir?.name?.lowercase() == "roms") PlatformPill(it.short, Color(it.color)) }
                Text(meta(e), color = c.muted, fontSize = 14.sp, modifier = Modifier.width(96.dp), maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(Color(0x12FFFFFF)))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileGrid(entries: List<FileEntry>, state: UiState, vm: ArkiveViewModel) {
    val c = LocalArk.current
    LazyVerticalGrid(
        GridCells.Adaptive(150.dp), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = if (state.selecting) 100.dp else 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(entries, key = { it.path }) { e ->
            val selected = e.path in state.selected
            val (icon, tint) = kindIcon(e)
            Column(
                Modifier.clip(RoundedCornerShape(16.dp))
                    .background(if (selected) c.accent.copy(alpha = 0.16f) else c.card)
                    .border(1.dp, if (selected) c.accent.copy(alpha = 0.5f) else c.border, RoundedCornerShape(16.dp))
                    .combinedClickable(onClick = { vm.onEntryClick(e) }, onLongClick = { vm.onEntryLongClick(e) })
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.fillMaxWidth().aspectRatio(1.3f).clip(RoundedCornerShape(10.dp)).background(Color(0x0FFFFFFF)), contentAlignment = Alignment.Center) {
                    val thumb = rememberThumbnail(e.file, e.kind)
                    if (thumb != null) Image(thumb.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Icon(icon, null, Modifier.size(40.dp), tint = tint)
                    if (state.selecting) Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) { SelectDot(selected) }
                    e.platform?.let { Box(Modifier.align(Alignment.BottomStart).padding(6.dp)) { PlatformPill(it.short, Color(it.color)) } }
                }
                Text(e.name, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                Text(meta(e), color = c.muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun SelectDot(selected: Boolean) {
    val c = LocalArk.current
    if (selected) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = c.onAccent)
        }
    } else {
        Box(Modifier.size(24.dp).clip(CircleShape).border(2.dp, c.faint, CircleShape))
    }
}

@Composable
private fun SelectionBar(state: UiState, vm: ArkiveViewModel) {
    val c = LocalArk.current
    val files = state.selected.map(::File)
    Row(
        Modifier.padding(horizontal = 28.dp, vertical = 20.dp).fillMaxWidth()
            .shadow(20.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp)).background(c.panel)
            .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(18.dp)).padding(start = 22.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("${state.selected.size} seleccionado(s)", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1)
        val enabled = files.isNotEmpty()
        BarAction(Icons.Rounded.ContentCopy, "Copiar", enabled) { vm.copySelected() }
        BarAction(Icons.AutoMirrored.Rounded.ArrowForward, "Mover", enabled) { vm.moveSelected() }
        BarAction(Icons.Rounded.UnfoldLess, "Comprimir", enabled) { vm.showDialog(com.arkive.files.ui.Dialog.Compress(files)) }
        BarAction(Icons.Rounded.Delete, "Papelera", enabled, c.danger) { vm.requestDelete(files) }
        Surface(onClick = vm::clearSelection, shape = RoundedCornerShape(12.dp), color = Color.Transparent, contentColor = c.text, modifier = Modifier.size(48.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, "Cerrar selección") }
        }
    }
}

@Composable
private fun BarAction(icon: ImageVector, label: String, enabled: Boolean, tint: Color? = null, onClick: () -> Unit) {
    val c = LocalArk.current
    Surface(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(12.dp), color = Color.Transparent,
        contentColor = if (enabled) tint ?: c.text else c.faint, modifier = Modifier.height(48.dp)) {
        Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, Modifier.size(20.dp))
            Text(label, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}
