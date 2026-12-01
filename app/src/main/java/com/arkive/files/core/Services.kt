package com.arkive.files.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.arkive.files.BuildConfig
import org.json.JSONObject
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

/** Preferencias guardadas en el dispositivo. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("arkive_prefs", Context.MODE_PRIVATE)

    var accentIndex: Int
        get() = sp.getInt("accent", 0)
        set(v) = sp.edit().putInt("accent", v).apply()
    var backgroundIndex: Int
        get() = sp.getInt("background", 0)
        set(v) = sp.edit().putInt("background", v).apply()
    var uiScaleIndex: Int
        get() = sp.getInt("ui_scale", 2)
        set(v) = sp.edit().putInt("ui_scale", v).apply()
    var showHidden: Boolean
        get() = sp.getBoolean("hidden", false)
        set(v) = sp.edit().putBoolean("hidden", v).apply()
    var keepScreenOn: Boolean
        get() = sp.getBoolean("screen_on", true)
        set(v) = sp.edit().putBoolean("screen_on", v).apply()
    var sortBy: SortBy
        get() = runCatching { SortBy.valueOf(sp.getString("sort", "NAME")!!) }.getOrDefault(SortBy.NAME)
        set(v) = sp.edit().putString("sort", v.name).apply()
    var ascending: Boolean
        get() = sp.getBoolean("asc", true)
        set(v) = sp.edit().putBoolean("asc", v).apply()
    var viewMode: ViewMode
        get() = runCatching { ViewMode.valueOf(sp.getString("view", "LIST")!!) }.getOrDefault(ViewMode.LIST)
        set(v) = sp.edit().putString("view", v.name).apply()
    var pinned: Set<String>
        get() = sp.getStringSet("pinned", emptySet()) ?: emptySet()
        set(v) = sp.edit().putStringSet("pinned", v).apply()
    var lastDualDir: String?
        get() = sp.getString("last_dual", null)
        set(v) = sp.edit().putString("last_dual", v).apply()
    var knownSdIds: Set<String>
        get() = sp.getStringSet("known_sd", emptySet()) ?: emptySet()
        set(v) = sp.edit().putStringSet("known_sd", v).apply()
}

/** Actualizaciones desde las Releases de GitHub. */
object Updater {
    fun currentVersion(): String = BuildConfig.VERSION_NAME

    private fun parse(v: String): List<Int> = Regex("\\d+").findAll(v).map { it.value.toInt() }.toList()

    private fun newer(a: String, b: String): Boolean {
        val x = parse(a); val y = parse(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val p = x.getOrElse(i) { 0 }; val q = y.getOrElse(i) { 0 }
            if (p != q) return p > q
        }
        return false
    }

    fun check(): UpdateInfo {
        val conn = URL("https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/latest").openConnection() as HttpURLConnection
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.connectTimeout = 10000; conn.readTimeout = 15000
        try {
            if (conn.responseCode != 200) throw IllegalStateException("GitHub respondió ${conn.responseCode}")
            val json = JSONObject(conn.inputStream.bufferedReader().readText())
            val tag = json.optString("tag_name").ifBlank { json.optString("name") }
            val assets = json.optJSONArray("assets")
            var url: String? = null
            if (assets != null) for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk", true)) { url = a.optString("browser_download_url"); break }
            }
            // La versión completa incluye el número de compilación: 3.0.0-b12
            val current = "${BuildConfig.VERSION_NAME}-b${BuildConfig.VERSION_CODE - 3000}"
            return UpdateInfo(current, tag, json.optString("body"), url, url != null && newer(tag, current))
        } finally {
            conn.disconnect()
        }
    }

    fun download(context: Context, url: String, onProgress: (Float) -> Unit): File {
        val out = File(context.cacheDir, "update.apk")
        var link = url
        var conn: HttpURLConnection
        var redirects = 0
        while (true) {
            conn = URL(link).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 15000; conn.readTimeout = 30000
            val code = conn.responseCode
            if (code in 300..399 && redirects < 5) {
                link = conn.getHeaderField("Location"); redirects++; conn.disconnect(); continue
            }
            if (code != 200) throw IllegalStateException("Error al descargar: $code")
            break
        }
        val total = conn.contentLengthLong
        conn.inputStream.use { input ->
            out.outputStream().use { output ->
                val buf = ByteArray(256 * 1024)
                var done = 0L
                while (true) {
                    val r = input.read(buf)
                    if (r < 0) break
                    output.write(buf, 0, r)
                    done += r
                    if (total > 0) onProgress(done.toFloat() / total)
                }
            }
        }
        conn.disconnect()
        return out
    }

    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", apk)
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/**
 * Reporte automático de errores. Cada cierre inesperado (y los errores graves de extracción) se guardan y
 * se envían solos a REPORT_URL. Si no hay dirección configurada, la app ofrece enviarlos como Issue de GitHub.
 */
object CrashReporter {
    private fun dir(context: Context) = File(context.filesDir, "reports").apply { mkdirs() }

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { save(app, "Cierre inesperado", e, fatal = true) }
            previous?.uncaughtException(t, e)
        }
        thread(name = "arkive-reports") { runCatching { sendPending(app) } }
    }

    fun reportNonFatal(context: Context, where: String, e: Throwable) {
        val app = context.applicationContext
        runCatching { save(app, where, e, fatal = false) }
        thread(name = "arkive-reports") { runCatching { sendPending(app) } }
    }

    private fun save(context: Context, where: String, e: Throwable, fatal: Boolean) {
        val sw = StringWriter()
        e.printStackTrace(PrintWriter(sw))
        val json = JSONObject().apply {
            put("app", "Arkive")
            put("version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            put("fecha", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
            put("tipo", if (fatal) "cierre" else "error")
            put("donde", where)
            put("dispositivo", "${Build.MANUFACTURER} ${Build.MODEL}")
            put("android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            put("mensaje", e.message ?: e.javaClass.name)
            put("traza", sw.toString().take(12000))
        }
        File(dir(context), "r_${System.currentTimeMillis()}.json").writeText(json.toString())
    }

    fun pending(context: Context): List<File> = dir(context).listFiles()?.filter { it.extension == "json" }?.sortedBy { it.name } ?: emptyList()

    private fun sendPending(context: Context) {
        val endpoint = BuildConfig.REPORT_URL
        if (endpoint.isBlank()) return
        for (f in pending(context)) {
            val ok = runCatching {
                val conn = URL(endpoint).openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.connectTimeout = 10000; conn.readTimeout = 15000
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(f.readBytes()) }
                val code = conn.responseCode
                conn.disconnect()
                code in 200..399
            }.getOrDefault(false)
            if (ok) f.delete()
        }
    }

    /** Abre un Issue de GitHub prellenado con el reporte (para cuando no hay servidor configurado). */
    fun issueIntent(report: File): Intent {
        val o = runCatching { JSONObject(report.readText()) }.getOrNull()
        val title = "Reporte automático: ${o?.optString("donde") ?: "error"} · ${o?.optString("version") ?: ""}"
        val body = buildString {
            appendLine("**Versión:** ${o?.optString("version")}")
            appendLine("**Dispositivo:** ${o?.optString("dispositivo")} · Android ${o?.optString("android")}")
            appendLine("**Fecha:** ${o?.optString("fecha")}")
            appendLine("**Mensaje:** ${o?.optString("mensaje")}")
            appendLine()
            appendLine("```")
            appendLine(o?.optString("traza")?.take(5000))
            appendLine("```")
        }
        val url = "https://github.com/${BuildConfig.GITHUB_REPO}/issues/new?labels=reporte&title=" +
            URLEncoder.encode(title, "UTF-8") + "&body=" + URLEncoder.encode(body, "UTF-8")
        return Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun discard(report: File) { report.delete() }
}
