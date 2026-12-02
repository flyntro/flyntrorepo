package com.flyntro.app

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** In-app update: downloads the new APK from GitHub Pages and hands it to Android's package installer.
 *  Android only accepts it when it is signed with the same key, and always asks the person to confirm. */
object Updater {
    class NeedPermission : Exception()

    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()
    fun openInstallPermission(ctx: Context) {
        try { ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))) } catch (e: Exception) { }
    }

    suspend fun download(ctx: Context, url: String, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val f = File(ctx.cacheDir, "update.apk")
        var u = url; var c: HttpURLConnection
        var hops = 0
        while (true) {   // follow redirects
            c = URL(u + (if (u.contains('?')) "&" else "?") + "t=" + System.currentTimeMillis()).openConnection() as HttpURLConnection
            c.connectTimeout = 15000; c.readTimeout = 30000; c.instanceFollowRedirects = true; c.useCaches = false
            val code = c.responseCode
            if (code in 300..399 && hops++ < 5) { u = c.getHeaderField("Location") ?: break; c.disconnect(); continue }
            if (code !in 200..299) throw Exception("Download failed ($code)")
            break
        }
        val total = c.contentLengthLong
        c.inputStream.use { inp -> f.outputStream().use { out ->
            val buf = ByteArray(64 * 1024); var done = 0L
            while (true) { val n = inp.read(buf); if (n < 0) break; out.write(buf, 0, n); done += n; if (total > 0) progress(done.toFloat() / total) }
        } }
        c.disconnect()
        if (f.length() < 100_000) throw Exception("Download failed")
        f
    }

    fun install(ctx: Context, apk: File) {
        val pi = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            s.openWrite("flyntro.apk", 0, apk.length()).use { out -> apk.inputStream().use { it.copyTo(out) }; s.fsync(out) }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pending = PendingIntent.getBroadcast(ctx, id, Intent(ctx, UpdateReceiver::class.java).setPackage(ctx.packageName), flags)
            s.commit(pending.intentSender)
        }
    }
}

/** Results from the package installer: show Android's "Update this app?" screen, or report an error. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION") val confirm = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) else intent.getParcelableExtra(Intent.EXTRA_INTENT)
                confirm?.let { it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); try { ctx.startActivity(it) } catch (e: Exception) { } }
            }
            PackageInstaller.STATUS_SUCCESS -> { }
            PackageInstaller.STATUS_FAILURE_ABORTED -> { }
            else -> Toast.makeText(ctx, "The update could not be installed. " + (intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: ""), Toast.LENGTH_LONG).show()
        }
    }
}
