package com.flyntro.app.data

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability

/** Update from Google Play right inside the app (owner, 2026-12-17): when the app opens or comes back and Play has a newer
 *  version, Play's own full-screen update window opens at once (IMMEDIATE: download, install, the app restarts by itself).
 *  An update that was started and left half way is resumed. "Not now" is respected for 6 hours, then it asks again.
 *  Not while the person is in the middle of something (inUse: a chat, a form, a flight …): the full-screen window covered the message being written (2026-12-31).
 *  Works only for installs from Google Play (Play decides when a new version is "available"; it can take a few hours after a release). */
class Updates(private val act: ComponentActivity, private val inUse: () -> Boolean) {
    // (lazy: made as a field of the activity, before it has a context)
    private val mgr: AppUpdateManager? by lazy { try { AppUpdateManagerFactory.create(act) } catch (e: Exception) { null } }
    private val prefs by lazy { act.getSharedPreferences("flyntro", Context.MODE_PRIVATE) }
    private var busy = false
    private val launcher: ActivityResultLauncher<IntentSenderRequest> =
        act.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
            busy = false
            if (r.resultCode != android.app.Activity.RESULT_OK) prefs.edit().putLong(SNOOZE, System.currentTimeMillis()).apply()   // "Not now" / closed
        }

    /** called from onResume (also covers the start of the app) */
    fun check() {
        val m = mgr ?: return; if (busy) return
        m.appUpdateInfo.addOnSuccessListener { info ->
            val resume = info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
            val fresh = info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
                && System.currentTimeMillis() - prefs.getLong(SNOOZE, 0L) > SNOOZE_MS
            if (!(resume || fresh && !inUse()) || busy) return@addOnSuccessListener
            try { busy = m.startUpdateFlowForResult(info, launcher, AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build()) } catch (e: Exception) { busy = false }
        }
    }

    companion object { private const val SNOOZE = "upd_snooze"; private const val SNOOZE_MS = 6 * 3600_000L }
}
