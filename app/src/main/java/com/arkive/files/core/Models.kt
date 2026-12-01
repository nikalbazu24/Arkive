package com.arkive.files.core

import java.io.File

enum class FileCategory(val label: String, val color: Long) {
    IMAGES("Fotos", 0xFFFFAB00),
    VIDEOS("Videos", 0xFFF43F5E),
    APKS("APKs", 0xFF00E676),
    ARCHIVES("Comprimidos", 0xFF818CF8),
    DOCUMENTS("Documentos", 0xFF38BDF8),
    AUDIO("Audio", 0xFFEC4899),
}

enum class FileKind { FOLDER, IMAGE, VIDEO, AUDIO, ARCHIVE, APK, PDF, TEXT, DOCUMENT, ROM, OTHER }

enum class SortBy(val label: String) { NAME("Nombre"), DATE("Fecha"), SIZE("Tamaño"), TYPE("Tipo") }

enum class ViewMode { LIST, GRID }

enum class ClipMode { COPY, MOVE }

data class Clipboard(val files: List<File>, val mode: ClipMode)

data class FileEntry(
    val file: File,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
    val ext: String,
    val kind: FileKind,
    val childCount: Int,
    val platform: Platform?,
) {
    val path: String get() = file.absolutePath
}

data class StorageVolume(
    val id: String,
    val label: String,
    val root: File,
    val removable: Boolean,
    val total: Long,
    val free: Long,
) {
    val used: Long get() = (total - free).coerceAtLeast(0)
    val fraction: Float get() = if (total <= 0) 0f else used.toFloat() / total
}

data class TransferTask(
    val id: String,
    val title: String,
    val detail: String = "",
    val progress: Float = 0f,
    val indeterminate: Boolean = false,
    val phase: String = "",
    val currentFile: String = "",
    val itemCounter: String = "",
    val bytesSummary: String = "",
    val speed: String = "",
    val cancellable: Boolean = false,
    val done: Boolean = false,
    val error: String? = null,
)

data class ArchiveAnalysis(
    val file: File,
    val format: String,
    val entries: List<String>,
    val totalEntries: Int,
    val totalSize: Long,
    val platform: Platform?,
    val suggestedDir: File,
    val encrypted: Boolean,
)

data class TrashEntry(
    val id: String,
    val name: String,
    val originalPath: String,
    val trashedPath: String,
    val deletedAt: Long,
    val size: Long,
    val isDirectory: Boolean,
)

data class DuplicateGroup(
    val id: String,
    val name: String,
    val keep: File,
    val redundant: List<File>,
    val sizePerCopy: Long,
    val hash: String,
)

data class UsageItem(val file: File, val size: Long, val isDirectory: Boolean)

data class StorageBreakdown(
    val volume: StorageVolume,
    val topFolders: List<UsageItem>,
    val largestFiles: List<UsageItem>,
)

data class FileProperties(
    val file: File,
    val isDirectory: Boolean,
    val size: Long,
    val childCount: Int,
    val modified: Long,
    val mime: String,
    val permissions: String,
    val md5: String? = null,
    val sha1: String? = null,
    val sha256: String? = null,
    val crc32: String? = null,
    val computing: Boolean = false,
)

data class BiosResult(val file: File, val system: String, val md5: String, val valid: Boolean)

data class InstalledConsole(
    val platform: Platform,
    val emulatorName: String,
    val packageName: String?,
    val folder: File,
    val itemCount: Int,
)

data class UpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val notes: String,
    val downloadUrl: String?,
    val available: Boolean,
)

data class FolderInfo(
    val file: File,
    val files: Int,
    val folders: Int,
    val archives: Int,
    val totalSize: Long,
    val modified: Long,
    val platform: Platform?,
    val emulator: String?,
)
