package com.arkive.files.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkive.files.core.ClipMode
import com.arkive.files.core.FileEntry
import com.arkive.files.core.Storage
import com.arkive.files.ui.ArkiveViewModel
import com.arkive.files.ui.DualState
import com.arkive.files.ui.PaneState
import com.arkive.files.ui.Side
import com.arkive.files.ui.UiState
import com.arkive.files.ui.components.PlatformPill
import com.arkive.files.ui.theme.LocalArk
import java.io.File
import kotlin.math.roundToInt

private data class DragInfo(val from: Side, val files: List<File>, val label: String, val pos: Offset)

/** Pantalla doble a pantalla completa: dos paneles para arrastrar archivos de uno a otro. */
@Composable
fun DualPaneScreen(state: UiState, vm: ArkiveViewModel) {
    val c = LocalArk.current
    val d = state.dual ?: return
    var drag by remember { mutableStateOf<DragInfo?>(null) }
    var rootPos by remember { mutableStateOf(Offset.Zero) }
    val bounds = remember { mutableMapOf<Side, Rect>() }
    val target: Side? = drag?.let { di ->
        val other = if (di.from == Side.LEFT) Side.RIGHT else Side.LEFT
        if (bounds[other]?.contains(di.pos) == true) other else null
    }

    val onDrop: (DragInfo) -> Unit = { di ->
        val other = if (di.from == Side.LEFT) Side.RIGHT else Side.LEFT
        if (bounds[other]?.contains(di.pos) == true) vm.dualTransfer(di.from, d.mode, di.files)
    }

    Box(Modifier.fillMaxSize().onGloballyPositioned { rootPos = it.positionInWindow() }) {
        Column(Modifier.fillMaxSize()) {
            TopBar(d, vm)
            state.activeTask?.let { Box(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) { TaskCard(it, vm::cancelActiveTask) } }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(12.dp)) {
                val stacked = maxWidth < 560.dp
                val paneMod: (Side) -> Modifier = { side -> Modifier.onGloballyPositioned { bounds[side] = it.boundsInWindow() } }
                if (stacked) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Pane(d.left, Side.LEFT, "ORIGEN", target == Side.LEFT, paneMod(Side.LEFT).weight(1f), vm, { drag = it }, onDrop)
                        Pane(d.right, Side.RIGHT, "DESTINO", target == Side.RIGHT, paneMod(Side.RIGHT).weight(1f), vm, { drag = it }, onDrop)
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Pane(d.left, Side.LEFT, "ORIGEN", target == Side.LEFT, paneMod(Side.LEFT).weight(1f).fillMaxHeight(), vm, { drag = it }, onDrop)
                        Pane(d.right, Side.RIGHT, "DESTINO", target == Side.RIGHT, paneMod(Side.RIGHT).weight(1f).fillMaxHeight(), vm, { drag = it }, onDrop)
                    }
                }
            }
            BottomBar(d, vm)
        }

        // Ficha que sigue al dedo mientras arrastras
        drag?.let { di ->
            Row(
                Modifier.offset { IntOffset((di.pos.x - rootPos.x + 16).roundToInt(), (di.pos.y - rootPos.y - 28).roundToInt()) }
                    .shadow(18.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp))
                    .background(if (target != null) c.accent else c.panel)
                    .border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.DragIndicator, null, tint = if (target != null) c.onAccent else c.text)
                Text(di.label, color = if (target != null) c.onAccent else c.text, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }

}

@Composable
private fun TopBar(d: DualState, vm: ArkiveViewModel) {
    val c = LocalArk.current
    Row(
        Modifier.fillMaxWidth().background(c.rail.copy(alpha = 0.96f)).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(c.accent))
        Text(
            if (d.mode == ClipMode.MOVE) "Moviendo · arrastra al otro panel" else "Copiando · arrastra al otro panel",
            fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        listOf(ClipMode.MOVE to "Mover", ClipMode.COPY to "Copiar").forEach { (m, label) ->
            val on = d.mode == m
            Surface(onClick = { vm.dualSetMode(m) }, shape = RoundedCornerShape(10.dp), color = if (on) c.accent else Color.Transparent,
                contentColor = if (on) c.onAccent else c.text, border = if (on) null else BorderStroke(1.dp, c.border)) {
                Text(label, Modifier.padding(horizontal = 14.dp, vertical = 9.dp), fontWeight = FontWeight.Medium)
            }
        }
        Surface(onClick = vm::closeDual, shape = RoundedCornerShape(12.dp), color = Color.Transparent, contentColor = c.text, border = BorderStroke(1.dp, c.border)) {
            Text("Listo", Modifier.padding(horizontal = 16.dp, vertical = 9.dp), fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun Pane(
    p: PaneState,
    side: Side,
    tag: String,
    highlighted: Boolean,
    modifier: Modifier,
    vm: ArkiveViewModel,
    onDrag: (DragInfo?) -> Unit,
    onDrop: (DragInfo) -> Unit,
) {
    val c = LocalArk.current
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.clip(shape).background(if (highlighted) c.accent.copy(alpha = 0.10f) else c.card)
            .border(if (highlighted) 2.dp else 1.dp, if (highlighted) c.accent else c.border, shape),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(onClick = { vm.dualUp(side) }, shape = RoundedCornerShape(10.dp), color = Color.Transparent, contentColor = c.text,
                border = BorderStroke(1.dp, c.border), modifier = Modifier.size(42.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.ArrowUpward, "Subir", Modifier.size(20.dp)) }
            }
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                val parts = p.title.split('/').filter { it.isNotBlank() }
                parts.forEachIndexed { i, part ->
                    val last = i == parts.lastIndex
                    Text(part, color = if (last) c.text else c.muted, fontSize = if (last) 18.sp else 14.sp, fontWeight = if (last) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                    if (!last) Text("›", color = c.muted)
                }
            }
            Text(tag, color = if (side == Side.RIGHT) c.accentText else c.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
        if (p.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.accent) }
        } else if (p.entries.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(if (highlighted) "Suelta aquí" else "Carpeta vacía", color = c.muted) }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(p.entries, key = { it.path }) { e ->
                    PaneRow(e, e.path in p.selected, side, p, vm, onDrag, onDrop)
                }
            }
        }
    }
}

@Composable
private fun PaneRow(
    e: FileEntry,
    selected: Boolean,
    side: Side,
    pane: PaneState,
    vm: ArkiveViewModel,
    onDrag: (DragInfo?) -> Unit,
    onDrop: (DragInfo) -> Unit,
) {
    val c = LocalArk.current
    val dropNow by rememberUpdatedState(onDrop)
    val dragNow by rememberUpdatedState(onDrag)
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var info by remember { mutableStateOf<DragInfo?>(null) }
    val (icon, tint) = kindIcon(e)
    Row(
        Modifier.fillMaxWidth()
            .onGloballyPositioned { coords = it }
            .background(if (selected) c.accent.copy(alpha = 0.14f) else Color.Transparent)
            .pointerInput(e.path, pane.selected) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { offset ->
                        val start = coords?.localToWindow(offset) ?: offset
                        val files = if (selected) pane.selected.map(::File) else listOf(e.file)
                        val label = if (files.size == 1) files[0].name else "${files.size} elementos"
                        info = DragInfo(side, files, label, start).also(dragNow)
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        info = info?.let { it.copy(pos = it.pos + amount) }?.also(dragNow)
                    },
                    onDragEnd = {
                        val last = info
                        dragNow(null)
                        info = null
                        if (last != null) dropNow(last)
                    },
                    onDragCancel = { dragNow(null); info = null },
                )
            }
            .clickable { vm.dualOpen(side, e) }
            .heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!e.isDirectory) {
            Box(Modifier.size(22.dp).clip(CircleShape).let { if (selected) it.background(c.accent) else it.border(2.dp, c.faint, CircleShape) }.clickable { vm.dualToggle(side, e) },
                contentAlignment = Alignment.Center) {
                if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(15.dp), tint = c.onAccent)
            }
        } else Spacer(Modifier.width(22.dp))
        Icon(icon, null, Modifier.size(22.dp), tint = tint)
        Text(e.name, Modifier.weight(1f), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        e.platform?.let { PlatformPill(it.short, Color(it.color)) }
        Text(if (e.isDirectory) "${e.childCount} elem." else Storage.formatBytes(e.size), color = c.muted, fontSize = 13.sp, maxLines = 1)
    }
    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(Color(0x10FFFFFF)))
}

@Composable
private fun BottomBar(d: DualState, vm: ArkiveViewModel) {
    val c = LocalArk.current
    val leftSel = d.left.selected.size
    val rightSel = d.right.selected.size
    val from = if (leftSel > 0 || rightSel == 0) Side.LEFT else Side.RIGHT
    val count = if (from == Side.LEFT) leftSel else rightSel
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            if (count == 0) "Mantén presionado un archivo y arrástralo al otro panel, o márcalo y usa los botones"
            else "$count seleccionado(s) en ${if (from == Side.LEFT) "Origen" else "Destino"}",
            color = c.muted, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 2,
        )
        val arrow = if (from == Side.LEFT) Icons.AutoMirrored.Rounded.ArrowForward else Icons.AutoMirrored.Rounded.ArrowBack
        Surface(onClick = { vm.dualTransfer(from, ClipMode.COPY) }, enabled = count > 0, shape = RoundedCornerShape(12.dp),
            color = c.subtle, contentColor = if (count > 0) c.text else c.faint) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Copiar aquí", fontWeight = FontWeight.Medium); Icon(arrow, null, Modifier.size(18.dp))
            }
        }
        Surface(onClick = { vm.dualTransfer(from, ClipMode.MOVE) }, enabled = count > 0, shape = RoundedCornerShape(12.dp),
            color = if (count > 0) c.accent else c.subtle, contentColor = if (count > 0) c.onAccent else c.faint) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Mover aquí", fontWeight = FontWeight.SemiBold); Icon(arrow, null, Modifier.size(18.dp))
            }
        }
    }
}
