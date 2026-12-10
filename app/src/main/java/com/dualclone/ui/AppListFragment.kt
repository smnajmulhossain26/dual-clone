package com.dualclone.ui

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.dualclone.databinding.FragmentAppListBinding
import com.dualclone.engine.CloneManager
import com.dualclone.model.InstalledApp
import com.dualclone.util.getPackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lists the installed apps the user can clone. System apps are hidden;
 * updated system apps (for example Facebook, if it came pre-installed and
 * was updated) are shown.
 */
class AppListFragment : Fragment() {

    private var _binding: FragmentAppListBinding? = null
    private val binding get() = _binding!!

    private lateinit var cloneManager: CloneManager
    private lateinit var adapter: InstalledAppAdapter
    private val allApps = mutableListOf<InstalledApp>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAppListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        cloneManager = CloneManager(requireContext())
        adapter = InstalledAppAdapter(
            cloneCountProvider = { packageName -> cloneManager.clonesOf(packageName).size },
            onCloneClick = { app -> openDetail(app) }
        )
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter
        binding.searchBox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                adapter.filter(s?.toString().orEmpty(), allApps)
            }
        })
        loadApps()
    }

    override fun onResume() {
        super.onResume()
        // Clone counts may have changed while the detail screen was open.
        adapter.notifyDataSetChanged()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun loadApps() {
        binding.progressBar.isVisible = true
        viewLifecycleOwner.lifecycleScope.launch {
            val apps = withContext(Dispatchers.IO) { queryInstalledApps() }
            allApps.clear()
            allApps.addAll(apps)
            adapter.submitList(apps)
            binding.progressBar.isVisible = false
            binding.emptyText.isVisible = apps.isEmpty()
        }
    }

    private fun queryInstalledApps(): List<InstalledApp> {
        val pm = requireContext().packageManager
        val ownPackage = requireContext().packageName
        return pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .mapNotNull { info ->
                if (info.packageName == ownPackage) return@mapNotNull null
                val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val isUpdatedSystemApp =
                    (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                if (isSystem && !isUpdatedSystemApp) return@mapNotNull null
                val packageInfo = pm.getPackageInfoCompat(info.packageName)
                InstalledApp(
                    appInfo = info,
                    label = pm.getApplicationLabel(info).toString(),
                    packageName = info.packageName,
                    versionName = packageInfo?.versionName,
                    versionCode = packageInfo?.let { PackageInfoCompat.getLongVersionCode(it) } ?: 0,
                    isSystem = isSystem,
                    sourceDir = info.sourceDir,
                    splitSourceDirs = info.splitSourceDirs?.toList().orEmpty()
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    private fun openDetail(app: InstalledApp) {
        val intent = Intent(requireContext(), CloneDetailActivity::class.java).apply {
            putExtra(CloneDetailActivity.EXTRA_PACKAGE, app.packageName)
        }
        startActivity(intent)
    }
}
