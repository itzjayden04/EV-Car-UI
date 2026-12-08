package com.example.evcarui

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

/** Shows information about the application, its features and its developer. */
class AboutActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_about)
        findViewById<View>(R.id.aboutMain).applySystemBarInsetsAsPadding()

        findViewById<TextView>(R.id.tvVersion).text =
            getString(R.string.about_version, readVersion())

        findViewById<TextView>(R.id.btnBack).setOnClickListener { finish() }
    }

    /** Reads the version from the installed app, e.g. "1.0 (1)", so it never goes stale. */
    private fun readVersion(): String = try {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0)
        }
        "${info.versionName} (${info.longVersionCode})"
    } catch (e: PackageManager.NameNotFoundException) {
        "—"
    }
}
