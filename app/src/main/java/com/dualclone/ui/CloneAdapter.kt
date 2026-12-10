package com.dualclone.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.dualclone.R
import com.dualclone.databinding.ItemCloneBinding
import com.dualclone.engine.CloneManager
import com.dualclone.model.CloneInfo

class CloneAdapter(
    private val cloneManager: CloneManager,
    private val onRemoveRecord: (CloneInfo) -> Unit
) : RecyclerView.Adapter<CloneAdapter.ViewHolder>() {

    private var clones: List<CloneInfo> = emptyList()
    private val storageTexts = HashMap<String, String>()

    fun submitList(newClones: List<CloneInfo>) {
        clones = newClones
        notifyDataSetChanged()
    }

    /** Updates the storage line of one row (loaded asynchronously by the fragment). */
    fun setStorageText(clonePackage: String, text: String) {
        storageTexts[clonePackage] = text
        val index = clones.indexOfFirst { it.clonePackage == clonePackage }
        if (index >= 0) notifyItemChanged(index)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemCloneBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(clones[position])
    }

    override fun getItemCount(): Int = clones.size

    inner class ViewHolder(private val binding: ItemCloneBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(clone: CloneInfo) {
            val context = binding.root.context
            val pm = context.packageManager
            val installed = cloneManager.isInstalled(clone.clonePackage)
            try {
                val appInfo = pm.getApplicationInfo(clone.clonePackage, 0)
                binding.cloneIcon.setImageDrawable(appInfo.loadIcon(pm))
            } catch (e: Exception) {
                binding.cloneIcon.setImageResource(R.drawable.ic_clone)
            }
            binding.cloneLabel.text = clone.label
            binding.clonePackage.text = clone.clonePackage
            binding.cloneStorage.text = storageTexts[clone.clonePackage]
                ?: context.getString(R.string.clone_storage_loading)
            binding.launchButton.isVisible = installed
            binding.uninstallButton.isVisible = installed
            binding.removeButton.isVisible = !installed
            binding.notInstalledText.isVisible = !installed
            binding.launchButton.setOnClickListener {
                if (!cloneManager.launchClone(clone.clonePackage)) {
                    binding.cloneStorage.text = context.getString(R.string.clone_no_launcher)
                }
            }
            binding.uninstallButton.setOnClickListener {
                cloneManager.uninstallClone(clone.clonePackage)
            }
            binding.removeButton.setOnClickListener { onRemoveRecord(clone) }
        }
    }
}
