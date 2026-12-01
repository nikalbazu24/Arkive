package com.arkive.files.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkive.files.core.InstalledConsole
import com.arkive.files.ui.components.ArkBackground
import com.arkive.files.ui.components.ArkLogo
import com.arkive.files.ui.components.GroupLabel
import com.arkive.files.ui.components.PrimaryButton
import com.arkive.files.ui.dialogs.DialogHost
import com.arkive.files.ui.screens.FilesScreen
import com.arkive.files.ui.screens.HomeScreen
import com.arkive.files.ui.screens.ToolsScreen
import com.arkive.files.ui.theme.LocalArk
import kotlinx.coroutines.delay

@Composable
fun ArkiveApp(vm: ArkiveViewModel, state: UiState, onRequestPermission: () -> Unit) {
    val c = LocalArk.current
    Box(Modifier.fillMaxSize()) {
        ArkBackground()
        BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding()) {
            val compact = maxWidth < 700.dp
            if (state.dual != null) {
                com.arkive.files.ui.screens.DualPaneScreen(state, vm)
                Snackbar(state.snackbar, vm::consumeSnackbar, Modifier.align(Alignment.BottomCenter))
            } else Row(Modifier.fillMaxSize()) {
                NavRail(state, vm, compact)
                AnimatedVisibility(
                    visible = state.drawerOpen,
                    enter = expandHorizontally(tween(320, easing = FastOutSlowInEasing), expandFrom = Alignment.Start) +
                        fadeIn(tween(260)) + slideInHorizontally(tween(380, easing = FastOutSlowInEasing)) { -it / 8 },
                    exit = shrinkHorizontally(tween(300, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Start) +
                        fadeOut(tween(200)) + slideOutHorizontally(tween(260)) { -it / 8 },
                ) {
                    ConsoleDrawer(state.consoles, if (compact) 280.dp else 330.dp, onOpen = vm::openConsole, onClose = vm::closeDrawer)
                }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    if (!state.hasPermission) {
                        PermissionPrompt(onRequestPermission)
                    } else when (state.tab) {
                        Tab.HOME -> HomeScreen(state, vm)
                        Tab.FILES -> FilesScreen(state, vm)
                        Tab.TOOLS -> ToolsScreen(state, vm)
                    }
                    Snackbar(state.snackbar, vm::consumeSnackbar, Modifier.align(Alignment.BottomCenter))
                }
            }
        }
        DialogHost(state, vm)
    }
}

@Composable
private fun NavRail(state: UiState, vm: ArkiveViewModel, compact: Boolean) {
    val c = LocalArk.current
    val railWidth = if (compact) 78.dp else 120.dp
    Column(
        Modifier.width(railWidth).fillMaxHeight().background(c.rail.copy(alpha = 0.94f)).padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            onClick = vm::toggleDrawer, shape = RoundedCornerShape(14.dp),
            color = if (state.drawerOpen) c.accent.copy(alpha = 0.18f) else Color(0x1FFFFFFF),
            contentColor = if (state.drawerOpen) c.accentText else c.text, modifier = Modifier.size(if (compact) 46.dp else 52.dp),
        ) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Menu, "Menú de consolas", Modifier.size(25.dp)) }
        }
        Spacer(Modifier.height(4.dp))
        RailItem(Icons.Rounded.Home, "Inicio", state.tab == Tab.HOME, compact) { vm.setTab(Tab.HOME) }
        RailItem(Icons.Rounded.Folder, "Archivos", state.tab == Tab.FILES, compact) { vm.setTab(Tab.FILES) }
        RailItem(Icons.Rounded.GridView, if (compact) "Herram." else "Herramientas", state.tab == Tab.TOOLS, compact) { vm.setTab(Tab.TOOLS) }
    }
}

@Composable
private fun RailItem(icon: ImageVector, label: String, selected: Boolean, compact: Boolean, onClick: () -> Unit) {
    val c = LocalArk.current
    Surface(
        onClick = onClick, shape = RoundedCornerShape(14.dp),
        color = if (selected) c.accent.copy(alpha = 0.18f) else Color.Transparent,
        contentColor = if (selected) c.accentText else Color(0xFFD2DAE6),
        border = if (selected) androidx.compose.foundation.BorderStroke(1.dp, c.accent.copy(alpha = 0.45f)) else null,
        modifier = Modifier.width(if (compact) 64.dp else 104.dp).height(if (compact) 58.dp else 68.dp),
    ) {
        Column(Modifier.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, null, Modifier.size(if (compact) 21.dp else 24.dp))
            Spacer(Modifier.height(if (compact) 3.dp else 6.dp))
            Text(label, fontSize = if (compact) 11.sp else 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
        }
    }
}

@Composable
private fun ConsoleDrawer(consoles: List<InstalledConsole>, width: Dp, onOpen: (InstalledConsole) -> Unit, onClose: () -> Unit) {
    val c = LocalArk.current
    Box(Modifier.width(width + 12.dp).fillMaxHeight().padding(start = 12.dp, top = 12.dp, bottom = 12.dp)) {
        Column(
            Modifier.fillMaxSize()
                .shadow(24.dp, RoundedCornerShape(24.dp))
                .clip(RoundedCornerShape(24.dp))
                .background(c.panel)
                .border(1.dp, Color(0x29FFFFFF), RoundedCornerShape(24.dp))
                .padding(horizontal = 14.dp, vertical = 18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)) {
                Text("Arkive", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Surface(onClick = onClose, shape = RoundedCornerShape(12.dp), color = Color.Transparent, contentColor = c.text, modifier = Modifier.size(44.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, "Cerrar menú") }
                }
            }
            GroupLabel("Mis consolas · detectadas")
            if (consoles.isEmpty()) {
                Text("No encontré emuladores ni carpetas ROMs con juegos todavía.", color = c.muted, fontSize = 14.sp, modifier = Modifier.padding(12.dp))
            }
            LazyColumn(Modifier.weight(1f)) {
                items(consoles, key = { it.platform.name }) { con ->
                    Surface(onClick = { onOpen(con) }, color = Color.Transparent, contentColor = c.text, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(48.dp).height(28.dp).clip(RoundedCornerShape(7.dp)).background(Color(con.platform.color)), contentAlignment = Alignment.Center) {
                                Text(con.platform.short, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                    color = com.arkive.files.ui.theme.readableOn(Color(con.platform.color)))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(con.platform.display, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${con.emulatorName} · ${con.itemCount} elem.", color = c.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            Text("Toca una consola para abrir su carpeta de juegos", color = c.muted, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
        }
    }
}

private fun luminance(color: Color): Float = 0.2126f * color.red + 0.7152f * color.green + 0.0722f * color.blue

@Composable
private fun PermissionPrompt(onRequest: () -> Unit) {
    val c = LocalArk.current
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(520.dp).clip(RoundedCornerShape(24.dp)).background(c.card).border(1.dp, c.border, RoundedCornerShape(24.dp)).padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ArkLogo(64.dp)
            Text("Permiso de almacenamiento", style = MaterialTheme.typography.headlineSmall)
            Text("Arkive necesita acceso a todos los archivos para ordenar, extraer y mover tus juegos y documentos.", color = c.muted)
            PrimaryButton("Dar permiso", onRequest, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Snackbar(message: String?, onDone: () -> Unit, modifier: Modifier) {
    val c = LocalArk.current
    var shown by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(message) {
        if (message != null) {
            shown = message
            delay(3200)
            onDone()
            shown = null
        }
    }
    AnimatedVisibility(shown != null, modifier = modifier.padding(20.dp), enter = fadeIn() + scaleIn(initialScale = 0.95f), exit = fadeOut() + scaleOut(targetScale = 0.95f)) {
        Text(
            shown ?: "", color = c.text, fontSize = 15.sp,
            modifier = Modifier.shadow(16.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).background(c.panel)
                .border(1.dp, Color(0x29FFFFFF), RoundedCornerShape(14.dp)).padding(horizontal = 20.dp, vertical = 14.dp),
        )
    }
}
