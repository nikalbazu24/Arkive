package com.arkive.files.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkive.files.ui.ArkiveViewModel
import com.arkive.files.ui.Dialog
import com.arkive.files.ui.UiState
import com.arkive.files.ui.components.GroupLabel
import com.arkive.files.ui.components.ListRow
import com.arkive.files.ui.theme.Accents
import com.arkive.files.ui.theme.Backgrounds
import com.arkive.files.ui.theme.LocalArk
import com.arkive.files.ui.theme.UiScales

@Composable
fun ToolsScreen(state: UiState, vm: ArkiveViewModel) {
    val c = LocalArk.current
    var settingsOpen by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 30.dp, vertical = 26.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text("Herramientas", style = MaterialTheme.typography.headlineLarge)
        Column(
            Modifier.widthIn(max = 880.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.card)
                .border(1.dp, c.border, RoundedCornerShape(18.dp)).padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            GroupLabel("Limpieza")
            ToolRow(Icons.Rounded.BarChart, Color(0xFF38BDF8), "Analizar espacio", "Lo que más pesa") { vm.openAnalyzer() }
            ToolRow(Icons.Rounded.ContentCopy, Color(0xFF818CF8), "Duplicados", "Copias idénticas por hash") { vm.openDuplicates() }
            ToolRow(Icons.Rounded.Delete, Color(0xFFF43F5E), "Papelera", "Restaurar o borrar") { vm.openTrash() }
            GroupLabel("Emulación")
            ToolRow(Icons.Rounded.Memory, Color(0xFF00E676), "Verificar BIOS", "Comprueba que sean las correctas") { vm.openBios() }
            ToolRow(Icons.Rounded.Save, Color(0xFFFFAB00), "Respaldar partidas", ".sav, .srm, memorias") { vm.backupSaves() }
            ToolRow(Icons.Rounded.SdCard, Color(0xFFEC4899), "Pasar a microSD nueva", "ROMs, BIOS y partidas") { vm.showDialog(Dialog.Migrate) }
            GroupLabel("App")
            ToolRow(Icons.Rounded.SystemUpdate, c.text, "Buscar actualización", "Desde GitHub") { vm.openUpdate() }
            ToolRow(Icons.Rounded.Settings, c.text, "Ajustes", "Color, fondo, ocultos, pantalla") { settingsOpen = !settingsOpen }
            AnimatedVisibility(settingsOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                SettingsPanel(state, vm)
            }
            if (state.pendingReports > 0) {
                ToolRow(Icons.Rounded.BugReport, c.danger, "Reportes de errores", "${state.pendingReports} pendiente(s) de enviar") { vm.onResume() }
            }
            ToolRow(Icons.Rounded.Info, c.text, "Acerca de Arkive", "Versión y créditos") { vm.showDialog(Dialog.About) }
        }
        Spacer(Modifier.height(30.dp))
    }
}

@Composable
private fun ToolRow(icon: ImageVector, tint: Color, title: String, subtitle: String, onClick: () -> Unit) {
    val c = LocalArk.current
    ListRow(icon, tint, title, null, onClick) {
        Text(subtitle, color = c.muted, fontSize = 14.sp, maxLines = 1)
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.faint)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsPanel(state: UiState, vm: ArkiveViewModel) {
    val c = LocalArk.current
    val ctx = LocalContext.current
    Column(
        Modifier.padding(start = 52.dp, end = 14.dp, top = 2.dp, bottom = 8.dp).fillMaxWidth()
            .clip(RoundedCornerShape(14.dp)).background(Color(0x47000000)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Color de acento", color = c.muted, fontSize = 14.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Accents.forEachIndexed { i, a ->
                val selected = i == state.accentIndex
                Surface(
                    onClick = { vm.setAccent(i) }, shape = CircleShape, color = a.color,
                    border = if (selected) BorderStroke(3.dp, Color.White) else null, modifier = Modifier.size(40.dp),
                ) {}
            }
        }
        Text(Accents.getOrElse(state.accentIndex) { Accents[0] }.name, color = c.text, fontSize = 13.sp)
        Text("Fondo", color = c.muted, fontSize = 14.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Backgrounds.forEachIndexed { i, b ->
                val selected = i == state.backgroundIndex
                Surface(
                    onClick = { vm.setBackground(i) }, shape = RoundedCornerShape(10.dp),
                    color = if (selected) c.accent else Color.Transparent, contentColor = if (selected) c.onAccent else c.text,
                    border = if (selected) null else BorderStroke(1.dp, Color(0x2EFFFFFF)),
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(16.dp).clip(CircleShape).background(b.gradient[0]).border(1.dp, Color(0x40FFFFFF), CircleShape))
                        Text(b.name, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                    }
                }
            }
        }
        Text("Tamaño de la interfaz", color = c.muted, fontSize = 14.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            UiScales.forEachIndexed { i, (label, _) ->
                val selected = i == state.uiScaleIndex
                Surface(
                    onClick = { vm.setUiScale(i) }, shape = RoundedCornerShape(10.dp),
                    color = if (selected) c.accent else Color.Transparent, contentColor = if (selected) c.onAccent else c.text,
                    border = if (selected) null else BorderStroke(1.dp, Color(0x2EFFFFFF)),
                ) { Text(label, Modifier.padding(horizontal = 14.dp, vertical = 10.dp), fontWeight = FontWeight.Medium, fontSize = 14.sp) }
            }
        }
        ToggleRow("Mostrar archivos ocultos", state.showHidden, vm::setShowHidden)
        ToggleRow("Pantalla encendida mientras extrae", state.keepScreenOn, vm::setKeepScreenOn)
        Surface(
            onClick = {
                runCatching {
                    ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:${ctx.packageName}")))
                }
            },
            color = Color.Transparent, contentColor = c.accentText, shape = RoundedCornerShape(10.dp),
        ) { Text("Abrir ajustes de Android de Arkive (apps predeterminadas, permisos)", Modifier.padding(vertical = 6.dp), fontSize = 14.sp) }
    }
}

@Composable
private fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    val c = LocalArk.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), fontSize = 15.sp)
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = c.accent, checkedThumbColor = c.onAccent))
    }
}
