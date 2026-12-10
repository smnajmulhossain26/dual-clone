package com.dualclone.ui

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.dualclone.R
import com.dualclone.databinding.ItemInstalledAppBinding
import com.dualclone.engine.CloneManager
import com.dualclone.model.InstalledApp
import com.dualclone.util.getPackageInfoCompat
import java.io.File

class InstalledAppAdapter(
    private val cloneCountProvider: (String) -> Int,
    private val onCloneClick: (InstalledApp) -> Unit
) : RecyclerView.Adapter<InstalledAppAdapter.ViewHolder>() {

    private var apps: List<InstalledApp> = emptyList()

    fun submitList(newApps: List<InstalledApp>) {
        apps = newApps
        notifyDataSetChanged()
    }

    fun filter(query: String, source: List<InstalledApp>) {
        val q = query.trim().lowercase()
        apps = if (q.isEmpty()) {
            source
        } else {
            source.filter {
                it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemInstalledAppBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(apps[position])
    }

    override fun getItemCount(): Int = apps.size

    inner class ViewHolder(private val binding: ItemInstalledAppBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(app: InstalledApp) {
            val context = binding.root.context
            val pm = context.packageManager
            binding.appIcon.setImageDrawable(app.appInfo.loadIcon(pm))
            binding.appLabel.text = app.label
            binding.appPackage.text = app.packageName
            val clones = cloneCountProvider(app.packageName)
            val version = app.versionName?.let { context.getString(R.string.version_format, it) } ?: ""
            val cloneText = if (clones > 0) {
                context.resources.getQuantityString(R.plurals.clone_count, clones, clones)
            } else {
                context.getString(R.string.no_clones)
            }
            binding.appMeta.text = listOf(version, cloneText)
                .filter { it.isNotEmpty() }
                .joinToString("  •  ")
            binding.cloneButton.setOnClickListener { onCloneClick(app) }
            binding.root.setOnClickListener { onCloneClick(app) }
        }
    }
}
