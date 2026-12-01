package com.arkive.files.core

import android.content.Context
import android.content.pm.PackageManager
import net.lingala.zip4j.ZipFile
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object EmuTools {

    private data class EmuSpec(val pkg: String, val name: String, val platform: Platform)

    private val knownEmulators = listOf(
        EmuSpec("xyz.aethersx2.android", "NetherSX2 / AetherSX2", Platform.PS2),
        EmuSpec("com.github.stenzek.duckstation", "DuckStation", Platform.PSX),
        EmuSpec("com.epsxe.ePSXe", "ePSXe", Platform.PSX),
        EmuSpec("org.ppsspp.ppssppgold", "PPSSPP Gold", Platform.PSP),
        EmuSpec("org.ppsspp.ppsspp", "PPSSPP", Platform.PSP),
        EmuSpec("org.dolphinemu.dolphinemu", "Dolphin", Platform.GC),
        EmuSpec("org.mm.jr", "Dolphin MMJR", Platform.WII),
        EmuSpec("org.citron.citron_emu", "Citron", Platform.SWITCH),
        EmuSpec("org.sudachi.sudachi_emu", "Sudachi", Platform.SWITCH),
        EmuSpec("org.yuzu.yuzu_emu", "Yuzu", Platform.SWITCH),
        EmuSpec("org.uzuy.uzuy_emu", "Uzuy", Platform.SWITCH),
        EmuSpec("dev.suyu.suyu_emu", "Suyu", Platform.SWITCH),
        EmuSpec("skyline.purple", "Skyline", Platform.SWITCH),
        EmuSpec("org.stratoemu.strato", "Strato", Platform.SWITCH),
        EmuSpec("com.fastemulator.gba", "My Boy!", Platform.GBA),
        EmuSpec("com.dsemu.drastic", "DraStic", Platform.NDS),
        EmuSpec("me.magnum.melonds", "melonDS", Platform.NDS),
        EmuSpec("org.azahar_emu.azahar", "Azahar", Platform.N3DS),
        EmuSpec("io.github.lime3ds.android", "Lime3DS", Platform.N3DS),
        EmuSpec("org.citra.citra_emu", "Citra", Platform.N3DS),
        EmuSpec("com.flyinghead.flycast", "Flycast", Platform.DREAMCAST),
        EmuSpec("io.recompiled.redream", "Redream", Platform.DREAMCAST),
        EmuSpec("org.mupen64plusae.v3.fzurita", "M64Plus FZ", Platform.N64),
        EmuSpec("com.retroarch.aarch64", "RetroArch 64", Platform.SNES),
        EmuSpec("com.retroarch", "RetroArch", Platform.SNES),
        EmuSpec("com.winlator.cmod", "Winlator Cmod", Platform.WINDOWS),
        EmuSpec("com.winlator", "Winlator", Platform.WINDOWS),
        EmuSpec("com.winlator.glibc", "Winlator Glibc", Platform.WINDOWS),
        EmuSpec("com.xiaoji.egggame", "GameHub", Platform.WINDOWS),
    )

    private fun installed(pm: PackageManager, pkg: String): Boolean = try {
        pm.getPackageInfo(pkg, 0); true
    } catch (_: PackageManager.NameNotFoundException) { false }

    fun romsRoot(volumeRoot: File): File =
        listOf(File(volumeRoot, "ROMs"), File(volumeRoot, "roms"), File(volumeRoot, "Roms")).firstOrNull { it.isDirectory } ?: File(volumeRoot, "ROMs")

    private fun platformFolder(volumeRoots: List<File>, p: Platform): File {
        for (root in volumeRoots) {
            val roms = romsRoot(root)
            roms.listFiles()?.firstOrNull { it.isDirectory && Platform.fromFolderName(it.name) == p }?.let { return it }
        }
        return File(romsRoot(volumeRoots.first()), p.folder)
    }

    /** Emuladores instalados + carpetas de ROMs con juegos (aunque falte el emulador). */
    fun detectConsoles(context: Context, volumeRoots: List<File>): List<InstalledConsole> {
        val pm = context.packageManager
        val result = LinkedHashMap<Platform, InstalledConsole>()
        for (spec in knownEmulators) {
            if (spec.platform in result) continue
            if (installed(pm, spec.pkg)) {
                val folder = platformFolder(volumeRoots, spec.platform)
                result[spec.platform] = InstalledConsole(spec.platform, spec.name, spec.pkg, folder, folder.list()?.size ?: 0)
            }
        }
        for (root in volumeRoots) {
            romsRoot(root).listFiles()?.filter { it.isDirectory }?.forEach { sub ->
                val p = Platform.fromFolderName(sub.name) ?: return@forEach
                val count = sub.list()?.count { !it.startsWith(".") } ?: 0
                if (count > 0 && p !in result) {
                    result[p] = InstalledConsole(p, "Carpeta ROMs/${sub.name}", null, sub, count)
                }
            }
        }
        return result.values.sortedBy { it.platform.ordinal }
    }

    // ---------------- BIOS ----------------

    private val knownBios = mapOf(
        "924e392ed05558ffdb115408c263dccf" to "PlayStation 1 (SCPH-1001)",
        "490f666e1afb15b7362b406ed1cea246" to "PlayStation 1 (SCPH-5501 USA)",
        "8dd7d5296a650fac7319bce665a6a53c" to "PlayStation 1 (SCPH-5500 JPN)",
        "32736f17079d0b2b7024407c39bd3050" to "PlayStation 1 (SCPH-5502 EUR)",
        "a860e8c0b6d573d191e4ec7db1b1e4f6" to "Game Boy Advance (GBA BIOS)",
        "e10c53c2f8b90bab96ead2d368858623" to "Dreamcast (dc_boot.bin)",
    )

    private val biosExt = setOf("bin", "rom", "bios", "img", "zip")

    fun validateBios(volumeRoots: List<File>): List<BiosResult> {
        val dirs = volumeRoots.flatMap { r ->
            listOf(File(r, "BIOS"), File(r, "bios"), File(r, "Bios"), File(r, "RetroArch/system"), File(r, "ROMs/bios"), File(r, "ROMs/BIOS"))
        }.filter { it.isDirectory }.distinctBy { it.canonicalPath }
        val out = ArrayList<BiosResult>()
        for (d in dirs) {
            d.walkTopDown().maxDepth(3).filter { it.isFile && it.extension.lowercase() in biosExt && it.length() < 64L * 1024 * 1024 }.forEach { f ->
                val md5 = runCatching { Storage.md5(f) }.getOrDefault("")
                val sys = knownBios[md5]
                out += BiosResult(f, sys ?: "Desconocida / personalizada", md5, sys != null)
            }
        }
        return out.sortedWith(compareByDescending<BiosResult> { it.valid }.thenBy { it.file.name })
    }

    // ---------------- Respaldo de partidas ----------------

    private val saveExt = setOf("ps2", "mcr", "mcd", "srm", "sav", "dsv", "eep", "fla", "sra")

    fun backupSaves(volumeRoots: List<File>, onStatus: (String) -> Unit): File {
        val saves = ArrayList<File>()
        for (r in volumeRoots) {
            r.walkTopDown()
                .onEnter { !it.name.startsWith(".") && it.name != "Arkive" && !(it.name == "data" && it.parentFile?.name == "Android") }
                .maxDepth(8)
                .filter { it.isFile && it.extension.lowercase() in saveExt && it.length() < 256L * 1024 * 1024 }
                .forEach { saves += it }
        }
        if (saves.isEmpty()) throw IllegalStateException("No se encontraron partidas guardadas (.ps2, .mcr, .srm, .sav…)")
        val dir = File(Storage.internalRoot, "Arkive/Backups").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date())
        val out = File(dir, "Arkive_Saves_$stamp.zip")
        ZipFile(out).use { zip ->
            saves.forEachIndexed { i, f ->
                onStatus("Guardando ${i + 1} de ${saves.size}: ${f.name}")
                val params = net.lingala.zip4j.model.ZipParameters().apply {
                    val root = volumeRoots.firstOrNull { f.absolutePath.startsWith(it.absolutePath) }
                    fileNameInZip = if (root != null) f.absolutePath.removePrefix(root.absolutePath).trimStart('/') else f.name
                }
                zip.addFile(f, params)
            }
        }
        return out
    }

    // ---------------- Migración a microSD nueva ----------------

    private val migrateFolders = listOf("ROMs", "roms", "BIOS", "bios", "Saves", "saves", "RetroArch")

    fun migrate(from: File, to: File, isCancelled: () -> Boolean, onProgress: (Float, String) -> Unit): Int {
        val pairs = migrateFolders.map { File(from, it) }.filter { it.isDirectory }
            .flatMap { dir -> dir.walkTopDown().filter { it.isFile }.map { it to File(to, it.absolutePath.removePrefix(from.absolutePath).trimStart('/')) }.toList() }
            .filter { (src, dst) -> !(dst.exists() && dst.length() == src.length()) }
        if (pairs.isEmpty()) return 0
        val total = pairs.sumOf { it.first.length() }.coerceAtLeast(1)
        var done = 0L
        val buf = ByteArray(512 * 1024)
        pairs.forEach { (src, dst) ->
            if (isCancelled()) throw InterruptedException("Cancelado")
            dst.parentFile?.mkdirs()
            src.inputStream().use { input ->
                dst.outputStream().use { output ->
                    while (true) {
                        if (isCancelled()) throw InterruptedException("Cancelado")
                        val r = input.read(buf)
                        if (r < 0) break
                        output.write(buf, 0, r)
                        done += r
                        onProgress(done.toFloat() / total, src.name)
                    }
                }
            }
        }
        return pairs.size
    }
}
