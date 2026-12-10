package com.dualclone.engine

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import java.io.File

/**
 * Installs a signed clone APK through Android's PackageInstaller session API.
 * Installing this way makes the clone a real, separate installed app: it gets
 * its own launcher icon, its own private data directory and its own cache —
 * exactly like the original app had when it was first installed.
 *
 * The user must allow "Install unknown apps" for DualClone once (Android
 * shows the system install prompt and the user confirms the install).
 * The install result is delivered to [InstallStatusReceiver].
 */
object Installer {

    const val ACTION_INSTALL_STATUS = "com.dualclone.INSTALL_STATUS"

    /** Streams [apkFile] into a new install session and commits it. Returns the session id. */
    fun installApk(context: Context, apkFile: File): Int {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        val sessionId = installer.createSession(params)
        val session = installer.openSession(sessionId)
        try {
            session.openWrite("package", 0, -1).use { out ->
                apkFile.inputStream().use { input -> input.copyTo(out) }
                session.fsync(out)
            }
            val intent = Intent(context, InstallStatusReceiver::class.java).apply {
                action = ACTION_INSTALL_STATUS
                putExtra(PackageInstaller.EXTRA_SESSION_ID, sessionId)
            }
            // FLAG_MUTABLE is required: the system fills in the install
            // status extras (EXTRA_STATUS) when it sends this intent.
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                sessionId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            session.commit(pendingIntent.intentSender)
        } finally {
            session.close()
        }
        return sessionId
    }
}
