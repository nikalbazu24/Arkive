package com.arkive.files.core

import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.EncryptionMethod
import net.lingala.zip4j.progress.ProgressMonitor
import net.sf.sevenzipjbinding.ExtractAskMode
import net.sf.sevenzipjbinding.ExtractOperationResult
import net.sf.sevenzipjbinding.IArchiveExtractCallback
import net.sf.sevenzipjbinding.ICryptoGetTextPassword
import net.sf.sevenzipjbinding.IInArchive
import net.sf.sevenzipjbinding.ISequentialOutStream
import net.sf.sevenzipjbinding.PropID
import net.sf.sevenzipjbinding.SevenZip
import net.sf.sevenzipjbinding.SevenZipException
import net.sf.sevenzipjbinding.impl.RandomAccessFileInStream
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZMethod
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile

data class ExtractProgress(
    val fraction: Float,
    val phase: String,
    val currentFile: String,
    val currentItem: Int,
    val totalItems: Int,
    val bytesDone: Long,
    val bytesTotal: Long,
    val bytesPerSec: Long,
)

class WrongPasswordException : Exception("Contraseña incorrecta o requerida para este archivo")

object ArchiveEngine {
    private const val BUF = 512 * 1024

    @Volatile private var nativeReady = false

    private fun ensureLoaded() {
        if (nativeReady && SevenZip.isInitializedSuccessfully()) return
        synchronized(this) {
            if (!SevenZip.isInitializedSuccessfully()) {
                System.loadLibrary("7-Zip-JBinding")
                SevenZip.initLoadedLibraries()
            }
            nativeReady = true
        }
    }

    private inline fun <T> openArchive(file: File, password: String? = null, block: (IInArchive) -> T): T {
        ensureLoaded()
        RandomAccessFile(file, "r").use { raf ->
            val archive = if (password.isNullOrEmpty()) SevenZip.openInArchive(null, RandomAccessFileInStream(raf))
            else SevenZip.openInArchive(null, RandomAccessFileInStream(raf), password)
            try {
                return block(archive)
            } finally {
                runCatching { archive.close() }
            }
        }
    }

    private fun IInArchive.path(i: Int, fallback: String): String =
        (getProperty(i, PropID.PATH) as? String)?.takeIf { it.isNotBlank() } ?: fallback

    private fun IInArchive.isFolder(i: Int): Boolean = getProperty(i, PropID.IS_FOLDER) as? Boolean ?: false

    private fun IInArchive.size(i: Int): Long = (getProperty(i, PropID.SIZE) as? Number)?.toLong() ?: 0L

    private fun IInArchive.encrypted(i: Int): Boolean = getProperty(i, PropID.ENCRYPTED) as? Boolean ?: false

    /** Lee el índice del comprimido y sugiere dónde extraerlo. */
    fun analyze(file: File, volumeRoot: File): ArchiveAnalysis = openArchive(file) { a ->
        val n = a.numberOfItems
        val names = ArrayList<String>()
        var total = 0L
        var enc = false
        val fallback = file.nameWithoutExtension
        for (i in 0 until n) {
            if (!a.isFolder(i)) {
                names += a.path(i, fallback)
                total += a.size(i)
            }
            if (!enc && a.encrypted(i)) enc = true
        }
        val platform = Platform.fromArchiveEntries(file.name, names)
            ?: Platform.detect(file.parent ?: "", file.extension)
        val romsRoot = listOf(File(volumeRoot, "ROMs"), File(volumeRoot, "roms")).firstOrNull { it.isDirectory } ?: File(volumeRoot, "ROMs")
        val suggested = if (platform != null) File(romsRoot, platform.folder) else file.parentFile ?: volumeRoot
        ArchiveAnalysis(
            file = file,
            format = a.archiveFormat?.methodName ?: file.extension.uppercase(),
            entries = names.take(200), totalEntries = names.size, totalSize = total,
            platform = platform, suggestedDir = suggested, encrypted = enc,
        )
    }

    /**
     * Extrae todo el contenido en [targetDir]. Si el comprimido tiene una sola carpeta raíz se respeta;
     * si trae muchos archivos sueltos se extraen tal cual.
     */
    fun extract(
        file: File,
        targetDir: File,
        password: String?,
        isCancelled: () -> Boolean,
        onProgress: (ExtractProgress) -> Unit,
    ): File {
        targetDir.mkdirs()
        val started = System.currentTimeMillis()
        onProgress(ExtractProgress(0f, "Leyendo índice de ${file.name}", "", 0, 0, 0, 0, 0))
        openArchive(file, password) { a ->
            val n = a.numberOfItems
            val totalBytes = (0 until n).sumOf { a.size(it) }
            val indices = IntArray(n) { it }
            var bytesDone = 0L
            var current = 0
            var errors = 0
            var badPassword = false
            var out: BufferedOutputStream? = null
            var currentName = ""
            var lastEmit = 0L
            val fallback = file.nameWithoutExtension

            fun emit(force: Boolean = false) {
                val now = System.currentTimeMillis()
                if (!force && now - lastEmit < 150) return
                lastEmit = now
                val secs = ((now - started) / 1000.0).coerceAtLeast(0.2)
                onProgress(ExtractProgress(
                    fraction = if (totalBytes > 0) (bytesDone.toFloat() / totalBytes).coerceIn(0f, 1f) else current.toFloat() / n.coerceAtLeast(1),
                    phase = "Extrayendo", currentFile = currentName, currentItem = current, totalItems = n,
                    bytesDone = bytesDone, bytesTotal = totalBytes, bytesPerSec = (bytesDone / secs).toLong(),
                ))
            }

            fun closeOut() {
                runCatching { out?.flush(); out?.close() }
                out = null
            }

            val callback = object : IArchiveExtractCallback, ICryptoGetTextPassword {
                override fun getStream(index: Int, mode: ExtractAskMode): ISequentialOutStream? {
                    closeOut()
                    if (isCancelled()) throw SevenZipException("Extracción cancelada")
                    if (mode != ExtractAskMode.EXTRACT) return null
                    val name = a.path(index, fallback)
                    current = index + 1
                    currentName = name.substringAfterLast('/').substringAfterLast('\\')
                    val target = safeResolve(targetDir, name)
                    if (a.isFolder(index)) {
                        target.mkdirs()
                        return null
                    }
                    target.parentFile?.mkdirs()
                    val stream = BufferedOutputStream(FileOutputStream(target), BUF)
                    out = stream
                    return ISequentialOutStream { data ->
                        if (isCancelled()) throw SevenZipException("Extracción cancelada")
                        stream.write(data)
                        bytesDone += data.size
                        emit()
                        data.size
                    }
                }

                override fun prepareOperation(mode: ExtractAskMode) {}

                override fun setOperationResult(result: ExtractOperationResult) {
                    closeOut()
                    if (result != ExtractOperationResult.OK) {
                        errors++
                        val wasEncrypted = current > 0 && a.encrypted(current - 1)
                        if (result == ExtractOperationResult.WRONG_PASSWORD ||
                            (wasEncrypted && (result == ExtractOperationResult.DATAERROR || result == ExtractOperationResult.CRCERROR))
                        ) badPassword = true
                    }
                }

                override fun setTotal(total: Long) {}
                override fun setCompleted(complete: Long) {}
                override fun cryptoGetTextPassword(): String {
                    if (password.isNullOrEmpty()) {
                        badPassword = true
                        throw SevenZipException("Contraseña requerida")
                    }
                    return password
                }
            }

            try {
                a.extract(indices, false, callback)
            } catch (e: SevenZipException) {
                closeOut()
                if (isCancelled()) throw InterruptedException("Extracción cancelada")
                if (badPassword) throw WrongPasswordException()
                throw e
            }
            closeOut()
            if (badPassword) throw WrongPasswordException()
            emit(true)
            if (errors > 0 && errors >= n) throw IllegalStateException("No se pudo extraer: archivo dañado")
        }
        return targetDir
    }

    /** Verifica cada archivo interno sin escribir nada. */
    fun test(file: File, password: String? = null): String = openArchive(file, password) { a ->
        val format = a.archiveFormat?.methodName ?: file.extension.uppercase()
        val n = a.numberOfItems
        var failed = 0
        a.extract(IntArray(n) { it }, true, object : IArchiveExtractCallback, ICryptoGetTextPassword {
            override fun getStream(index: Int, mode: ExtractAskMode): ISequentialOutStream? = null
            override fun prepareOperation(mode: ExtractAskMode) {}
            override fun setOperationResult(result: ExtractOperationResult) { if (result != ExtractOperationResult.OK) failed++ }
            override fun setTotal(total: Long) {}
            override fun setCompleted(complete: Long) {}
            override fun cryptoGetTextPassword(): String = password ?: throw SevenZipException("Contraseña requerida")
        })
        if (failed > 0) throw IllegalStateException("$format con $failed archivo(s) dañado(s) o cifrado(s)")
        "$format íntegro · $n archivo(s) verificados"
    }

    /** Crea un .zip (con AES-256 si hay contraseña) o un .7z (LZMA2). */
    fun compress(
        files: List<File>,
        output: File,
        format: String,
        password: String?,
        isCancelled: () -> Boolean,
        onProgress: (Float) -> Unit,
    ): File {
        output.parentFile?.mkdirs()
        if (output.exists()) output.delete()
        if (format == "7z") {
            val all = files.flatMap { root ->
                if (root.isDirectory) root.walkTopDown().map { it to root.parentFile!! }.toList() else listOf(root to root.parentFile!!)
            }
            val total = all.filter { it.first.isFile }.sumOf { it.first.length() }.coerceAtLeast(1)
            var done = 0L
            SevenZOutputFile(output).use { out ->
                out.setContentCompression(SevenZMethod.LZMA2)
                val buf = ByteArray(BUF)
                for ((f, base) in all) {
                    if (isCancelled()) throw InterruptedException("Cancelado")
                    val rel = f.absolutePath.removePrefix(base.absolutePath).trimStart('/')
                    val entry: SevenZArchiveEntry = out.createArchiveEntry(f, rel)
                    out.putArchiveEntry(entry)
                    if (f.isFile) {
                        FileInputStream(f).use { input ->
                            while (true) {
                                if (isCancelled()) throw InterruptedException("Cancelado")
                                val r = input.read(buf)
                                if (r < 0) break
                                out.write(buf, 0, r)
                                done += r
                                onProgress(done.toFloat() / total)
                            }
                        }
                    }
                    out.closeArchiveEntry()
                }
            }
        } else {
            val zip = if (password.isNullOrEmpty()) ZipFile(output) else ZipFile(output, password.toCharArray())
            zip.isRunInThread = true
            val params = ZipParameters().apply {
                compressionLevel = CompressionLevel.NORMAL
                if (!password.isNullOrEmpty()) {
                    isEncryptFiles = true
                    encryptionMethod = EncryptionMethod.AES
                    aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                }
            }
            for (f in files) {
                if (f.isDirectory) zip.addFolder(f, params) else zip.addFile(f, params)
                val monitor = zip.progressMonitor
                while (monitor.state != ProgressMonitor.State.READY) {
                    if (isCancelled()) monitor.isCancelAllTasks = true
                    onProgress(monitor.percentDone / 100f)
                    Thread.sleep(120)
                }
                if (monitor.result == ProgressMonitor.Result.ERROR) throw monitor.exception ?: IllegalStateException("Error al comprimir")
                if (monitor.result == ProgressMonitor.Result.CANCELLED) throw InterruptedException("Cancelado")
            }
            zip.close()
        }
        onProgress(1f)
        return output
    }

    private fun safeResolve(targetDir: File, entryName: String): File {
        val clean = entryName.replace('\\', '/')
        val out = File(targetDir, clean)
        if (!out.canonicalPath.startsWith(targetDir.canonicalPath)) {
            throw SecurityException("Ruta insegura en archivo comprimido: $entryName")
        }
        return out
    }
}
