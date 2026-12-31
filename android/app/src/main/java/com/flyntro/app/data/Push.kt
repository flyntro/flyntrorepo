package com.flyntro.app.data

import com.flyntro.app.ui.cut
import com.flyntro.app.T
import com.flyntro.app.msgText

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.flyntro.app.MainActivity
import com.flyntro.app.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

/** Notifications while Flyntro is closed (owner, 2026-12-11; same as the web app).
 *  The photos Worker sends them through Firebase Cloud Messaging (data only, so this app decides what to show).
 *  On by default: "Name sent you a message". The message text only when the sender and I both turned on "Show message text" (the Worker decides). */
object Push {
    const val CHANNEL = "messages"
    const val EXTRA_CHAT = "flyntro_chat"
    /** true while Flyntro is on the screen (MainActivity onResume / onPause): then the in-app alert is used instead */
    @Volatile var foreground = false
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private fun sp(ctx: Context) = ctx.getSharedPreferences("flyntro", Context.MODE_PRIVATE)
    fun on(ctx: Context) = !sp(ctx).getBoolean("nopush", false)
    fun showText(ctx: Context) = sp(ctx).getBoolean("pushtext", false)
    fun allowed(ctx: Context) = NotificationManagerCompat.from(ctx).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    /** tells the Worker that this phone gets my notifications (or none any more) and my "Show message text" choice; once a day unless something changed */
    suspend fun sync(ctx: Context, force: Boolean = false) = lock.withLock {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return@withLock
        try {
            val token = FirebaseMessaging.getInstance().token.await()
            val pv = showText(ctx); val wanted = on(ctx)
            val sig = "$uid|$token|$pv|$wanted|" + java.time.LocalDate.now()
            if (!force && sp(ctx).getString("pushreg", "") == sig) return@withLock
            val o = JSONObject().put("pv", pv).put("kind", "a").put("token", token); if (!wanted) o.put("off", true)
            if (Photos.push(o.toString())) sp(ctx).edit().putString("pushreg", sig).apply()
        } catch (e: Exception) { android.util.Log.w("flyntro", "push sync", e) }
    }
    /** log out: this phone stops getting the notifications of this account */
    suspend fun off(ctx: Context) = lock.withLock {
        sp(ctx).edit().remove("pushreg").apply()
        try {
            val token = FirebaseMessaging.getInstance().token.await()
            Photos.push(JSONObject().put("kind", "a").put("token", token).put("off", true).toString())
            FirebaseMessaging.getInstance().deleteToken().await()   // (a new token next time: nothing old can reach this phone)
        } catch (e: Exception) { }
        NotificationManagerCompat.from(ctx).cancelAll()
    }
    fun tokenChanged(ctx: Context) { io.launch { sync(ctx, true) } }

    fun channel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(   // (made again when it exists: that only updates its name, to the language chosen now)
            NotificationChannel(CHANNEL, T("Messages"), NotificationManager.IMPORTANCE_HIGH).apply { description = T("New messages while Flyntro is closed") })
    }
    /** is this person on one of my lists ("muted", "blocked") that this phone keeps (data/Store.kt) */
    private fun listed(ctx: Context, me: String, uid: String, list: String): Boolean = try {
        JSONObject(sp(ctx).getString("worldfly_v05_$me", null) ?: "{}").optJSONArray(list)?.let { a -> (0 until a.length()).any { a.optString(it) == "u_$uid" } } ?: false
    } catch (e: Exception) { false }
    /** a message came in while the app is closed: one notification per chat (a newer one replaces it) */
    fun show(ctx: Context, from: String, name: String, text: String) {
        if (foreground || !on(ctx) || !allowed(ctx)) return
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        if (listed(ctx, uid, from, "muted") || listed(ctx, uid, from, "blocked")) return   // muted chats (chat menu > Mute alerts) and blocked people stay quiet
        channel(ctx)
        val n = name.take(40).ifBlank { T("Someone") }; val t = msgText(text.cut(200))
        val open = Intent(ctx, MainActivity::class.java).putExtra(EXTRA_CHAT, from).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(ctx, from.hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_stat_flyntro).setColor(0xFF28D3FF.toInt())
            .setContentTitle(if (t.isNotEmpty()) n else "Flyntro").setContentText(if (t.isNotEmpty()) t else T("{name} sent you a message", "name" to n))
            .setStyle(if (t.isNotEmpty()) NotificationCompat.BigTextStyle().bigText(t) else null)
            .setAutoCancel(true).setContentIntent(pi).setCategory(NotificationCompat.CATEGORY_MESSAGE).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_stat_flyntro).setContentTitle("Flyntro").setContentText(T("New message")).build())
        try { NotificationManagerCompat.from(ctx).notify("c-$from", 1, b.build()) } catch (e: SecurityException) { }
    }
    /** ✓✓ delivered (owner, 2026-12-15): the message reached this phone while Flyntro was closed: dl.<me> = the id of their newest message (a person I blocked is told nothing) */
    fun delivered(ctx: Context, from: String) {
        val me = FirebaseAuth.getInstance().currentUser?.uid ?: return
        if (listed(ctx, me, from, "blocked")) return
        io.launch {
            try {
                val ref = com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("chats").document(listOf(me, from).sorted().joinToString("_"))
                val d = ref.get(com.google.firebase.firestore.Source.SERVER).await()
                val last = d.getString("lastId") ?: return@launch
                if (d.getString("lastFrom") != from || (d.get("dl") as? Map<*, *>)?.get(me) == last) return@launch
                ref.update("dl.$me", last).await()
            } catch (e: Exception) { }
        }
    }
    fun clear(ctx: Context, from: String) { try { NotificationManagerCompat.from(ctx).cancel("c-$from", 1) } catch (e: Exception) { } }
}

class PushService : FirebaseMessagingService() {
    override fun onNewToken(token: String) { Push.tokenChanged(applicationContext) }
    override fun onMessageReceived(msg: RemoteMessage) {
        val d = msg.data; if (d["t"] != "m") return
        val from = d["f"]?.takeIf { it.isNotEmpty() && it.length <= 128 } ?: return
        Push.show(applicationContext, from, d["n"] ?: "", d["x"] ?: "")
        Push.delivered(applicationContext, from)
    }
}
