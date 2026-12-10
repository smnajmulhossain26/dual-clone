package com.dualclone.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.dualclone.databinding.FragmentClonesBinding
import com.dualclone.engine.CloneManager
import com.dualclone.util.StorageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Lists every clone DualClone created, with launch / uninstall / storage. */
class ClonesFragment : Fragment() {

    private var _binding: FragmentClonesBinding? = null
    private val binding get() = _binding!!

    private lateinit var cloneManager: CloneManager
    private lateinit var adapter: CloneAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentClonesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        cloneManager = CloneManager(requireContext())
        adapter = CloneAdapter(cloneManager) { clone ->
            cloneManager.removeCloneRecord(clone)
            refresh()
        }
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter
        binding.usageAccessButton.setOnClickListener {
            StorageUtils.openUsageAccessSettings(requireContext())
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun refresh() {
        val clones = cloneManager.listClones()
        adapter.submitList(clones)
        binding.emptyText.isVisible = clones.isEmpty()
        binding.usageBanner.isVisible = !StorageUtils.hasUsageAccess(requireContext())
        viewLifecycleOwner.lifecycleScope.launch {
            for (clone in clones) {
                if (!cloneManager.isInstalled(clone.clonePackage)) continue
                val stats = withContext(Dispatchers.IO) {
                    StorageUtils.getStorageStats(requireContext(), clone.clonePackage)
                }
                val text = if (stats != null) {
                    getString(
                        com.dualclone.R.string.clone_storage,
                        StorageUtils.formatBytes(stats.dataBytes),
                        StorageUtils.formatBytes(stats.cacheBytes)
                    )
                } else {
                    getString(com.dualclone.R.string.clone_storage_unavailable)
                }
                adapter.setStorageText(clone.clonePackage, text)
            }
        }
    }
}
