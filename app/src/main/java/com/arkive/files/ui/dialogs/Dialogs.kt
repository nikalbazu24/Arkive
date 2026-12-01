package com.arkive.files.ui.dialogs

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.arkive.files.BuildConfig
import com.arkive.files.core.FileKind
import com.arkive.files.core.Storage
import com.arkive.files.core.StorageVolume
import com.arkive.files.ui.ArkiveViewModel
import com.arkive.files.ui.Dialog
import com.arkive.files.ui.InputKind
import com.arkive.files.ui.UiState
import com.arkive.files.ui.components.ArkLogo
import com.arkive.files.ui.components.ArkProgress
import com.arkive.files.ui.components.PrimaryButton
import com.arkive.files.ui.components.SoftButton
import com.arkive.files.ui.screens.kindIcon
import com.arkive.files.ui.theme.LocalArk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val fullDate = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("es"))

/** Muestra la ventana activa, centrada, con animación de entrada y salida. */
@Composable
fun DialogHost(state: UiState, vm: ArkiveViewModel) {
    var last by remember { mutableStateOf<Dialog?>(null) }
    if (state.dialog != null) last = state.dialog
    AnimatedVisibility(state.dialog != null, enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) {
        val d = state.dialog ?: last ?: return@AnimatedVisibility
        Box(
            Modifier.fillMaxSize().background(Color(0x9E05060A))
                .clickable(remember { MutableInteractionSource() }, null) { vm.closeDialog() },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.animateEnterExit(enter = scaleIn(tween(220), initialScale = 0.94f), exit = scaleOut(tween(160), targetScale = 0.96f))) {
                DialogContent(d, state, vm)
            }
        }
    }
}

@Composable
private fun DialogContent(d: Dialog, state: UiState, vm: ArkiveViewModel) {
    when (d) {
        is Dialog.FileActions -> FileActionsDialog(d, vm)
        is Dialog.Properties -> PropertiesDialog(d, vm)
        is Dialog.Trash -> TrashDialog(state, vm)
        is Dialog.Duplicates -> DuplicatesDialog(state, vm)
        is Dialog.Analyzer -> AnalyzerDialog(d, state, vm)
        is Dialog.Compress -> CompressDialog(d, vm)
        is Dialog.TextEditor -> TextEditorDialog(d, vm)
        is Dialog.Image -> ImageDialog(d.file, vm)
        is Dialog.Video -> VideoDialog(d.file, vm)
        is Dialog.Pdf -> PdfDialog(d.file, vm)
        is Dialog.ArchiveContent -> ArchiveContentDialog(d, vm)
        is Dialog.Bios -> BiosDialog(state, vm)
        is Dialog.Update -> UpdateDialog(state, vm)
        is Dialog.About -> AboutDialog(vm)
        is Dialog.Migrate -> MigrateDialog(state, vm)
        is Dialog.Input -> InputDialog(d, vm)
        is Dialog.ConfirmDelete -> DeleteDialog(d, vm)
        is Dialog.Password -> PasswordDialog(d, vm)
        is Dialog.Crash -> CrashDialog(d, vm)
        is Dialog.FolderActions -> FolderActionsDialog(d, vm)
    }
}

/** Ventana redondeada estándar. */
@Composable
fun Window(
    title: String,
    onClose: () -> Unit,
    width: Dp = 660.dp,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalArk.current
    BoxWithConstraints(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
        val w = if (maxWidth < width) maxWidth else width
        Column(
            Modifier.width(w).heightIn(max = maxHeight)
                .shadow(28.dp, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp)).background(c.panel)
                .border(1.dp, Color(0x29FFFFFF), RoundedCornerShape(24.dp))
                .clickable(remember { MutableInteractionSource() }, null) {}
                .padding(start = 26.dp, end = 26.dp, top = 22.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                leading?.invoke()
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (subtitle != null) Text(subtitle, color = c.muted, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Surface(onClick = onClose, shape = RoundedCornerShape(12.dp), color = Color.Transparent, contentColor = c.text, modifier = Modifier.size(44.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, "Cerrar") }
                }
            }
            content()
        }
    }
}

@Composable
private fun SmallAction(text: String, onClick: () -> Unit, color: Color? = null) {
    val c = LocalArk.current
    Surface(onClick = onClick, shape = RoundedCornerShape(10.dp), color = Color.Transparent, contentColor = color ?: Color(0xFFD3DCEA)) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 9.dp), fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

// ---------------- Acciones de archivo ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FileActionsDialog(d: Dialog.FileActions, vm: ArkiveViewModel) {
    val c = LocalArk.current
    val e = d.entry
    val (icon, tint) = kindIcon(e)
    val a = d.analysis
    val subtitle = buildList {
        (a?.platform ?: e.platform)?.let { add(it.display) }
        if (e.ext.isNotBlank()) add(e.ext.uppercase())
        add(Storage.formatBytes(e.size))
        if (a != null) add("${a.totalEntries} archivo(s) dentro")
    }.joinToString(" · ")
    Window(e.name, vm::closeDialog, subtitle = subtitle, leading = { Icon(icon, null, Modifier.size(36.dp), tint = tint) }) {
        if (e.kind == FileKind.ARCHIVE) {
            if (a == null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = c.accent, strokeWidth = 2.dp)
                    Text("Leyendo contenido…", color = c.muted, fontSize = 14.sp)
                }
            }
            if (a != null && a.platform != null) {
                val suggested = a.suggestedDir
                val rel = "ROMs/" + suggested.absolutePath.substringAfter("/ROMs/", suggested.absolutePath.substringAfter("/roms/", suggested.name))
                PrimaryButton("Extraer en $rel (recomendado)", { vm.extract(e.file, suggested) }, Modifier.fillMaxWidth())
            } else {
                PrimaryButton("Extraer aquí", { vm.extractHere(e.file) }, Modifier.fillMaxWidth())
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (a?.platform != null) SoftButton("Extraer aquí", { vm.extractHere(e.file) }, Modifier.weight(1f))
                SoftButton("Ver contenido", { a?.let { vm.showArchiveContent(it) } }, Modifier.weight(1f))
                SoftButton("Probar integridad", { vm.testArchive(e.file) }, Modifier.weight(1f))
            }
        } else {
            val primary = when (e.kind) {
                FileKind.APK -> "Instalar"
                FileKind.IMAGE, FileKind.VIDEO, FileKind.PDF -> "Ver"
                FileKind.TEXT -> "Editar"
                else -> "Abrir"
            }
            PrimaryButton(primary, { vm.openFile(e) }, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SoftButton("Abrir con…", { vm.openWith(e.file) }, Modifier.weight(1f))
                SoftButton("Comprimir", { vm.showDialog(Dialog.Compress(listOf(e.file))) }, Modifier.weight(1f))
                SoftButton("Propiedades", { vm.openProperties(e.file) }, Modifier.weight(1f))
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SmallAction("Compartir", { vm.share(listOf(e.file)) })
            SmallAction("Renombrar", { vm.requestRename(e.file) })
            SmallAction("Copiar", { vm.setClipboard(listOf(e.file), com.arkive.files.core.ClipMode.COPY) })
            SmallAction("Mover", { vm.setClipboard(listOf(e.file), com.arkive.files.core.ClipMode.MOVE) })
            if (e.kind == FileKind.ARCHIVE) SmallAction("Propiedades", { vm.openProperties(e.file) })
            SmallAction("Papelera", { vm.requestDelete(listOf(e.file)) }, c.danger)
        }
    }
}

@Composable
private fun ArchiveContentDialog(d: Dialog.ArchiveContent, vm: ArkiveViewModel) {
    val c = LocalArk.current
    val a = d.analysis
    Window(a.file.name, vm::closeDialog, subtitle = "${a.format} · ${a.totalEntries} archivo(s) · ${Storage.formatBytes(a.totalSize)} al extraer" + if (a.encrypted) " · cifrado" else "") {
        LazyColumn(Modifier.heightIn(max = 380.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x33000000))) {
            items(a.entries) { name ->
                val (icon, tint) = kindIcon(Storage.classifyExt(name.substringAfterLast('.', "").lowercase()))
                Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(icon, null, Modifier.size(18.dp), tint = tint)
                    Text(name, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (a.totalEntries > a.entries.size) item { Text("… y ${a.totalEntries - a.entries.size} más", color = c.muted, modifier = Modifier.padding(14.dp)) }
        }
        PrimaryButton(if (a.platform != null) "Extraer en ROMs/${a.platform.folder}" else "Extraer aquí",
            { if (a.platform != null) vm.extract(a.file, a.suggestedDir) else vm.extractHere(a.file) }, Modifier.fillMaxWidth())
    }
}

// ---------------- Opciones de carpeta ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FolderActionsDialog(d: Dialog.FolderActions, vm: ArkiveViewModel) {
    val c = LocalArk.current
    val e = d.entry
    val i = d.info
    val (icon, tint) = kindIcon(e)
    val subtitle = buildList {
        add("Carpeta")
        (i?.platform ?: e.platform)?.let { add(it.display) }
        add("${e.childCount} elementos")
        if (i != null) add(Storage.formatBytes(i.totalSize))
    }.joinToString(" · ")
    Window(e.name, vm::closeDialog, width = 680.dp, subtitle = subtitle, leading = { Icon(icon, null, Modifier.size(36.dp), tint = tint) }) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x40000000)).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PropRow("Ubicación", e.file.parent ?: "")
            if (i == null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(Modifier.size(16.dp), color = c.accent, strokeWidth = 2.dp)
                    Text("Midiendo contenido…", color = c.muted, fontSize = 14.sp)
                }
            } else {
                PropRow("Contenido", "${i.files} archivo(s) y ${i.folders} carpeta(s)" + if (i.archives > 0) " · ${i.archives} comprimido(s)" else "")
                PropRow("Tamaño total", Storage.formatBytes(i.totalSize))
                PropRow("Modificada", fullDate.format(Date(i.modified)))
                i.platform?.let { PropRow("Consola", it.display + (i.emulator?.let { em -> " · $em" } ?: " · sin emulador detectado")) }
            }
        }
        PrimaryButton("Abrir carpeta", { vm.closeDialog(); vm.openDirectory(e.file) }, Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SoftButton("Pantalla doble", { vm.openDual(e.file) }, Modifier.weight(1f))
            if ((i?.archives ?: 0) > 0) SoftButton("Extraer todo aquí", { vm.extractAllIn(e.file) }, Modifier.weight(1f))
            SoftButton("Comprimir", { vm.showDialog(Dialog.Compress(listOf(e.file))) }, Modifier.weight(1f))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SmallAction("Copiar", { vm.setClipboard(listOf(e.file), com.arkive.files.core.ClipMode.COPY) })
            SmallAction("Mover", { vm.setClipboard(listOf(e.file), com.arkive.files.core.ClipMode.MOVE) })
            SmallAction("Renombrar", { vm.requestRename(e.file) })
            SmallAction(if (vm.isPinned(e.file)) "Quitar de Inicio" else "Fijar en Inicio", { vm.togglePin(e.file); vm.closeDialog() })
            SmallAction("Propiedades", { vm.openProperties(e.file) })
            SmallAction("Papelera", { vm.requestDelete(listOf(e.file)) }, c.danger)
        }
    }
}

// ---------------- Propiedades ----------------

@Composable
private fun PropertiesDialog(d: Dialog.Properties, vm: ArkiveViewModel) {
    val c = LocalArk.current
    val p = d.props
    val clip = LocalClipboardManager.current
    Window(p.file.name, vm::closeDialog, subtitle = p.file.parent) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PropRow("Tamaño", Storage.formatBytes(p.size) + if (p.isDirectory) " · ${p.childCount} elementos" else "")
            PropRow("Modificado", fullDate.format(Date(p.modified)))
            PropRow("Tipo", p.mime)
            PropRow("Permisos", p.permissions)
            if (!p.isDirectory) {
                if (p.computing) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = c.accent, strokeWidth = 2.dp)
                        Text("Calculando huellas (MD5, SHA-1, SHA-256, CRC32)…", color = c.muted, fontSize = 14.sp)
                    }
                } else {
                    listOf("MD5" to p.md5, "SHA-1" to p.sha1, "SHA-256" to p.sha256, "CRC32" to p.crc32).forEach { (k, v) ->
                        if (v != null) Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(k, color = c.muted, fontSize = 12.sp)
                                Text(v, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                            }
                            SmallAction("Copiar", { clip.setText(AnnotatedString(v)); vm.toast("$k copiado") })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PropRow(k: String, v: String) {
    val c = LocalArk.current
    Row {
        Text(k, color = c.muted, modifier = Modifier.width(120.dp), fontSize = 14.sp)
        Text(v, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
}

// ---------------- Papelera ----------------

@Composable
private fun TrashDialog(state: UiState, vm: ArkiveViewModel) {
    val c = LocalArk.current
    Window("Papelera", vm::closeDialog, subtitle = "${state.trash.size} elemento(s) · ${Storage.formatBytes(state.trash.sumOf { it.size })}") {
        if (state.trash.isEmpty()) {
            Text("La papelera está vacía. Lo que borres aparecerá aquí para poder restaurarlo.", color = c.muted)
        } else {
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(state.trash, key = { it.trashedPath }) { t ->
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val (icon, tint) = kindIcon(if (t.isDirectory) FileKind.FOLDER else Storage.classifyExt(t.name.substringAfterLast('.', "").lowercase()))
                        Icon(icon, null, tint = tint)
                        Column(Modifier.weight(1f)) {
                            Text(t.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${Storage.formatBytes(t.size)} · ${fullDate.format(Date(t.deletedAt))}", color = c.muted, fontSize = 12.sp)
                        }
                        SoftButton("Restaurar", { vm.restore(t) })
                        SmallAction("Borrar", { vm.deleteForever(t) }, c.danger)
                    }
                }
            }
            SoftButton("Vaciar papelera", vm::emptyTrash, Modifier.fillMaxWidth(), tint = c.danger, outlined = true)
        }
    }
}

// ---------------- Duplicados ----------------

@Composable
private fun DuplicatesDialog(state: UiState, vm: ArkiveViewModel) {
    val c = LocalArk.current
    val wasted = state.duplicates.sumOf { it.sizePerCopy * it.redundant.size }
    Window("Archivos duplicados", vm::closeDialog,
        subtitle = if (state.scanningDuplicates) state.duplicateStatus else "${state.duplicates.size} grupo(s) · ${Storage.formatBytes(wasted)} recuperables") {
        if (state.scanningDuplicates) {
            ArkProgress(null)
        } else if (state.duplicates.isEmpty()) {
            Text("No encontré copias idénticas (de 1 MB o más).", color = c.muted)
        } else {
            Text("Cada copia está verificada por hash. Se conserva la más antigua; las demás van a la Papelera.", color = c.muted, fontSize = 14.sp)
            LazyColumn(Modifier.heightIn(max = 340.dp)) {
                items(state.duplicates, key = { it.id + it.keep.absolutePath }) { g ->
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Text(g.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Se queda: ${g.keep.parent}", color = c.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        g.redundant.forEach { Text("Copia: ${it.parent}", color = c.danger, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        Text("${Storage.formatBytes(g.sizePerCopy)} por copia", color = c.faint, fontSize = 12.sp)
                    }
                }
            }
            PrimaryButton("Enviar ${state.duplicates.sumOf { it.redundant.size }} copia(s) a la Papelera", { vm.deleteDuplicates(state.duplicates) }, Modifier.fillMaxWidth())
        }
    }
}

// ---------------- Análisis de espacio ----------------

@Composable
private fun AnalyzerDialog(d: Dialog.Analyzer, state: UiState, vm: ArkiveViewModel) {
    val c = LocalArk.current
    val v = d.volume
    Window("Espacio en ${v.label}", vm::closeDialog, width = 760.dp,
        subtitle = "${Storage.formatBytes(v.used)} usados de ${Storage.formatBytes(v.total)} · ${Storage.formatBytes(v.free)} libres") {
        ArkProgress(v.fraction)
        val b = state.breakdown
        if (state.analyzing || b == null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(Modifier.size(18.dp), color = c.accent, strokeWidth = 2.dp)
                Text("Midiendo carpetas…", color = c.muted)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.heightIn(max = 400.dp)) {
                UsageList("Carpetas más pesadas", b.topFolders, v.used, Modifier.weight(1f)) { vm.closeDialog(); vm.openDirectory(it) }
                UsageList("Archivos más grandes", b.largestFiles, v.used, Modifier.weight(1f)) { vm.closeDialog(); it.parentFile?.let(vm::openDirectory) }
            }
        }
    }
}

@Composable
private fun UsageList(title: String, items: List<com.arkive.files.core.UsageItem>, total: Long, modifier: Modifier, onOpen: (File) -> Unit) {
    val c = LocalArk.current
    Column(modifier) {
        Text(title, color = c.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        LazyColumn {
            items(items) { u ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onOpen(u.file) }.padding(vertical = 7.dp, horizontal = 6.dp)) {
                    Row {
                        Text(u.file.name, Modifier.weight(1f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(Storage.formatBytes(u.size), color = c.muted, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    ArkProgress(if (total > 0) u.size.toFloat() / total else 0f, height = 4.dp)
                }
            }
        }
    }
}

// ---------------- Comprimir ----------------

@Composable
private fun CompressDialog(d: Dialog.Compress, vm: ArkiveViewModel) {
    val c = LocalArk.current
    var name by remember { mutableStateOf(if (d.targets.size == 1) d.targets[0].nameWithoutExtension else "Archivos") }
    var format by remember { mutableStateOf("zip") }
    var password by remember { mutableStateOf("") }
    Window("Comprimir ${d.targets.size} elemento(s)", vm::closeDialog, subtitle = "Crea un .zip (con contraseña AES-256 opcional) o un .7z (LZMA2)") {
        Field("Nombre del archivo", name) { name = it }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("zip" to ".zip", "7z" to ".7z").forEach { (f, label) ->
                Surface(onClick = { format = f }, shape = RoundedCornerShape(10.dp),
                    color = if (format == f) c.accent else Color.Transparent, contentColor = if (format == f) c.onAccent else c.text,
                    border = if (format == f) null else androidx.compose.foundation.BorderStroke(1.dp, c.border)) {
                    Text(label, Modifier.padding(horizontal = 18.dp, vertical = 10.dp), fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (format == "zip") Field("Contraseña (opcional)", password, password = true) { password = it }
        PrimaryButton("Comprimir", { vm.compress(d.targets, name, format, password.ifBlank { null }) }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Field(label: String, value: String, password: Boolean = false, onChange: (String) -> Unit) {
    val c = LocalArk.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = c.muted, fontSize = 13.sp)
        BasicTextField(
            value, onChange, singleLine = true, textStyle = TextStyle(color = c.text, fontSize = 16.sp), cursorBrush = SolidColor(c.accent),
            visualTransformation = if (password) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x33000000)).border(1.dp, c.border, RoundedCornerShape(12.dp)).padding(14.dp),
        )
    }
}

// ---------------- Editor de texto ----------------

@Composable
private fun TextEditorDialog(d: Dialog.TextEditor, vm: ArkiveViewModel) {
    val c = LocalArk.current
    var text by remember(d.file) { mutableStateOf(d.content) }
    Window("Editor rápido · ${d.file.name}", vm::closeDialog, width = 900.dp) {
        BasicTextField(
            text, { text = it }, textStyle = TextStyle(color = c.text, fontSize = 14.sp, fontFamily = FontFamily.Monospace), cursorBrush = SolidColor(c.accent),
            modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 440.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x40000000)).padding(14.dp)
                .verticalScroll(rememberScrollState()),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SoftButton("Cancelar", vm::closeDialog, Modifier.weight(1f), outlined = true)
            PrimaryButton("Guardar cambios", { vm.saveText(d.file, text) }, Modifier.weight(1f))
        }
    }
}

// ---------------- Visores ----------------

@Composable
private fun ImageDialog(file: File, vm: ArkiveViewModel) {
    val bmp by produceState<Bitmap?>(null, file) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, o)
                var s = 1
                while (o.outWidth / (s * 2) >= 2048 || o.outHeight / (s * 2) >= 2048) s *= 2
                BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = s })
            }.getOrNull()
        }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var ox by remember { mutableFloatStateOf(0f) }
    var oy by remember { mutableFloatStateOf(0f) }
    Window(file.name, vm::closeDialog, width = 1000.dp) {
        Box(Modifier.fillMaxWidth().heightIn(min = 300.dp, max = 560.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
            val b = bmp
            if (b == null) CircularProgressIndicator(color = LocalArk.current.accent)
            else Image(b.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()
                .pointerInput(Unit) { detectTransformGestures { _, pan, zoom, _ -> scale = (scale * zoom).coerceIn(1f, 6f); ox += pan.x; oy += pan.y } }
                .graphicsLayer(scaleX = scale, scaleY = scale, translationX = ox, translationY = oy))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SoftButton("Compartir", { vm.share(listOf(file)) }, Modifier.weight(1f))
            SoftButton("Abrir con…", { vm.openWith(file) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun VideoDialog(file: File, vm: ArkiveViewModel) {
    Window(file.name, vm::closeDialog, width = 1000.dp) {
        Box(Modifier.fillMaxWidth().height(460.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black)) {
            AndroidView(factory = { ctx ->
                VideoView(ctx).apply {
                    val mc = MediaController(ctx)
                    mc.setAnchorView(this)
                    setMediaController(mc)
                    setVideoPath(file.absolutePath)
                    setOnPreparedListener { start() }
                }
            }, modifier = Modifier.fillMaxSize(), onRelease = { it.stopPlayback() })
        }
        SoftButton("Abrir con otra app", { vm.openWith(file) }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun PdfDialog(file: File, vm: ArkiveViewModel) {
    val c = LocalArk.current
    var page by remember { mutableIntStateOf(0) }
    val renderer = remember(file) {
        runCatching { PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)) }.getOrNull()
    }
    DisposableEffect(renderer) { onDispose { runCatching { renderer?.close() } } }
    val count = renderer?.pageCount ?: 0
    val bmp by produceState<Bitmap?>(null, page, renderer) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                synchronized(renderer!!) {
                    renderer.openPage(page).use { p ->
                        val scale = 2
                        val b = Bitmap.createBitmap(p.width * scale, p.height * scale, Bitmap.Config.ARGB_8888)
                        b.eraseColor(android.graphics.Color.WHITE)
                        p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        b
                    }
                }
            }.getOrNull()
        }
    }
    Window(file.name, vm::closeDialog, width = 900.dp, subtitle = if (count > 0) "Página ${page + 1} de $count" else "No se pudo abrir el PDF") {
        Box(Modifier.fillMaxWidth().heightIn(min = 300.dp, max = 520.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF2A2F38)), contentAlignment = Alignment.Center) {
            val b = bmp
            if (b != null) Image(b.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            else if (count > 0) CircularProgressIndicator(color = c.accent)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SoftButton("Anterior", { if (page > 0) page-- }, Modifier.weight(1f))
            SoftButton("Siguiente", { if (page < count - 1) page++ }, Modifier.weight(1f))
            SoftButton("Abrir con…", { vm.openWith(file) }, Modifier.weight(1f), outlined = true)
        }
    }
}

// ---------------- BIOS ----------------

@Composable
private fun BiosDialog(state: UiState, vm: ArkiveViewModel) {
    val c = LocalArk.current
    Window("Verificar BIOS", vm::closeDialog, subtitle = "Busca en BIOS/, bios/ y RetroArch/system y compara el MD5 con las BIOS conocidas") {
        if (state.scanningBios) ArkProgress(null)
        else if (state.bios.isEmpty()) Text("No encontré archivos BIOS. Ponlos en una carpeta llamada BIOS en la raíz de tu almacenamiento.", color = c.muted)
        else LazyColumn(Modifier.heightIn(max = 400.dp)) {
            items(state.bios, key = { it.file.absolutePath }) { b ->
                Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(if (b.valid) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline, null, tint = if (b.valid) Color(0xFF00E676) else c.faint)
                    Column(Modifier.weight(1f)) {
                        Text(b.file.name, fontWeight = FontWeight.Medium)
                        Text(b.system, color = if (b.valid) c.text else c.muted, fontSize = 13.sp)
                        Text("MD5 ${b.md5}", color = c.faint, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
    }
}

// ---------------- Migración ----------------

@Composable
private fun MigrateDialog(state: UiState, vm: ArkiveViewModel) {
    val c = LocalArk.current
    val vols = state.volumes
    var from by remember { mutableStateOf<StorageVolume?>(vols.firstOrNull { !it.removable }) }
    var to by remember { mutableStateOf<StorageVolume?>(vols.lastOrNull { it.removable }) }
    Window("Pasar a microSD nueva", vm::closeDialog, subtitle = "Copia ROMs, BIOS, Saves y RetroArch. Lo que ya está igual se salta.") {
        if (vols.size < 2) {
            Text("Conecta una microSD para usar esta herramienta.", color = c.muted)
        } else {
            Text("Desde", color = c.muted, fontSize = 13.sp)
            VolumePicker(vols, from) { from = it }
            Text("Hacia", color = c.muted, fontSize = 13.sp)
            VolumePicker(vols, to) { to = it }
            val f = from; val t = to
            PrimaryButton("Copiar", { if (f != null && t != null && f != t) vm.migrate(f, t) }, Modifier.fillMaxWidth(), enabled = f != null && t != null && f != t)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VolumePicker(vols: List<StorageVolume>, selected: StorageVolume?, onPick: (StorageVolume) -> Unit) {
    val c = LocalArk.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        vols.forEach { v ->
            val sel = v == selected
            Surface(onClick = { onPick(v) }, shape = RoundedCornerShape(10.dp), color = if (sel) c.accent else Color.Transparent,
                contentColor = if (sel) c.onAccent else c.text, border = if (sel) null else androidx.compose.foundation.BorderStroke(1.dp, c.border)) {
                Text("${v.label} · ${Storage.formatBytes(v.free)} libres", Modifier.padding(horizontal = 14.dp, vertical = 10.dp), fontSize = 14.sp)
            }
        }
    }
}

// ---------------- Actualización ----------------

@Composable
private fun UpdateDialog(state: UiState, vm: ArkiveViewModel) {
    val c = LocalArk.current
    val u = state.update
    Window("Actualizador de Arkive", vm::closeDialog, subtitle = "Versión instalada: ${u?.currentVersion ?: BuildConfig.VERSION_NAME}") {
        when {
            state.checkingUpdate -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(Modifier.size(18.dp), color = c.accent, strokeWidth = 2.dp); Text("Conectando con GitHub…", color = c.muted)
            }
            state.updateError != null && !state.downloadingUpdate -> Text("No se pudo revisar: ${state.updateError}", color = c.danger)
            u == null -> {}
            u.available -> {
                Text("Hay una versión nueva: ${u.latestVersion}", fontWeight = FontWeight.SemiBold)
                if (u.notes.isNotBlank()) Text(u.notes.take(800), color = c.muted, fontSize = 14.sp, modifier = Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState()))
                if (state.downloadingUpdate) { ArkProgress(state.updateProgress); Text("Descargando ${(state.updateProgress * 100).toInt()} %", color = c.muted, fontSize = 13.sp) }
                else PrimaryButton("Descargar e instalar", vm::downloadUpdate, Modifier.fillMaxWidth())
            }
            else -> Text("Ya tienes la última versión (${u.latestVersion.ifBlank { u.currentVersion }}).", color = c.muted)
        }
    }
}

@Composable
private fun AboutDialog(vm: ArkiveViewModel) {
    val c = LocalArk.current
    Window("Arkive", vm::closeDialog, subtitle = "Versión ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", leading = { ArkLogo(52.dp) }) {
        Text("Gestor de archivos y descompresor pensado para consolas Android. Extrae tus juegos directo en su carpeta de ROMs, ordena, limpia y respalda.", color = c.muted)
        Text("Hecho por Nicolás · github.com/${BuildConfig.GITHUB_REPO}", color = c.text, fontSize = 14.sp)
        Text("Motores: 7-Zip-JBinding, zip4j, Apache Commons Compress.", color = c.faint, fontSize = 13.sp)
    }
}

// ---------------- Entradas simples ----------------

@Composable
private fun InputDialog(d: Dialog.Input, vm: ArkiveViewModel) {
    var value by remember(d) { mutableStateOf(d.initial) }
    Window(d.title, vm::closeDialog, width = 520.dp) {
        Field(if (d.kind == InputKind.NEW_FOLDER) "Nombre de la carpeta" else "Nuevo nombre", value) { value = it }
        PrimaryButton(if (d.kind == InputKind.NEW_FOLDER) "Crear" else "Guardar", { vm.submitInput(d, value) }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun DeleteDialog(d: Dialog.ConfirmDelete, vm: ArkiveViewModel) {
    val c = LocalArk.current
    val label = if (d.files.size == 1) d.files[0].name else "${d.files.size} elementos"
    Window("Eliminar $label", vm::closeDialog, width = 540.dp, subtitle = "Puedes moverlo a la Papelera para recuperarlo luego") {
        PrimaryButton("Mover a la Papelera (recomendado)", { vm.deleteFiles(d.files, permanent = false) }, Modifier.fillMaxWidth())
        SoftButton("Eliminar permanentemente", { vm.deleteFiles(d.files, permanent = true) }, Modifier.fillMaxWidth(), tint = c.danger, outlined = true)
    }
}

@Composable
private fun PasswordDialog(d: Dialog.Password, vm: ArkiveViewModel) {
    var pass by remember { mutableStateOf("") }
    Window("Contraseña del archivo", vm::closeDialog, width = 520.dp, subtitle = d.archive.name) {
        Field("Contraseña", pass, password = true) { pass = it }
        PrimaryButton("Extraer", { vm.extract(d.archive, d.target, pass) }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun CrashDialog(d: Dialog.Crash, vm: ArkiveViewModel) {
    val c = LocalArk.current
    Window("Arkive tuvo un problema", vm::closeDialog, width = 560.dp, subtitle = "Se guardó un reporte con los detalles técnicos") {
        Text("Envíalo para que se pueda corregir en la próxima versión. Se abrirá GitHub con el reporte ya escrito.", color = c.muted)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SoftButton("Descartar", { vm.discardReport(d.report) }, Modifier.weight(1f), outlined = true)
            PrimaryButton("Enviar reporte", { vm.sendReport(d.report) }, Modifier.weight(1f))
        }
    }
}
