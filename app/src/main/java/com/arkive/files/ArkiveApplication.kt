package com.arkive.files

import android.app.Application
import com.arkive.files.core.CrashReporter

class ArkiveApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
    }
}
