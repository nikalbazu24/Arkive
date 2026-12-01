package com.arkive.files.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkive.files.core.FileCategory
import com.arkive.files.core.Storage
import com.arkive.files.core.StorageVolume
import com.arkive.files.core.TransferTask
import com.arkive.files.ui.ArkiveViewModel
import com.arkive.files.ui.UiState
import com.arkive.files.ui.components.ArkCard
import com.arkive.files.ui.components.ArkLogo
import com.arkive.files.ui.components.ArkProgress
import com.arkive.files.ui.components.SectionTitle
import com.arkive.files.ui.components.SoftButton
import com.arkive.files.ui.components.TintedIcon
import com.arkive.files.ui.theme.LocalArk

@Composable
fun HomeScreen(state: UiState, vm: ArkiveViewModel) {
    val c = LocalArk.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val compact = maxWidth < 640.dp
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = if (compact) 16.dp else 30.dp, vertical = if (compact) 14.dp else 26.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 22.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 16.dp)) {
            if (!compact) ArkLogo(56.dp)
            Column {
                Text("Arkive", style = if (compact) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineLarge, color = c.text)
                if (!compact) Text("ARCHIVOS · COMPRIMIDOS · CONSOLAS", style = MaterialTheme.typography.labelSmall, color = c.muted)
            }
            Surface(
                onClick = { vm.setTab(com.arkive.files.ui.Tab.FILES); vm.setSearchVisible(true) },
                shape = RoundedCornerShape(14.dp), color = c.card, contentColor = c.muted,
                border = androidx.compose.foundation.BorderStroke(1.dp, c.border),
                modifier = Modifier.padding(start = if (compact) 4.dp else 16.dp).weight(1f).height(if (compact) 42.dp else 52.dp),
            ) {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.Search, null, Modifier.size(20.dp))
                    Text("Buscar archivos, juegos y carpetas", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        state.activeTask?.let { TaskCard(it, vm::cancelActiveTask) }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle("Almacenamiento")
            AdaptiveGrid(state.volumes, minWidth = if (compact) 220.dp else 330.dp, spacing = if (compact) 10.dp else 16.dp) { v -> VolumeCard(v, compact, { vm.openVolume(v) }, { vm.openAnalyzer(v) }) }
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle("Accesos rápidos")
            val tiles = listOf<Triple<String, ImageVector, Pair<Color, () -> Unit>>>(
                Triple("Descargas", Icons.Rounded.Download, c.accentText to { vm.openDownloads() }),
                Triple(FileCategory.IMAGES.label, Icons.Rounded.Image, Color(FileCategory.IMAGES.color) to { vm.openCategory(FileCategory.IMAGES) }),
                Triple(FileCategory.VIDEOS.label, Icons.Rounded.Videocam, Color(FileCategory.VIDEOS.color) to { vm.openCategory(FileCategory.VIDEOS) }),
                Triple(FileCategory.APKS.label, Icons.Rounded.Android, Color(FileCategory.APKS.color) to { vm.openCategory(FileCategory.APKS) }),
                Triple(FileCategory.ARCHIVES.label, Icons.Rounded.Archive, Color(FileCategory.ARCHIVES.color) to { vm.openCategory(FileCategory.ARCHIVES) }),
                Triple(FileCategory.DOCUMENTS.label, Icons.Rounded.Description, Color(FileCategory.DOCUMENTS.color) to { vm.openCategory(FileCategory.DOCUMENTS) }),
                Triple(FileCategory.AUDIO.label, Icons.Rounded.MusicNote, Color(FileCategory.AUDIO.color) to { vm.openCategory(FileCategory.AUDIO) }),
            )
            val pinnedTiles = state.pinned.map { f ->
                val p = com.arkive.files.core.Platform.fromFolderName(f.name)
                Triple(f.name, Icons.Rounded.Folder, (p?.let { Color(it.color) } ?: Color(0xFFC9D2DE)) to { vm.openDirectory(f) })
            }
            AdaptiveGrid(tiles + pinnedTiles, minWidth = if (compact) 104.dp else 140.dp, spacing = if (compact) 8.dp else 12.dp) { (label, icon, pair) ->
                Surface(
                    onClick = pair.second, shape = RoundedCornerShape(16.dp), color = c.card, contentColor = c.text,
                    border = androidx.compose.foundation.BorderStroke(1.dp, c.border), modifier = Modifier.fillMaxWidth().height(if (compact) 82.dp else 108.dp),
                ) {
                    Column(Modifier.padding(if (compact) 10.dp else 16.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        TintedIcon(icon, pair.first, box = if (compact) 32.dp else 44.dp, iconSize = if (compact) 19.dp else 24.dp)
                        Text(label, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Spacer(Modifier.height(40.dp))
    }
    }
}

/** Grilla simple que reparte columnas según el ancho disponible (funciona dentro de un scroll). */
@Composable
fun <T> AdaptiveGrid(items: List<T>, minWidth: androidx.compose.ui.unit.Dp, spacing: androidx.compose.ui.unit.Dp, content: @Composable (T) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cols = ((maxWidth + spacing) / (minWidth + spacing)).toInt().coerceAtLeast(1)
        Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
            items.chunked(cols).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                    row.forEach { item -> Box(Modifier.weight(1f)) { content(item) } }
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun VolumeCard(v: StorageVolume, compact: Boolean, onOpen: () -> Unit, onAnalyze: () -> Unit) {
    val c = LocalArk.current
    ArkCard(padding = androidx.compose.foundation.layout.PaddingValues(if (compact) 12.dp else 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!compact) Icon(if (v.removable) Icons.Rounded.SdCard else Icons.Rounded.PhoneAndroid, null, Modifier.size(28.dp), tint = c.text)
            Column(Modifier.weight(1f)) {
                Text(v.label, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Text("${Storage.formatBytes(v.used)} de ${Storage.formatBytes(v.total)} usados · ${Storage.formatBytes(v.free)} libres", color = c.muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text("${(v.fraction * 100).toInt()} %", style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.height(if (compact) 8.dp else 14.dp))
        ArkProgress(v.fraction, height = if (compact) 6.dp else 8.dp)
        Spacer(Modifier.height(if (compact) 8.dp else 14.dp))
        if (!compact) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SoftButton("Abrir", onOpen, Modifier.weight(1f))
            SoftButton("Analizar espacio", onAnalyze, Modifier.weight(1f), outlined = true)
        } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton("Abrir", onOpen, Modifier.weight(1f))
            SoftButton("Analizar", onAnalyze, Modifier.weight(1f), outlined = true)
        }
    }
}

@Composable
fun TaskCard(t: TransferTask, onCancel: () -> Unit) {
    val c = LocalArk.current
    ArkCard(padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(Icons.Rounded.Archive, null, tint = c.accentText)
            Column(Modifier.weight(1f)) {
                Text(t.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = listOf(t.currentFile, t.itemCounter, t.bytesSummary).filter { it.isNotBlank() }.joinToString(" · ")
                if (sub.isNotBlank()) Text(sub, color = c.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                ArkProgress(if (t.indeterminate) null else t.progress, height = 6.dp)
            }
            Text(if (t.indeterminate) "" else "${(t.progress * 100).toInt()} %" + if (t.speed.isNotBlank()) " · ${t.speed}" else "", color = c.muted, fontSize = 14.sp, maxLines = 1)
            if (t.cancellable) SoftButton("Cancelar", onCancel, outlined = true)
        }
    }
}
