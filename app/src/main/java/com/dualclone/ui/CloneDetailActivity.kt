package com.dualclone.ui

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.MenuItem
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.dualclone.R
import com.dualclone.databinding.ActivityCloneDetailBinding
import com.dualclone.engine.CloneManager
import com.dualclone.model.InstalledApp
import com.dualclone.util.StorageUtils
import com.dualclone.util.getPackageInfoCompat
import kotlinx.coroutines.launch
import java.io.File

/**
 * Detail screen for one app: its info, its existing clones, and the
 * "Create Clone" button that runs the whole repackaging flow.
 */
class CloneDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCloneDetailBinding
    private lateinit var cloneManager: CloneManager
    private lateinit var adapter: CloneAdapter
    private var app: InstalledApp? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCloneDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        cloneManager = CloneManager(this)
        adapter = CloneAdapter(cloneManager) { clone ->
            cloneManager.removeCloneRecord(clone)
            refreshClones()
        }
        binding.clonesRecyclerView.layoutManager = LinearLayoutManager(this)
        binding.clonesRecyclerView.adapter = adapter
        binding.clonesRecyclerView.isNestedScrollingEnabled = false

        val packageName = intent.getStringExtra(EXTRA_PACKAGE) ?: run {
            finish()
            return
        }
        loadApp(packageName)
        binding.createCloneButton.setOnClickListener { startCloning() }
        binding.openInstallSettingsButton.setOnClickListener { openInstallSettings() }
    }

    override fun onResume() {
        super.onResume()
        refreshClones()
        updateInstallBanner()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun loadApp(packageName: String) {
        val pm = packageManager
        val info = try {
            pm.getApplicationInfo(packageName, 0)
        } catch (e: PackageManager.NameNotFoundException) {
            finish()
            return
        }
        val packageInfo = pm.getPackageInfoCompat(packageName)
        val label = pm.getApplicationLabel(info).toString()
        app = InstalledApp(
            appInfo = info,
            label = label,
            packageName = packageName,
            versionName = packageInfo?.versionName,
            versionCode = packageInfo?.let { PackageInfoCompat.getLongVersionCode(it) } ?: 0,
            isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
            sourceDir = info.sourceDir,
            splitSourceDirs = info.splitSourceDirs?.toList().orEmpty()
        )
        val current = app!!
        binding.appIcon.setImageDrawable(info.loadIcon(pm))
        binding.appLabel.text = current.label
        binding.appPackage.text = current.packageName
        binding.appVersion.text = getString(
            R.string.detail_version,
            current.versionName ?: "?",
            StorageUtils.formatBytes(File(current.sourceDir).length())
        )
        binding.splitWarning.isVisible = current.splitSourceDirs.isNotEmpty()
        title = current.label
        refreshClones()
        updateInstallBanner()
    }

    private fun updateInstallBanner() {
        binding.installPermissionBanner.isVisible = !packageManager.canRequestPackageInstalls()
    }

    private fun openInstallSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:$packageName")
        )
        startActivity(intent)
    }

    private fun refreshClones() {
        val packageName = app?.packageName ?: return
        val clones = cloneManager.clonesOf(packageName)
        adapter.submitList(clones)
        binding.clonesTitle.isVisible = clones.isNotEmpty()
        binding.noClonesText.isVisible = clones.isEmpty()
    }

    private fun startCloning() {
        val current = app ?: return
        if (!packageManager.canRequestPackageInstalls()) {
            Toast.makeText(
                this,
                R.string.install_permission_needed,
                Toast.LENGTH_LONG
            ).show()
            openInstallSettings()
            return
        }
        val dialogView = layoutInflater.inflate(R.layout.dialog_clone_progress, null)
        val statusText = dialogView.findViewById<TextView>(R.id.progressStatus)
        val dialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.cloning_title, current.label))
            .setView(dialogView)
            .setCancelable(false)
            .create()
        dialog.show()
        lifecycleScope.launch {
            cloneManager.createClone(current) { progress ->
                runOnUiThread {
                    when (progress) {
                        is CloneManager.Progress.Step -> {
                            statusText.text = progress.message
                        }
                        is CloneManager.Progress.Done -> {
                            dialog.dismiss()
                            Toast.makeText(
                                this@CloneDetailActivity,
                                getString(R.string.clone_done, progress.clone.label),
                                Toast.LENGTH_LONG
                            ).show()
                            refreshClones()
                        }
                        is CloneManager.Progress.Failed -> {
                            dialog.dismiss()
                            AlertDialog.Builder(this@CloneDetailActivity)
                                .setTitle(R.string.clone_failed)
                                .setMessage(progress.reason)
                                .setPositiveButton(android.R.string.ok, null)
                                .show()
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_PACKAGE = "package_name"
    }
}
