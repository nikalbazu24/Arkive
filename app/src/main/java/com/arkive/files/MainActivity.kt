package com.arkive.files

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arkive.files.ui.ArkiveApp
import com.arkive.files.ui.ArkiveViewModel
import com.arkive.files.ui.theme.ArkiveTheme
import com.arkive.files.ui.theme.uiScaleFor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import java.io.File

class MainActivity : ComponentActivity() {
    private val vm: ArkiveViewModel by viewModels()
    private var lastBack = 0L

    private val legacyPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.onResume() }
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by vm.state.collectAsStateWithLifecycle()
            val base = LocalDensity.current
            val smallest = LocalConfiguration.current.smallestScreenWidthDp
            val scale = uiScaleFor(state.uiScaleIndex, smallest)
            CompositionLocalProvider(LocalDensity provides Density(base.density * scale, base.fontScale)) {
                ArkiveTheme(state.accentIndex, state.backgroundIndex) {
                    ArkiveApp(vm, state, ::requestStoragePermission)
                }
            }
            val keepOn = state.keepScreenOn && state.extractionTask != null
            if (keepOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (vm.handleBack()) return
                val now = System.currentTimeMillis()
                if (now - lastBack < 2000) finish()
                else {
                    lastBack = now
                    Toast.makeText(this@MainActivity, "Presiona atrás otra vez para salir", Toast.LENGTH_SHORT).show()
                }
            }
        })
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= 30) {
            val i = runCatching {
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
            }.getOrNull()
            runCatching { startActivity(i) }.onFailure {
                runCatching { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
            }
        } else {
            legacyPermission.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE))
        }
    }

    /** Abre comprimidos o carpetas que llegan desde otras apps. */
    private fun handleIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        val file = when (uri.scheme) {
            "file" -> uri.path?.let(::File)
            "content" -> resolveContentFile(uri)
            else -> null
        } ?: return
        if (file.isDirectory) vm.openDirectory(file) else vm.openIncoming(file)
    }

    private fun resolveContentFile(uri: Uri): File? {
        // Intenta obtener la ruta real (externalstorage / downloads); si no, copia a caché.
        uri.path?.let { p ->
            val idx = p.indexOf("/storage/")
            if (idx >= 0) File(p.substring(idx)).takeIf { it.exists() }?.let { return it }
            if (p.contains("primary:")) File(com.arkive.files.core.Storage.internalRoot, p.substringAfter("primary:")).takeIf { it.exists() }?.let { return it }
        }
        return runCatching {
            var name = "archivo"
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0) ?: name
            }
            val out = File(cacheDir, "recibidos").apply { mkdirs() }.let { File(it, name) }
            contentResolver.openInputStream(uri)?.use { input -> out.outputStream().use { input.copyTo(it) } }
            out
        }.getOrNull()
    }
}
