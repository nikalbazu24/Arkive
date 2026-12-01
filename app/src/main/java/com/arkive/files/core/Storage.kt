package com.arkive.files.core

import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.webkit.MimeTypeMap
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.PriorityQueue
import java.util.zip.CRC32

object Storage {
    const val TRASH_DIR = ".ArkiveTrash"
    private const val TRASH_INDEX = "index.json"
    private const val BUF = 512 * 1024

    val internalRoot: File get() = Environment.getExternalStorageDirectory()

    private val imageExt = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif")
    private val videoExt = setOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "m4v", "ts")
    private val audioExt = setOf("mp3", "flac", "ogg", "opus", "wav", "m4a", "aac", "wma")
    val archiveExt = setOf("zip", "7z", "rar", "tar", "gz", "tgz", "bz2", "tbz2", "xz", "txz", "cab", "lzh", "arj", "lzma", "z", "001")
    private val textExt = setOf("txt", "ini", "cfg", "conf", "json", "xml", "log", "md", "cht", "csv", "yml", "yaml", "properties", "sh", "bat", "lua", "py")
    private val docExt = setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "rtf", "epub")
    private val romExt = setOf("iso", "chd", "cue", "bin", "cso", "pbp", "nsp", "xci", "nsz", "3ds", "cia", "cci", "nds", "gba", "gbc", "gb",
        "n64", "z64", "v64", "sfc", "smc", "nes", "gcm", "rvz", "gcz", "wbfs", "wad", "cdi", "gdi", "md", "gen", "smd", "vpk")

    fun classify(file: File): FileKind {
        if (file.isDirectory) return FileKind.FOLDER
        return classifyExt(file.extension.lowercase())
    }

    fun classifyExt(ext: String): FileKind = when (ext) {
        in imageExt -> FileKind.IMAGE
        in videoExt -> FileKind.VIDEO
        in audioExt -> FileKind.AUDIO
        in archiveExt -> FileKind.ARCHIVE
        "apk", "apks", "xapk" -> FileKind.APK
        "pdf" -> FileKind.PDF
        in textExt -> FileKind.TEXT
        in docExt -> FileKind.DOCUMENT
        in romExt -> FileKind.ROM
        else -> FileKind.OTHER
    }

    fun isArchive(file: File) = file.isFile && file.extension.lowercase() in archiveExt

    fun mimeOf(file: File): String {
        if (file.isDirectory) return "inode/directory"
        val ext = file.extension.lowercase()
        if (ext == "apk") return "application/vnd.android.package-archive"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
    }

    fun toEntry(f: File): FileEntry {
        val dir = f.isDirectory
        val ext = if (dir) "" else f.extension.lowercase()
        val kind = if (dir) FileKind.FOLDER else classifyExt(ext)
        val platform = when (kind) {
            FileKind.ROM, FileKind.ARCHIVE -> Platform.detect(f.parent ?: "", ext)
            FileKind.FOLDER -> Platform.fromFolderName(f.name)
            else -> null
        }
        return FileEntry(
            file = f, name = f.name, isDirectory = dir,
            size = if (dir) 0 else f.length(), lastModified = f.lastModified(), ext = ext, kind = kind,
            childCount = if (dir) (f.list()?.size ?: 0) else 0, platform = platform,
        )
    }

    fun listDirectory(dir: File, showHidden: Boolean, sort: SortBy, ascending: Boolean): List<FileEntry> {
        val files = dir.listFiles() ?: return emptyList()
        val entries = files.asSequence()
            .filter { showHidden || !it.name.startsWith(".") }
            .map { toEntry(it) }
            .toList()
        return sortEntries(entries, sort, ascending)
    }

    fun sortEntries(list: List<FileEntry>, sort: SortBy, ascending: Boolean): List<FileEntry> {
        val cmp: Comparator<FileEntry> = when (sort) {
            SortBy.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            SortBy.DATE -> compareBy { it.lastModified }
            SortBy.SIZE -> compareBy { it.size }
            SortBy.TYPE -> compareBy<FileEntry> { it.ext }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        }
        val ordered = if (ascending) list.sortedWith(cmp) else list.sortedWith(cmp.reversed())
        return ordered.sortedBy { !it.isDirectory }
    }

    // ---------------- Volúmenes ----------------

    fun volumes(context: Context): List<StorageVolume> {
        val roots = LinkedHashSet<File>()
        roots += internalRoot
        context.getExternalFilesDirs(null).filterNotNull().forEach { f ->
            val p = f.absolutePath
            val idx = p.indexOf("/Android/data/")
            if (idx > 0) roots += File(p.substring(0, idx))
        }
        File("/storage").listFiles()?.forEach { f ->
            if (f.isDirectory && f.canRead() && f.name != "emulated" && f.name != "self") roots += f
        }
        return roots.mapNotNull { root ->
            try {
                val st = StatFs(root.absolutePath)
                val internal = root.absolutePath == internalRoot.absolutePath
                StorageVolume(
                    id = if (internal) "internal" else root.name,
                    label = if (internal) "Interna" else if (roots.size > 2) "microSD · ${root.name}" else "microSD",
                    root = root, removable = !internal,
                    total = st.totalBytes, free = st.availableBytes,
                )
            } catch (_: Throwable) { null }
        }.distinctBy { it.root.canonicalPath }
    }

    fun volumeFor(context: Context, file: File): StorageVolume? {
        val path = file.absolutePath
        return volumes(context).filter { path.startsWith(it.root.absolutePath) }.maxByOrNull { it.root.absolutePath.length }
    }

    // ---------------- Categorías ----------------

    fun listByCategory(roots: List<File>, category: FileCategory, limit: Int = 3000): List<FileEntry> {
        val out = ArrayList<FileEntry>()
        val match: (File) -> Boolean = { f ->
            val k = classifyExt(f.extension.lowercase())
            when (category) {
                FileCategory.IMAGES -> k == FileKind.IMAGE
                FileCategory.VIDEOS -> k == FileKind.VIDEO
                FileCategory.AUDIO -> k == FileKind.AUDIO
                FileCategory.APKS -> k == FileKind.APK
                FileCategory.ARCHIVES -> k == FileKind.ARCHIVE
                FileCategory.DOCUMENTS -> k == FileKind.DOCUMENT || k == FileKind.PDF || k == FileKind.TEXT
            }
        }
        for (root in roots) {
            root.walkTopDown()
                .onEnter { d -> !d.name.startsWith(".") && !(d.name == "data" && d.parentFile?.name == "Android") && !(d.name == "obb" && d.parentFile?.name == "Android") }
                .maxDepth(10)
                .forEach { f ->
                    if (out.size < limit && f.isFile && match(f)) out += toEntry(f)
                }
        }
        return out.sortedByDescending { it.lastModified }
    }

    // ---------------- Operaciones ----------------

    fun uniqueTarget(dir: File, name: String): File {
        var target = File(dir, name)
        if (!target.exists()) return target
        val base = name.substringBeforeLast('.', name)
        val ext = if (name.contains('.') && !name.startsWith(".")) "." + name.substringAfterLast('.') else ""
        var i = 1
        while (target.exists()) {
            target = File(dir, "$base ($i)$ext")
            i++
        }
        return target
    }

    fun totalSize(files: List<File>): Long = files.sumOf { f -> if (f.isDirectory) f.walkTopDown().filter { it.isFile }.sumOf { it.length() } else f.length() }

    /** Copia archivos o carpetas. [onBytes] recibe los bytes copiados hasta ahora. */
    fun copy(sources: List<File>, destDir: File, isCancelled: () -> Boolean = { false }, onProgress: (Long, String) -> Unit): List<File> {
        var done = 0L
        val results = ArrayList<File>()
        for (src in sources) {
            if (src.absolutePath == destDir.absolutePath || destDir.absolutePath.startsWith(src.absolutePath + "/")) {
                throw IllegalArgumentException("No se puede copiar una carpeta dentro de sí misma")
            }
            val target = uniqueTarget(destDir, src.name)
            copyRecursive(src, target, isCancelled) { n, name -> done += n; onProgress(done, name) }
            results += target
        }
        return results
    }

    private fun copyRecursive(src: File, dst: File, isCancelled: () -> Boolean, onChunk: (Long, String) -> Unit) {
        if (isCancelled()) throw InterruptedException("Cancelado")
        if (src.isDirectory) {
            dst.mkdirs()
            src.listFiles()?.forEach { copyRecursive(it, File(dst, it.name), isCancelled, onChunk) }
        } else {
            dst.parentFile?.mkdirs()
            FileInputStream(src).use { input ->
                FileOutputStream(dst).use { output ->
                    val buf = ByteArray(BUF)
                    while (true) {
                        if (isCancelled()) throw InterruptedException("Cancelado")
                        val r = input.read(buf)
                        if (r < 0) break
                        output.write(buf, 0, r)
                        onChunk(r.toLong(), src.name)
                    }
                }
            }
            dst.setLastModified(src.lastModified())
        }
    }

    fun move(sources: List<File>, destDir: File, isCancelled: () -> Boolean = { false }, onProgress: (Long, String) -> Unit): List<File> {
        val results = ArrayList<File>()
        val pending = ArrayList<File>()
        for (src in sources) {
            val target = uniqueTarget(destDir, src.name)
            if (src.renameTo(target)) results += target else pending += src
        }
        if (pending.isNotEmpty()) {
            val copied = copy(pending, destDir, isCancelled, onProgress)
            pending.forEach { it.deleteRecursively() }
            results += copied
        }
        return results
    }

    fun rename(file: File, newName: String): File {
        val clean = newName.trim()
        require(clean.isNotEmpty() && !clean.contains('/')) { "Nombre no válido" }
        val target = File(file.parentFile, clean)
        require(!target.exists()) { "Ya existe un archivo con ese nombre" }
        if (!file.renameTo(target)) throw IllegalStateException("No se pudo renombrar")
        return target
    }

    fun createFolder(parent: File, name: String): File {
        val clean = name.trim()
        require(clean.isNotEmpty() && !clean.contains('/')) { "Nombre no válido" }
        val dir = File(parent, clean)
        require(!dir.exists()) { "Ya existe" }
        if (!dir.mkdirs()) throw IllegalStateException("No se pudo crear la carpeta")
        return dir
    }

    // ---------------- Papelera ----------------

    private fun trashDirFor(context: Context, file: File): File {
        val root = volumeFor(context, file)?.root ?: internalRoot
        return File(root, TRASH_DIR).apply {
            mkdirs()
            File(this, ".nomedia").let { if (!it.exists()) it.createNewFile() }
        }
    }

    private fun readIndex(dir: File): JSONArray = try {
        val f = File(dir, TRASH_INDEX)
        if (f.exists()) JSONArray(f.readText()) else JSONArray()
    } catch (_: Throwable) { JSONArray() }

    private fun writeIndex(dir: File, arr: JSONArray) = File(dir, TRASH_INDEX).writeText(arr.toString())

    fun moveToTrash(context: Context, file: File) {
        val dir = trashDirFor(context, file)
        val id = System.currentTimeMillis().toString() + "_" + (0..9999).random()
        val target = File(dir, id)
        val size = if (file.isDirectory) totalSize(listOf(file)) else file.length()
        val isDir = file.isDirectory
        if (!file.renameTo(target)) {
            copyRecursive(file, target, { false }) { _, _ -> }
            file.deleteRecursively()
        }
        val arr = readIndex(dir)
        arr.put(JSONObject().apply {
            put("id", id); put("name", file.name); put("original", file.absolutePath)
            put("deletedAt", System.currentTimeMillis()); put("size", size); put("dir", isDir)
        })
        writeIndex(dir, arr)
    }

    fun trashEntries(context: Context): List<TrashEntry> {
        val out = ArrayList<TrashEntry>()
        for (v in volumes(context)) {
            val dir = File(v.root, TRASH_DIR)
            if (!dir.isDirectory) continue
            val arr = readIndex(dir)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val trashed = File(dir, o.getString("id"))
                if (!trashed.exists()) continue
                out += TrashEntry(o.getString("id"), o.getString("name"), o.getString("original"), trashed.absolutePath,
                    o.optLong("deletedAt"), o.optLong("size"), o.optBoolean("dir"))
            }
        }
        return out.sortedByDescending { it.deletedAt }
    }

    private fun removeFromIndex(trashed: File) {
        val dir = trashed.parentFile ?: return
        val arr = readIndex(dir)
        val keep = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.getString("id") != trashed.name) keep.put(o)
        }
        writeIndex(dir, keep)
    }

    fun restore(entry: TrashEntry): File {
        val src = File(entry.trashedPath)
        val original = File(entry.originalPath)
        original.parentFile?.mkdirs()
        val target = if (original.exists()) uniqueTarget(original.parentFile!!, original.name) else original
        if (!src.renameTo(target)) {
            copyRecursive(src, target, { false }) { _, _ -> }
            src.deleteRecursively()
        }
        removeFromIndex(src)
        return target
    }

    fun deleteForever(entry: TrashEntry) {
        val f = File(entry.trashedPath)
        f.deleteRecursively()
        removeFromIndex(f)
    }

    fun emptyTrash(context: Context) {
        for (v in volumes(context)) {
            val dir = File(v.root, TRASH_DIR)
            if (dir.isDirectory) {
                dir.listFiles()?.forEach { if (it.name != ".nomedia") it.deleteRecursively() }
            }
        }
    }

    // ---------------- Hashes y propiedades ----------------

    fun basicProperties(file: File): FileProperties {
        val dir = file.isDirectory
        val perms = buildString {
            append(if (dir) "d" else "-")
            append(if (file.canRead()) "r" else "-")
            append(if (file.canWrite()) "w" else "-")
            append(if (file.canExecute()) "x" else "-")
        }
        return FileProperties(
            file = file, isDirectory = dir,
            size = if (dir) totalSize(listOf(file)) else file.length(),
            childCount = if (dir) file.walkTopDown().count() - 1 else 0,
            modified = file.lastModified(), mime = mimeOf(file), permissions = perms,
            computing = !dir,
        )
    }

    fun computeHashes(file: File): FileProperties {
        val md5 = MessageDigest.getInstance("MD5")
        val sha1 = MessageDigest.getInstance("SHA-1")
        val sha256 = MessageDigest.getInstance("SHA-256")
        val crc = CRC32()
        FileInputStream(file).use { input ->
            val buf = ByteArray(BUF)
            while (true) {
                val r = input.read(buf)
                if (r < 0) break
                md5.update(buf, 0, r); sha1.update(buf, 0, r); sha256.update(buf, 0, r); crc.update(buf, 0, r)
            }
        }
        return basicProperties(file).copy(
            md5 = md5.digest().hex(), sha1 = sha1.digest().hex(), sha256 = sha256.digest().hex(),
            crc32 = "%08x".format(crc.value), computing = false,
        )
    }

    fun md5(file: File): String = digest(file, "MD5")
    fun sha1(file: File): String = digest(file, "SHA-1")

    private fun digest(file: File, algo: String): String {
        val md = MessageDigest.getInstance(algo)
        FileInputStream(file).use { input ->
            val buf = ByteArray(BUF)
            while (true) {
                val r = input.read(buf)
                if (r < 0) break
                md.update(buf, 0, r)
            }
        }
        return md.digest().hex()
    }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

    fun folderInfo(dir: File, emulatorFor: (Platform) -> String?): FolderInfo {
        var files = 0; var folders = 0; var archives = 0; var size = 0L
        dir.walkTopDown().drop(1).forEach { f ->
            if (f.isDirectory) folders++ else {
                files++; size += f.length()
                if (f.extension.lowercase() in archiveExt) archives++
            }
        }
        val platform = Platform.fromFolderName(dir.name)
        return FolderInfo(dir, files, folders, archives, size, dir.lastModified(), platform, platform?.let(emulatorFor))
    }

    // ---------------- Análisis de espacio ----------------

    fun analyzeUsage(volume: StorageVolume): StorageBreakdown {
        val folders = (volume.root.listFiles() ?: emptyArray())
            .filter { it.isDirectory && it.name != TRASH_DIR }
            .map { d -> UsageItem(d, d.walkTopDown().filter { it.isFile }.sumOf { it.length() }, true) }
            .sortedByDescending { it.size }
            .take(12)
        val pq = PriorityQueue<UsageItem>(compareBy { it.size })
        volume.root.walkTopDown()
            .onEnter { !(it.name == "data" && it.parentFile?.name == "Android") }
            .filter { it.isFile }
            .forEach { f ->
                val len = f.length()
                if (pq.size < 20) pq.add(UsageItem(f, len, false))
                else if (len > pq.peek()!!.size) { pq.poll(); pq.add(UsageItem(f, len, false)) }
            }
        return StorageBreakdown(volume, folders, pq.toList().sortedByDescending { it.size })
    }

    // ---------------- Duplicados ----------------

    fun scanDuplicates(roots: List<File>, minSize: Long = 1024 * 1024, onStatus: (String) -> Unit = {}): List<DuplicateGroup> {
        val bySize = HashMap<Long, MutableList<File>>()
        roots.forEach { root ->
            root.walkTopDown()
                .onEnter { !it.name.startsWith(".") && !(it.name == "data" && it.parentFile?.name == "Android") }
                .filter { it.isFile && it.length() >= minSize }
                .forEach { bySize.getOrPut(it.length()) { ArrayList() } += it }
        }
        val groups = ArrayList<DuplicateGroup>()
        val candidates = bySize.filterValues { it.size > 1 }
        var n = 0
        candidates.forEach { (size, files) ->
            n++
            onStatus("Comparando $n de ${candidates.size}…")
            files.groupBy { runCatching { sha1(it) }.getOrDefault(it.absolutePath) }
                .filterValues { it.size > 1 }
                .forEach { (hash, same) ->
                    val keep = same.minWith(compareBy<File> { it.lastModified() }.thenBy { it.absolutePath.length })
                    groups += DuplicateGroup(hash.take(12), keep.name, keep, same - keep, size, hash.take(12))
                }
        }
        return groups.sortedByDescending { it.sizePerCopy * it.redundant.size }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return "%.1f KB".format(kb)
        val mb = kb / 1024.0
        if (mb < 1024) return "%.1f MB".format(mb)
        return "%.2f GB".format(mb / 1024.0)
    }
}
