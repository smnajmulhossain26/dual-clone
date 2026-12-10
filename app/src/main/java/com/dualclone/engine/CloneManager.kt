package com.dualclone.engine

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import com.dualclone.data.CloneRepository
import com.dualclone.model.CloneInfo
import com.dualclone.model.InstalledApp
import com.dualclone.util.getPackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID

/**
 * Orchestrates the whole cloning flow for one app:
 *
 *   check -> repackage (new package name) -> sign -> install -> record
 *
 * Each clone is installed as a real, separate app through the
 * PackageInstaller, so Android gives it its own private data directory and
 * its own cache. Nothing runs inside DualClone and nothing is virtualized.
 */
class CloneManager(private val context: Context) {

    private val repository = CloneRepository(context)

    sealed class Progress {
        data class Step(val message: String) : Progress()
        data class Done(val clone: CloneInfo) : Progress()
        data class Failed(val reason: String) : Progress()
    }

    suspend fun createClone(app: InstalledApp, onProgress: (Progress) -> Unit) {
        // Repackaging, signing and installing are blocking I/O; they run on
        // Dispatchers.IO. The caller posts progress updates to the UI thread.
        withContext(Dispatchers.IO) {
            try {
            onProgress(Progress.Step("Checking ${app.label}…"))
            val sourceApk = File(app.sourceDir)
            if (!sourceApk.exists() || !sourceApk.canRead()) {
                onProgress(
                    Progress.Failed(
                        "Cannot read the original APK file. System apps and some " +
                            "protected apps cannot be cloned."
                    )
                )
                return
            }
            if (app.splitSourceDirs.isNotEmpty()) {
                onProgress(
                    Progress.Failed(
                        "This app uses split APKs (App Bundle). Split APKs are not " +
                            "supported in this version — cloning it would produce a " +
                            "broken app, so DualClone refuses instead of making a bad clone."
                    )
                )
                return
            }

            val cloneNumber = nextCloneNumber(app.packageName)
            val workDir = File(context.cacheDir, "dualclone/${app.packageName}.clone$cloneNumber")
            onProgress(Progress.Step("Copying and patching the APK…"))
            val repackaged = ApkRepackager.repackage(
                sourceApk = sourceApk,
                oldPackage = app.packageName,
                originalLabel = app.label,
                cloneNumber = cloneNumber,
                workDir = workDir
            ) { step -> onProgress(Progress.Step(step)) }

            onProgress(Progress.Step("Signing the clone…"))
            val signedApk = File(workDir, "signed.apk")
            SigningHelper.signApk(context, repackaged.unsignedApk, signedApk)

            onProgress(
                Progress.Step(
                    "Installing ${app.label} Clone $cloneNumber… " +
                        "confirm the install prompt if Android shows one."
                )
            )
            val sessionId = Installer.installApk(context, signedApk)
            val deferred = InstallResultBus.awaitResult(sessionId)
            val status = withTimeoutOrNull(INSTALL_TIMEOUT_MS) { deferred.await() }
            if (status == null) {
                onProgress(
                    Progress.Failed(
                        "Install timed out after 10 minutes. Check whether the " +
                            "system install prompt is still waiting for you."
                    )
                )
                return
            }
            if (status != PackageInstaller.STATUS_SUCCESS) {
                val detail = when (status) {
                    PackageInstaller.STATUS_FAILURE_ABORTED -> "The install was cancelled."
                    PackageInstaller.STATUS_FAILURE_BLOCKED -> "The install was blocked by the system or a device policy."
                    PackageInstaller.STATUS_FAILURE_CONFLICT -> "A package with this name is already installed."
                    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "The clone is incompatible with this device."
                    PackageInstaller.STATUS_FAILURE_INVALID -> "The clone APK is invalid."
                    PackageInstaller.STATUS_FAILURE_STORAGE -> "Not enough storage space."
                    else -> "Install failed (status $status)."
                }
                onProgress(Progress.Failed("$detail The app may also refuse a re-signed copy."))
                return
            }

            val clone = CloneInfo(
                id = UUID.randomUUID().toString(),
                originalPackage = app.packageName,
                originalLabel = app.label,
                clonePackage = repackaged.newPackage,
                cloneNumber = cloneNumber,
                label = "${app.label} Clone $cloneNumber",
                labelChanged = repackaged.labelChanged,
                apkSizeBytes = signedApk.length(),
                createdAt = System.currentTimeMillis()
            )
            repository.addClone(clone)
            workDir.deleteRecursively()
            onProgress(Progress.Done(clone))
            } catch (e: Exception) {
                onProgress(Progress.Failed(e.message ?: "Unknown error (${e::class.java.simpleName})"))
            }
        }
    }

    fun listClones(): List<CloneInfo> = repository.getAllClones()

    fun clonesOf(packageName: String): List<CloneInfo> =
        repository.getAllClones().filter { it.originalPackage == packageName }

    fun removeCloneRecord(clone: CloneInfo) = repository.removeClone(clone.id)

    fun isInstalled(packageName: String): Boolean =
        context.packageManager.getPackageInfoCompat(packageName) != null

    fun launchClone(packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return true
    }

    fun uninstallClone(packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun nextCloneNumber(packageName: String): Int {
        val existing = repository.getAllClones()
            .filter { it.originalPackage == packageName }
            .map { it.cloneNumber }
            .toSet()
        var number = 1
        while (number <= MAX_CLONES_PER_APP) {
            val candidate = "$packageName.clone$number"
            if (number !in existing && !isInstalled(candidate)) return number
            number++
        }
        throw IllegalStateException("Maximum of $MAX_CLONES_PER_APP clones per app reached.")
    }

    companion object {
        private const val INSTALL_TIMEOUT_MS = 10 * 60 * 1000L
        private const val MAX_CLONES_PER_APP = 99
    }
}
