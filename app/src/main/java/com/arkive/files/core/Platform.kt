package com.arkive.files.core

/** Consolas que Arkive reconoce. [folder] es el nombre de carpeta estilo ES-DE dentro de ROMs/. */
enum class Platform(
    val folder: String,
    val short: String,
    val display: String,
    val color: Long,
    val aliases: Set<String>,
    val exts: Set<String>,
) {
    PS2("ps2", "PS2", "PlayStation 2", 0xFF6366F1, setOf("ps2", "playstation2", "aethersx2", "nethersx2"), emptySet()),
    PSX("psx", "PS1", "PlayStation", 0xFF94A3B8, setOf("psx", "ps1", "psone", "playstation", "duckstation"), setOf("ecm", "pbp")),
    PSP("psp", "PSP", "PSP", 0xFF3B82F6, setOf("psp", "ppsspp"), setOf("cso")),
    PSVITA("psvita", "VITA", "PS Vita", 0xFF2563EB, setOf("psvita", "vita"), setOf("vpk")),
    SWITCH("switch", "NSW", "Nintendo Switch", 0xFFF43F5E, setOf("switch", "nsw", "yuzu", "citron", "sudachi"), setOf("nsp", "xci", "nsz", "xcz")),
    GC("gc", "GC", "GameCube", 0xFF8B5CF6, setOf("gc", "gamecube", "ngc", "dolphin"), setOf("gcm", "gcz", "rvz")),
    WII("wii", "WII", "Nintendo Wii", 0xFF818CF8, setOf("wii"), setOf("wbfs", "wad")),
    N3DS("n3ds", "3DS", "Nintendo 3DS", 0xFFEF4444, setOf("n3ds", "3ds", "citra", "azahar"), setOf("3ds", "cia", "cci", "cxi", "3dsx")),
    NDS("nds", "NDS", "Nintendo DS", 0xFFA78BFA, setOf("nds", "ds"), setOf("nds")),
    GBA("gba", "GBA", "Game Boy Advance", 0xFF6366F1, setOf("gba"), setOf("gba")),
    GBC("gbc", "GBC", "Game Boy Color", 0xFF14B8A6, setOf("gbc"), setOf("gbc")),
    GB("gb", "GB", "Game Boy", 0xFF84CC16, setOf("gb"), setOf("gb")),
    N64("n64", "N64", "Nintendo 64", 0xFFF59E0B, setOf("n64"), setOf("n64", "z64", "v64")),
    SNES("snes", "SNES", "Super Nintendo", 0xFFEC4899, setOf("snes", "sfc"), setOf("sfc", "smc")),
    NES("nes", "NES", "NES", 0xFFEF4444, setOf("nes", "famicom"), setOf("nes", "fds")),
    DREAMCAST("dreamcast", "DC", "Dreamcast", 0xFFF97316, setOf("dreamcast", "dc", "naomi"), setOf("cdi", "gdi")),
    MEGADRIVE("megadrive", "MD", "Mega Drive", 0xFF1D4ED8, setOf("megadrive", "genesis", "md"), setOf("md", "gen", "smd")),
    SATURN("saturn", "SAT", "Sega Saturn", 0xFF0EA5E9, setOf("saturn"), emptySet()),
    ARCADE("arcade", "ARC", "Arcade", 0xFFEAB308, setOf("arcade", "mame", "fbneo", "fba", "neogeo"), emptySet()),
    WINDOWS("windows", "PC", "PC / Winlator", 0xFFF59E0B, setOf("windows", "pc", "winlator", "dos"), setOf("exe")),
    PORTS("ports", "PORT", "Ports Nativos", 0xFF06B6D4, setOf("ports", "port", "androidgames"), emptySet());

    companion object {
        fun fromFolderName(name: String): Platform? {
            val n = name.lowercase().replace(" ", "").replace("_", "").replace("-", "")
            return entries.firstOrNull { n == it.folder || n in it.aliases }
        }

        fun fromExtension(ext: String): Platform? {
            val e = ext.lowercase()
            return entries.firstOrNull { e in it.exts }
        }

        /** Mira la ruta de un archivo: primero las carpetas (ROMs/psx/...), luego la extensión. */
        fun detect(path: String, ext: String): Platform? {
            val parts = path.lowercase().split('/')
            for (i in parts.indices.reversed()) {
                fromFolderName(parts[i])?.let { return it }
            }
            return fromExtension(ext)
        }

        /** Deduce la consola por el contenido de un comprimido. */
        fun fromArchiveEntries(archiveName: String, entries: List<String>): Platform? {
            fromFolderName(archiveName.substringBeforeLast('.'))?.let { return it }
            val exts = entries.map { it.substringAfterLast('.', "").lowercase() }
            val votes = exts.mapNotNull { fromExtension(it) }.groupingBy { it }.eachCount()
            votes.maxByOrNull { it.value }?.let { return it.key }
            val lower = archiveName.lowercase()
            val hints = listOf("psp" to PSP, "ps2" to PS2, "gamecube" to GC, "wii" to WII, "saturn" to SATURN, "dreamcast" to DREAMCAST)
            hints.firstOrNull { lower.contains(it.first) }?.let { return it.second }
            return when {
                exts.any { it == "cue" || it == "chd" } && exts.none { it == "iso" } -> PSX
                exts.any { it == "iso" } -> PS2
                else -> null
            }
        }
    }
}
