package com.arkive.files.ui

import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.Environment
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.arkive.files.core.ArchiveAnalysis
import com.arkive.files.core.ArchiveEngine
import com.arkive.files.core.BiosResult
import com.arkive.files.core.ClipMode
import com.arkive.files.core.Clipboard
import com.arkive.files.core.CrashReporter
import com.arkive.files.core.DuplicateGroup
import com.arkive.files.core.EmuTools
import com.arkive.files.core.ExtractionBus
import com.arkive.files.core.ExtractionService
import com.arkive.files.core.FileCategory
import com.arkive.files.core.FileEntry
import com.arkive.files.core.FileKind
import com.arkive.files.core.FileProperties
import com.arkive.files.core.FolderInfo
import com.arkive.files.core.InstalledConsole
import com.arkive.files.core.Prefs
import com.arkive.files.core.SortBy
import com.arkive.files.core.Storage
import com.arkive.files.core.StorageBreakdown
import com.arkive.files.core.StorageVolume
import com.arkive.files.core.TransferTask
import com.arkive.files.core.TrashEntry
import com.arkive.files.core.UpdateInfo
import com.arkive.files.core.Updater
import com.arkive.files.core.ViewMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class Tab { HOME, FILES, TOOLS }
enum class Side { LEFT, RIGHT }

data class PaneState(
    val dir: File,
    val title: String = "",
    val entries: List<FileEntry> = emptyList(),
    val selected: Set<String> = emptySet(),
    val loading: Boolean = true,
)

data class DualState(val left: PaneState, val right: PaneState, val mode: ClipMode = ClipMode.MOVE) {
    fun pane(side: Side) = if (side == Side.LEFT) left else right
}

enum class InputKind { NEW_FOLDER, RENAME, COMPRESS_NAME }

sealed interface Dialog {
    data class FileActions(val entry: FileEntry, val analysis: ArchiveAnalysis? = null) : Dialog
    data class Properties(val props: FileProperties) : Dialog
    data object Trash : Dialog
    data object Duplicates : Dialog
    data class Analyzer(val volume: StorageVolume) : Dialog
    data class Compress(val targets: List<File>) : Dialog
    data class TextEditor(val file: File, val content: String) : Dialog
    data class Image(val file: File) : Dialog
    data class Video(val file: File) : Dialog
    data class Pdf(val file: File) : Dialog
    data class ArchiveContent(val analysis: ArchiveAnalysis) : Dialog
    data object Bios : Dialog
    data object Update : Dialog
    data object About : Dialog
    data object Migrate : Dialog
    data class Input(val kind: InputKind, val title: String, val initial: String, val target: File?) : Dialog
    data class ConfirmDelete(val files: List<File>) : Dialog
    data class Password(val archive: File, val target: File) : Dialog
    data class Crash(val report: File) : Dialog
    data class FolderActions(val entry: FileEntry, val info: FolderInfo? = null) : Dialog
}

data class UiState(
    val hasPermission: Boolean = false,
    val tab: Tab = Tab.HOME,
    val drawerOpen: Boolean = false,
    val accentIndex: Int = 0,
    val backgroundIndex: Int = 0,
    val uiScaleIndex: Int = 2,
    val showHidden: Boolean = false,
    val keepScreenOn: Boolean = true,
    val sortBy: SortBy = SortBy.NAME,
    val ascending: Boolean = true,
    val viewMode: ViewMode = ViewMode.LIST,
    val volumes: List<StorageVolume> = emptyList(),
    val consoles: List<InstalledConsole> = emptyList(),
    val currentDir: File? = null,
    val category: FileCategory? = null,
    val locationTitle: String = "",
    val entries: List<FileEntry> = emptyList(),
    val loading: Boolean = false,
    val searchVisible: Boolean = false,
    val searchQuery: String = "",
    val selected: Set<String> = emptySet(),
    val selecting: Boolean = false,
    val clipboard: Clipboard? = null,
    val extractionTask: TransferTask? = null,
    val jobTask: TransferTask? = null,
    val dialog: Dialog? = null,
    val snackbar: String? = null,
    val trash: List<TrashEntry> = emptyList(),
    val duplicates: List<DuplicateGroup> = emptyList(),
    val scanningDuplicates: Boolean = false,
    val duplicateStatus: String = "",
    val breakdown: StorageBreakdown? = null,
    val analyzing: Boolean = false,
    val bios: List<BiosResult> = emptyList(),
    val scanningBios: Boolean = false,
    val update: UpdateInfo? = null,
    val checkingUpdate: Boolean = false,
    val downloadingUpdate: Boolean = false,
    val updateProgress: Float = 0f,
    val updateError: String? = null,
    val pendingReports: Int = 0,
    val pinned: List<File> = emptyList(),
    val dual: DualState? = null,
) {
    val activeTask: TransferTask? get() = extractionTask ?: jobTask
    val visibleEntries: List<FileEntry>
        get() = if (searchQuery.isBlank()) entries else entries.filter { it.name.contains(searchQuery, ignoreCase = true) }
}

class ArkiveViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()
    private val prefs = Prefs(app)
    private val _state = MutableStateFlow(
        UiState(
            accentIndex = prefs.accentIndex, backgroundIndex = prefs.backgroundIndex, uiScaleIndex = prefs.uiScaleIndex, showHidden = prefs.showHidden,
            keepScreenOn = prefs.keepScreenOn, sortBy = prefs.sortBy, ascending = prefs.ascending, viewMode = prefs.viewMode,
            pinned = prefs.pinned.map(::File).sortedBy { it.name.lowercase() },
        )
    )
    val state = _state.asStateFlow()

    private var loadJob: Job? = null
    @Volatile private var jobCancelled = false

    init {
        viewModelScope.launch { ExtractionBus.task.collect { t -> _state.update { it.copy(extractionTask = t) } } }
        viewModelScope.launch {
            ExtractionBus.results.collect { r ->
                if (r.needsPassword && r.archive != null) {
                    _state.update { it.copy(dialog = Dialog.Password(r.archive, r.folder ?: r.archive.parentFile!!), snackbar = r.message) }
                } else {
                    toast(r.message)
                    reloadCurrent()
                }
            }
        }
    }

    // ---------------- Permisos y carga ----------------

    fun hasAllFilesAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    fun onResume() {
        val has = hasAllFilesAccess()
        _state.update { it.copy(hasPermission = has) }
        if (has) refreshHome()
        val reports = CrashReporter.pending(ctx)
        _state.update { it.copy(pendingReports = reports.size) }
        if (reports.isNotEmpty() && com.arkive.files.BuildConfig.REPORT_URL.isBlank() && _state.value.dialog == null) {
            _state.update { it.copy(dialog = Dialog.Crash(reports.last())) }
        }
    }

    fun refreshHome() {
        viewModelScope.launch {
            val vols = withContext(Dispatchers.IO) { Storage.volumes(ctx) }
            val consoles = withContext(Dispatchers.IO) { runCatching { EmuTools.detectConsoles(ctx, vols.map { it.root }) }.getOrDefault(emptyList()) }
            _state.update { it.copy(volumes = vols, consoles = consoles) }
            if (_state.value.currentDir == null && _state.value.category == null) openDirectory(Storage.internalRoot, switchTab = false)
        }
    }

    private fun reloadCurrent() {
        val s = _state.value
        when {
            s.category != null -> openCategory(s.category)
            s.currentDir != null -> openDirectory(s.currentDir, switchTab = false)
        }
        refreshHome()
    }

    fun toast(msg: String) = _state.update { it.copy(snackbar = msg) }
    fun consumeSnackbar() = _state.update { it.copy(snackbar = null) }

    // ---------------- Navegación ----------------

    fun setTab(tab: Tab) = _state.update { it.copy(tab = tab, selecting = if (tab == Tab.FILES) it.selecting else false, selected = if (tab == Tab.FILES) it.selected else emptySet()) }
    fun toggleDrawer() = _state.update { it.copy(drawerOpen = !it.drawerOpen) }
    fun closeDrawer() = _state.update { it.copy(drawerOpen = false) }

    private fun titleFor(dir: File): String {
        val vol = _state.value.volumes.firstOrNull { dir.absolutePath.startsWith(it.root.absolutePath) }
        return if (vol != null) {
            val rel = dir.absolutePath.removePrefix(vol.root.absolutePath).trim('/')
            if (rel.isEmpty()) vol.label else vol.label + "/" + rel
        } else dir.absolutePath
    }

    fun openDirectory(dir: File, switchTab: Boolean = true) {
        loadJob?.cancel()
        _state.update {
            it.copy(currentDir = dir, category = null, locationTitle = titleFor(dir), loading = true,
                tab = if (switchTab) Tab.FILES else it.tab, selected = emptySet(), selecting = false, searchQuery = "")
        }
        loadJob = viewModelScope.launch {
            val s = _state.value
            val list = withContext(Dispatchers.IO) { Storage.listDirectory(dir, s.showHidden, s.sortBy, s.ascending) }
            _state.update { it.copy(entries = list, loading = false) }
        }
    }

    fun openVolume(v: StorageVolume) = openDirectory(v.root)

    fun openDownloads() = openDirectory(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS))

    fun openCategory(cat: FileCategory) {
        loadJob?.cancel()
        _state.update { it.copy(category = cat, currentDir = null, locationTitle = cat.label, loading = true, tab = Tab.FILES, selected = emptySet(), selecting = false, searchQuery = "") }
        loadJob = viewModelScope.launch {
            val roots = _state.value.volumes.map { it.root }.ifEmpty { listOf(Storage.internalRoot) }
            val list = withContext(Dispatchers.IO) { Storage.listByCategory(roots, cat) }
            _state.update { it.copy(entries = list, loading = false) }
        }
    }

    fun openConsole(c: InstalledConsole) {
        c.folder.mkdirs()
        closeDrawer()
        openDirectory(c.folder)
    }

    /** Devuelve true si consumió el "atrás". */
    fun navigateUp(): Boolean {
        val s = _state.value
        if (s.category != null) { openDirectory(Storage.internalRoot); return true }
        val dir = s.currentDir ?: return false
        val vol = s.volumes.firstOrNull { it.root.absolutePath == dir.absolutePath }
        if (vol != null) return false
        val parent = dir.parentFile ?: return false
        if (!parent.canRead()) return false
        openDirectory(parent)
        return true
    }

    fun handleBack(): Boolean {
        val s = _state.value
        when {
            s.dialog != null -> { closeDialog(); return true }
            s.dual != null -> { closeDual(); return true }
            s.drawerOpen -> { closeDrawer(); return true }
            s.selecting -> { clearSelection(); return true }
            s.searchVisible -> { _state.update { it.copy(searchVisible = false, searchQuery = "") }; return true }
            s.tab == Tab.FILES -> { if (navigateUp()) return true; setTab(Tab.HOME); return true }
            s.tab == Tab.TOOLS -> { setTab(Tab.HOME); return true }
        }
        return false
    }

    // ---------------- Lista de archivos ----------------

    fun setSearchVisible(v: Boolean) = _state.update { it.copy(searchVisible = v, searchQuery = if (v) it.searchQuery else "") }
    fun setSearch(q: String) = _state.update { it.copy(searchQuery = q) }

    fun setSort(sort: SortBy) {
        val s = _state.value
        val asc = if (s.sortBy == sort) !s.ascending else sort == SortBy.NAME || sort == SortBy.TYPE
        prefs.sortBy = sort; prefs.ascending = asc
        _state.update { it.copy(sortBy = sort, ascending = asc, entries = Storage.sortEntries(it.entries, sort, asc)) }
    }

    fun toggleViewMode() {
        val v = if (_state.value.viewMode == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST
        prefs.viewMode = v
        _state.update { it.copy(viewMode = v) }
    }

    fun onEntryClick(e: FileEntry) {
        val s = _state.value
        if (s.selecting) { toggleSelect(e); return }
        if (e.isDirectory) { openDirectory(e.file); return }
        _state.update { it.copy(dialog = Dialog.FileActions(e)) }
        if (e.kind == FileKind.ARCHIVE) {
            viewModelScope.launch {
                val a = withContext(Dispatchers.IO) {
                    runCatching {
                        val root = Storage.volumeFor(ctx, e.file)?.root ?: Storage.internalRoot
                        ArchiveEngine.analyze(e.file, root)
                    }.getOrNull()
                }
                _state.update { st -> if ((st.dialog as? Dialog.FileActions)?.entry == e) st.copy(dialog = Dialog.FileActions(e, a)) else st }
            }
        }
    }

    fun onEntryLongClick(e: FileEntry) {
        if (e.isDirectory && !_state.value.selecting) openFolderActions(e)
        else _state.update { it.copy(selecting = true, selected = it.selected + e.path) }
    }

    fun openFolderActions(e: FileEntry) {
        showDialog(Dialog.FolderActions(e))
        viewModelScope.launch {
            val consoles = _state.value.consoles
            val info = withContext(Dispatchers.IO) {
                runCatching { Storage.folderInfo(e.file) { p -> consoles.firstOrNull { it.platform == p }?.emulatorName } }.getOrNull()
            }
            _state.update { st -> if ((st.dialog as? Dialog.FolderActions)?.entry == e) st.copy(dialog = Dialog.FolderActions(e, info)) else st }
        }
    }

    fun togglePin(dir: File) {
        val set = prefs.pinned.toMutableSet()
        val pinned = if (dir.absolutePath in set) { set.remove(dir.absolutePath); false } else { set.add(dir.absolutePath); true }
        prefs.pinned = set
        _state.update { it.copy(pinned = set.map(::File).sortedBy { f -> f.name.lowercase() }) }
        toast(if (pinned) "${dir.name} fijada en Inicio" else "${dir.name} quitada de Inicio")
    }

    fun isPinned(dir: File) = dir.absolutePath in prefs.pinned

    /** Extrae cada comprimido de la carpeta dentro de ella misma, uno tras otro. */
    fun extractAllIn(dir: File) {
        closeDialog()
        val archives = dir.listFiles()?.filter { Storage.isArchive(it) }?.sortedBy { it.name } ?: emptyList()
        if (archives.isEmpty()) { toast("No hay comprimidos en ${dir.name}"); return }
        runJob("Extrayendo ${archives.size} comprimido(s) en ${dir.name}") { report ->
            var ok = 0
            archives.forEachIndexed { i, a ->
                if (jobCancelled) throw InterruptedException()
                runCatching {
                    ArchiveEngine.extract(a, dir, null, { jobCancelled }) { p ->
                        report((i + p.fraction) / archives.size, "${a.name} · ${p.currentFile}", "${i + 1} de ${archives.size}", "${Storage.formatBytes(p.bytesPerSec)}/s")
                    }
                }.onSuccess { ok++ }.onFailure { if (it is InterruptedException) throw it }
            }
            "$ok de ${archives.size} comprimido(s) extraídos en ${dir.name}"
        }
    }

    // ---------------- Pantalla doble ----------------

    private fun defaultDestination(from: File): File {
        prefs.lastDualDir?.let { File(it) }?.takeIf { it.isDirectory && it.absolutePath != from.absolutePath }?.let { return it }
        val vols = _state.value.volumes
        val vol = vols.firstOrNull { from.absolutePath.startsWith(it.root.absolutePath) }
        val roms = vol?.let { EmuTools.romsRoot(it.root) }?.takeIf { it.isDirectory && it.absolutePath != from.absolutePath }
        return roms ?: vols.firstOrNull { it != vol }?.root ?: vol?.root ?: Storage.internalRoot
    }

    fun openDual(leftDir: File, preselect: List<File> = emptyList(), mode: ClipMode = ClipMode.MOVE, rightDir: File? = null) {
        closeDialog()
        val right = rightDir ?: defaultDestination(leftDir)
        _state.update {
            it.copy(
                dual = DualState(PaneState(leftDir, titleFor(leftDir), selected = preselect.map { f -> f.absolutePath }.toSet()), PaneState(right, titleFor(right)), mode),
                drawerOpen = false, selecting = false, selected = emptySet(), clipboard = null,
            )
        }
        loadPane(Side.LEFT, leftDir, keepSelection = true)
        loadPane(Side.RIGHT, right)
    }

    private fun updatePane(side: Side, f: (PaneState) -> PaneState) = _state.update { st ->
        val d = st.dual ?: return@update st
        st.copy(dual = if (side == Side.LEFT) d.copy(left = f(d.left)) else d.copy(right = f(d.right)))
    }

    private fun loadPane(side: Side, dir: File, keepSelection: Boolean = false) {
        updatePane(side) { it.copy(dir = dir, title = titleFor(dir), loading = true, selected = if (keepSelection) it.selected else emptySet()) }
        viewModelScope.launch {
            val s = _state.value
            val list = withContext(Dispatchers.IO) { Storage.listDirectory(dir, s.showHidden, s.sortBy, s.ascending) }
            updatePane(side) { if (it.dir == dir) it.copy(entries = list, loading = false) else it }
        }
    }

    fun dualOpen(side: Side, e: FileEntry) {
        if (e.isDirectory) loadPane(side, e.file) else dualToggle(side, e)
    }

    fun dualUp(side: Side) {
        val p = _state.value.dual?.pane(side) ?: return
        val isRoot = _state.value.volumes.any { it.root.absolutePath == p.dir.absolutePath }
        val parent = p.dir.parentFile
        if (!isRoot && parent != null && parent.canRead()) loadPane(side, parent)
    }

    fun dualToggle(side: Side, e: FileEntry) = updatePane(side) {
        it.copy(selected = if (e.path in it.selected) it.selected - e.path else it.selected + e.path)
    }

    fun dualSetMode(mode: ClipMode) = _state.update { st -> st.copy(dual = st.dual?.copy(mode = mode)) }

    /** Pasa archivos de un panel al otro. Si [files] es null usa la selección de ese panel. */
    fun dualTransfer(from: Side, mode: ClipMode, files: List<File>? = null) {
        val d = _state.value.dual ?: return
        val src = d.pane(from)
        val dst = d.pane(if (from == Side.LEFT) Side.RIGHT else Side.LEFT)
        val items = files ?: src.selected.map(::File)
        if (items.isEmpty()) { toast("Selecciona algo primero"); return }
        if (items.any { it.parentFile?.absolutePath == dst.dir.absolutePath }) { toast("Ya está en esa carpeta"); return }
        prefs.lastDualDir = dst.dir.absolutePath
        updatePane(from) { it.copy(selected = emptySet()) }
        val verb = if (mode == ClipMode.COPY) "Copiando" else "Moviendo"
        runJob("$verb ${items.size} elemento(s) a ${dst.dir.name}") { report ->
            val total = Storage.totalSize(items).coerceAtLeast(1)
            val started = System.currentTimeMillis()
            val cb: (Long, String) -> Unit = { done, name ->
                val secs = ((System.currentTimeMillis() - started) / 1000.0).coerceAtLeast(0.2)
                report(done.toFloat() / total, name, "${Storage.formatBytes(done)} de ${Storage.formatBytes(total)}", "${Storage.formatBytes((done / secs).toLong())}/s")
            }
            if (mode == ClipMode.COPY) Storage.copy(items, dst.dir, { jobCancelled }, cb) else Storage.move(items, dst.dir, { jobCancelled }, cb)
            "${items.size} elemento(s) ${if (mode == ClipMode.COPY) "copiados" else "movidos"} a ${dst.dir.name}"
        }
    }

    private fun reloadDual() {
        val d = _state.value.dual ?: return
        loadPane(Side.LEFT, d.left.dir)
        loadPane(Side.RIGHT, d.right.dir)
    }

    fun closeDual() {
        _state.update { it.copy(dual = null) }
        reloadCurrent()
    }

    fun toggleSelect(e: FileEntry) = _state.update {
        val sel = if (e.path in it.selected) it.selected - e.path else it.selected + e.path
        it.copy(selected = sel, selecting = sel.isNotEmpty() || it.selecting)
    }

    fun startSelecting() = _state.update { it.copy(selecting = !it.selecting, selected = emptySet()) }
    fun selectAll() = _state.update { it.copy(selected = it.visibleEntries.map { e -> e.path }.toSet(), selecting = true) }
    fun clearSelection() = _state.update { it.copy(selected = emptySet(), selecting = false) }

    private fun selectedFiles(): List<File> = _state.value.selected.map(::File)

    fun copySelected() = setClipboard(selectedFiles(), ClipMode.COPY)
    fun moveSelected() = setClipboard(selectedFiles(), ClipMode.MOVE)
    fun setClipboard(files: List<File>, mode: ClipMode) {
        if (files.isEmpty()) return
        val from = files.first().parentFile
        if (from != null) { openDual(from, files, mode); return }
        _state.update { it.copy(clipboard = Clipboard(files, mode), selected = emptySet(), selecting = false, dialog = null) }
        toast("${files.size} elemento(s) listos para ${if (mode == ClipMode.COPY) "copiar" else "mover"}. Ve al destino y toca Pegar aquí.")
    }

    fun cancelClipboard() = _state.update { it.copy(clipboard = null) }

    fun pasteHere() {
        val clip = _state.value.clipboard ?: return
        val dest = _state.value.currentDir ?: return
        _state.update { it.copy(clipboard = null) }
        val verb = if (clip.mode == ClipMode.COPY) "Copiando" else "Moviendo"
        runJob("$verb ${clip.files.size} elemento(s)") { report ->
            val total = Storage.totalSize(clip.files).coerceAtLeast(1)
            val started = System.currentTimeMillis()
            val cb: (Long, String) -> Unit = { done, name ->
                val secs = ((System.currentTimeMillis() - started) / 1000.0).coerceAtLeast(0.2)
                report(done.toFloat() / total, name, "${Storage.formatBytes(done)} de ${Storage.formatBytes(total)}", "${Storage.formatBytes((done / secs).toLong())}/s")
            }
            if (clip.mode == ClipMode.COPY) Storage.copy(clip.files, dest, { jobCancelled }, cb)
            else Storage.move(clip.files, dest, { jobCancelled }, cb)
            "${clip.files.size} elemento(s) ${if (clip.mode == ClipMode.COPY) "copiados" else "movidos"}"
        }
    }

    // ---------------- Trabajos en curso ----------------

    private fun runJob(title: String, block: suspend (report: (Float, String, String, String) -> Unit) -> String) {
        jobCancelled = false
        val id = System.currentTimeMillis().toString()
        _state.update { it.copy(jobTask = TransferTask(id, title, indeterminate = true, cancellable = true)) }
        viewModelScope.launch {
            try {
                val msg = withContext(Dispatchers.IO) {
                    block { p, file, bytes, speed ->
                        _state.update { it.copy(jobTask = it.jobTask?.copy(progress = p, indeterminate = false, currentFile = file, bytesSummary = bytes, speed = speed)) }
                    }
                }
                toast(msg)
            } catch (e: InterruptedException) {
                toast("Operación cancelada")
            } catch (e: Throwable) {
                CrashReporter.reportNonFatal(ctx, title, e)
                toast("Error: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                _state.update { it.copy(jobTask = null) }
                if (_state.value.dual != null) reloadDual() else reloadCurrent()
            }
        }
    }

    fun cancelActiveTask() {
        if (_state.value.extractionTask != null) ExtractionService.cancel(ctx) else jobCancelled = true
    }

    // ---------------- Acciones de archivo ----------------

    fun closeDialog() = _state.update { it.copy(dialog = null) }
    fun showDialog(d: Dialog) = _state.update { it.copy(dialog = d) }

    fun extract(archive: File, target: File, password: String? = null, deleteOriginal: Boolean = false) {
        closeDialog()
        if (_state.value.extractionTask != null) { toast("Ya hay una extracción en curso"); return }
        ExtractionService.start(ctx, archive, target, password, deleteOriginal)
        toast("Extrayendo ${archive.name} en segundo plano")
    }

    fun extractHere(archive: File) = extract(archive, File(archive.parentFile, archive.nameWithoutExtension))

    fun testArchive(archive: File) {
        closeDialog()
        runJob("Comprobando ${archive.name}") { _ -> ArchiveEngine.test(archive) }
    }

    fun showArchiveContent(a: ArchiveAnalysis) = showDialog(Dialog.ArchiveContent(a))

    fun compress(targets: List<File>, name: String, format: String, password: String?) {
        closeDialog()
        clearSelection()
        val parent = targets.first().parentFile ?: return
        val ext = if (format == "7z") ".7z" else ".zip"
        val clean = name.trim().ifBlank { targets.first().nameWithoutExtension }.removeSuffix(ext)
        val out = Storage.uniqueTarget(parent, clean + ext)
        runJob("Comprimiendo → ${out.name}") { report ->
            ArchiveEngine.compress(targets, out, format, password, { jobCancelled }) { p -> report(p, out.name, "", "") }
            "${out.name} creado"
        }
    }

    fun requestDelete(files: List<File>) = showDialog(Dialog.ConfirmDelete(files))

    fun deleteFiles(files: List<File>, permanent: Boolean) {
        closeDialog(); clearSelection()
        runJob(if (permanent) "Eliminando" else "Enviando a Papelera") { report ->
            files.forEachIndexed { i, f ->
                report(i.toFloat() / files.size, f.name, "", "")
                if (permanent) f.deleteRecursively() else Storage.moveToTrash(ctx, f)
            }
            if (permanent) "${files.size} elemento(s) eliminados" else "${files.size} elemento(s) en la Papelera"
        }
    }

    fun requestRename(f: File) = showDialog(Dialog.Input(InputKind.RENAME, "Renombrar", f.name, f))
    fun requestNewFolder() { _state.value.currentDir?.let { showDialog(Dialog.Input(InputKind.NEW_FOLDER, "Nueva carpeta", "", it)) } }

    fun submitInput(d: Dialog.Input, value: String) {
        closeDialog()
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    when (d.kind) {
                        InputKind.RENAME -> Storage.rename(d.target!!, value).let { "Renombrado a ${it.name}" }
                        InputKind.NEW_FOLDER -> Storage.createFolder(d.target!!, value).let { "Carpeta ${it.name} creada" }
                        InputKind.COMPRESS_NAME -> ""
                    }
                }
            }
            toast(res.getOrElse { it.message ?: "Error" })
            reloadCurrent()
        }
    }

    fun openProperties(f: File) {
        viewModelScope.launch {
            val basic = withContext(Dispatchers.IO) { Storage.basicProperties(f) }
            _state.update { it.copy(dialog = Dialog.Properties(basic)) }
            if (!f.isDirectory) {
                val full = withContext(Dispatchers.IO) { runCatching { Storage.computeHashes(f) }.getOrNull() }
                if (full != null) _state.update { st -> if ((st.dialog as? Dialog.Properties)?.props?.file == f) st.copy(dialog = Dialog.Properties(full)) else st }
            }
        }
    }

    private fun uriFor(f: File) = FileProvider.getUriForFile(ctx, "${ctx.packageName}.provider", f)

    fun openWith(f: File) {
        closeDialog()
        runCatching {
            val i = Intent(Intent.ACTION_VIEW).setDataAndType(uriFor(f), Storage.mimeOf(f))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(Intent.createChooser(i, "Abrir ${f.name}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { toast("No hay app para abrir ${f.name}") }
    }

    fun share(files: List<File>) {
        closeDialog()
        runCatching {
            val i = if (files.size == 1) Intent(Intent.ACTION_SEND).setType(Storage.mimeOf(files[0])).putExtra(Intent.EXTRA_STREAM, uriFor(files[0]))
            else Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(files.map { uriFor(it) }))
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ctx.startActivity(Intent.createChooser(i, "Compartir").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { toast("No se pudo compartir") }
    }

    fun install(f: File) { closeDialog(); runCatching { Updater.install(ctx, f) }.onFailure { toast("No se pudo abrir el instalador: ${it.message}") } }

    /** Acción principal según el tipo: visor interno o app externa. */
    fun openFile(e: FileEntry) {
        when (e.kind) {
            FileKind.IMAGE -> showDialog(Dialog.Image(e.file))
            FileKind.VIDEO -> showDialog(Dialog.Video(e.file))
            FileKind.PDF -> showDialog(Dialog.Pdf(e.file))
            FileKind.TEXT -> openTextEditor(e.file)
            FileKind.APK -> install(e.file)
            else -> openWith(e.file)
        }
    }

    fun openTextEditor(f: File) {
        viewModelScope.launch {
            if (f.length() > 2L * 1024 * 1024) { openWith(f); return@launch }
            val text = withContext(Dispatchers.IO) { runCatching { f.readText() }.getOrNull() }
            if (text == null) toast("No se pudo leer ${f.name}") else showDialog(Dialog.TextEditor(f, text))
        }
    }

    fun saveText(f: File, content: String) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { f.writeText(content) }.isSuccess }
            toast(if (ok) "Guardado ${f.name}" else "Error al guardar")
            if (ok) closeDialog()
        }
    }

    // ---------------- Herramientas ----------------

    fun openTrash() {
        showDialog(Dialog.Trash)
        viewModelScope.launch {
            val t = withContext(Dispatchers.IO) { Storage.trashEntries(ctx) }
        _state.update { it.copy(trash = t) }
        }
    }

    fun restore(e: TrashEntry) = viewModelScope.launch {
        val r = withContext(Dispatchers.IO) { runCatching { Storage.restore(e) } }
        toast(r.fold({ "Restaurado: ${it.name}" }, { "Error: ${it.message}" }))
        val t = withContext(Dispatchers.IO) { Storage.trashEntries(ctx) }
        _state.update { it.copy(trash = t) }
        reloadCurrent()
    }

    fun deleteForever(e: TrashEntry) = viewModelScope.launch {
        withContext(Dispatchers.IO) { Storage.deleteForever(e) }
        val t = withContext(Dispatchers.IO) { Storage.trashEntries(ctx) }
        _state.update { it.copy(trash = t) }
        toast("Eliminado definitivamente")
    }

    fun emptyTrash() = viewModelScope.launch {
        withContext(Dispatchers.IO) { Storage.emptyTrash(ctx) }
        _state.update { it.copy(trash = emptyList()) }
        toast("Papelera vaciada")
    }

    fun openDuplicates() {
        showDialog(Dialog.Duplicates)
        _state.update { it.copy(scanningDuplicates = true, duplicates = emptyList(), duplicateStatus = "Buscando archivos del mismo tamaño…") }
        viewModelScope.launch {
            val roots = _state.value.volumes.map { it.root }
            val groups = withContext(Dispatchers.IO) {
                runCatching { Storage.scanDuplicates(roots) { msg -> _state.update { it.copy(duplicateStatus = msg) } } }.getOrDefault(emptyList())
            }
            _state.update { it.copy(duplicates = groups, scanningDuplicates = false) }
        }
    }

    fun deleteDuplicates(groups: List<DuplicateGroup>) {
        val files = groups.flatMap { it.redundant }
        closeDialog()
        runJob("Enviando duplicados a la Papelera") { report ->
            files.forEachIndexed { i, f -> report(i.toFloat() / files.size, f.name, "", ""); Storage.moveToTrash(ctx, f) }
            "${files.size} duplicado(s) enviados a la Papelera"
        }
    }

    fun openAnalyzer(v: StorageVolume? = null) {
        val vol = v ?: _state.value.volumes.firstOrNull() ?: return
        showDialog(Dialog.Analyzer(vol))
        _state.update { it.copy(analyzing = true, breakdown = null) }
        viewModelScope.launch {
            val b = withContext(Dispatchers.IO) { runCatching { Storage.analyzeUsage(vol) }.getOrNull() }
            _state.update { it.copy(breakdown = b, analyzing = false) }
        }
    }

    fun openBios() {
        showDialog(Dialog.Bios)
        _state.update { it.copy(scanningBios = true, bios = emptyList()) }
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { EmuTools.validateBios(_state.value.volumes.map { it.root }) }
            _state.update { it.copy(bios = r, scanningBios = false) }
        }
    }

    fun backupSaves() {
        runJob("Respaldando partidas") { report ->
            val out = EmuTools.backupSaves(_state.value.volumes.map { it.root }) { msg -> report(0f, msg, "", "") }
            "Respaldo guardado en Arkive/Backups/${out.name}"
        }
    }

    fun migrate(from: StorageVolume, to: StorageVolume) {
        closeDialog()
        runJob("Pasando a ${to.label}") { report ->
            val n = EmuTools.migrate(from.root, to.root, { jobCancelled }) { p, name -> report(p, name, "", "") }
            if (n == 0) "La microSD ya está al día" else "$n archivo(s) copiados a ${to.label}"
        }
    }

    fun openUpdate() {
        showDialog(Dialog.Update)
        _state.update { it.copy(checkingUpdate = true, updateError = null) }
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Updater.check() } }
            _state.update { it.copy(checkingUpdate = false, update = r.getOrNull(), updateError = r.exceptionOrNull()?.message) }
        }
    }

    fun downloadUpdate() {
        val url = _state.value.update?.downloadUrl ?: return
        _state.update { it.copy(downloadingUpdate = true, updateProgress = 0f) }
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Updater.download(ctx, url) { p -> _state.update { it.copy(updateProgress = p) } } } }
            _state.update { it.copy(downloadingUpdate = false) }
            r.onSuccess { Updater.install(ctx, it) }.onFailure { e -> _state.update { it.copy(updateError = e.message) } }
        }
    }

    fun sendReport(report: File) {
        closeDialog()
        runCatching { ctx.startActivity(CrashReporter.issueIntent(report)) }
        CrashReporter.discard(report)
        _state.update { it.copy(pendingReports = CrashReporter.pending(ctx).size) }
    }

    fun discardReport(report: File) {
        closeDialog()
        CrashReporter.discard(report)
        _state.update { it.copy(pendingReports = CrashReporter.pending(ctx).size) }
    }

    // ---------------- Ajustes ----------------

    fun setAccent(i: Int) { prefs.accentIndex = i; _state.update { it.copy(accentIndex = i) } }
    fun setUiScale(i: Int) { prefs.uiScaleIndex = i; _state.update { it.copy(uiScaleIndex = i) } }
    fun setBackground(i: Int) { prefs.backgroundIndex = i; _state.update { it.copy(backgroundIndex = i) } }
    fun setShowHidden(v: Boolean) { prefs.showHidden = v; _state.update { it.copy(showHidden = v) }; reloadCurrent() }
    fun setKeepScreenOn(v: Boolean) { prefs.keepScreenOn = v; _state.update { it.copy(keepScreenOn = v) } }

    /** Abrir un comprimido recibido desde otra app. */
    fun openIncoming(file: File) {
        if (!file.exists()) return
        file.parentFile?.let { openDirectory(it) }
        onEntryClick(Storage.toEntry(file))
    }
}
