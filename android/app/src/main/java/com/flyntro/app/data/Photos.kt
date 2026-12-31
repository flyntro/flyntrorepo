package com.flyntro.app.data

import com.flyntro.app.T
import com.flyntro.app.TK

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** Profile photos (up to 4 per person) on https://photos.flyntro.com (Cloudflare Worker + D1, see photos-worker/ in the repo).
 *  Every request carries the Firebase ID token: only signed-in Flyntro users with a confirmed email can see or upload photos. */
object Photos {
    const val BASE = "https://photos.flyntro.com/v1"
    const val SLOTS = 4

    fun url(uid: String, slot: Int, ver: Long) = "$BASE/p/${Uri.encode(uid)}/$slot?v=$ver"
    /** the versions of a person's photos, 0 = empty slot */
    fun picsOf(v: Any?): List<Long> { val a = v as? List<*> ?: emptyList<Any?>(); return List(SLOTS) { i -> (a.getOrNull(i) as? Number)?.toLong()?.takeIf { it > 0 } ?: 0L } }
    /** the first photo (slot, version), or null */
    fun main(pics: List<Long>): Pair<Int, Long>? { pics.forEachIndexed { i, v -> if (v > 0) return i to v }; return null }

    /** The photos server reads "email confirmed" from the ID token; a token made before the link was opened still says false,
     *  so when it does, look again (at most every 30 s) and take a fresh token once the email is confirmed (owner, 2026-12-17). */
    @Volatile private var reloadAt = 0L
    suspend fun token(): String? = try {
        val u = FirebaseAuth.getInstance().currentUser
        if (u == null) null else {
            var r = u.getIdToken(false).await()
            if (r.claims["email_verified"] != true) {
                if (u.isEmailVerified) r = u.getIdToken(true).await()
                else if (System.currentTimeMillis() - reloadAt > 30_000) {
                    reloadAt = System.currentTimeMillis()
                    try { u.reload().await(); val v = FirebaseAuth.getInstance().currentUser; if (v != null && v.isEmailVerified) r = v.getIdToken(true).await() } catch (e: Exception) { }
                }
            }
            if (r.claims["email_verified"] != true) appCheck()   // (first hour: the server reads grace/{uid} for every photo, so the photo requests need warmCheck)
            r.token?.also { warm = Triple(u.uid, it, android.os.SystemClock.elapsedRealtime()) }
        }
    } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
    // Firebase only hands out tokens that are good for at least 5 more minutes, so the one of a moment ago can be used at once
    @Volatile private var warm: Triple<String, String, Long>? = null
    fun warmToken(): String? = try { warm?.takeIf { it.first == FirebaseAuth.getInstance().currentUser?.uid && android.os.SystemClock.elapsedRealtime() - it.third < 270_000L }?.second } catch (e: Exception) { null }

    /** a picked photo, made smaller on the phone: longest side 1080 px, WebP (JPEG before Android 11 too), under 380 KB */
    suspend fun shrink(ctx: Context, uri: Uri): Pair<ByteArray, String> = withContext(Dispatchers.Default) {
        val bmp: Bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
                val m = maxOf(info.size.width, info.size.height); if (m > 2160) { val k = 2160.0 / m; d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1)) }
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
            var s = 1; while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= 1080) s *= 2
            val b0 = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) } ?: throw Exception("bad image")
            // Android 8: BitmapFactory ignores the camera's "turned" flag (ImageDecoder on Android 9+ applies it), so a phone photo would arrive lying on its side
            val deg = try { ctx.contentResolver.openInputStream(uri)?.use { when (android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f } } ?: 0f } catch (e: Exception) { 0f }
            if (deg == 0f) b0 else Bitmap.createBitmap(b0, 0, 0, b0.width, b0.height, android.graphics.Matrix().apply { postRotate(deg) }, true)
        }
        for ((side, q) in listOf(1080 to 80, 1080 to 70, 900 to 68, 720 to 65)) {
            val k = minOf(1.0, side.toDouble() / maxOf(bmp.width, bmp.height))
            val b = if (k < 1.0) Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt().coerceAtLeast(1), (bmp.height * k).toInt().coerceAtLeast(1), true) else bmp
            val out = ByteArrayOutputStream()
            val type = if (Build.VERSION.SDK_INT >= 30) { b.compress(Bitmap.CompressFormat.WEBP_LOSSY, q, out); "image/webp" } else { b.compress(Bitmap.CompressFormat.JPEG, q + 5, out); "image/jpeg" }
            if (out.size() <= 380 * 1024) return@withContext out.toByteArray() to type
        }
        throw Exception("too big")
    }

    private suspend fun call(method: String, path: String, body: ByteArray? = null, type: String? = null): Pair<Int, String> = withContext(Dispatchers.IO) {
        val t = token() ?: throw Exception("signed out")
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        c.requestMethod = method; c.connectTimeout = 10000; c.readTimeout = 20000
        c.setRequestProperty("Authorization", "Bearer $t")
        appCheck()?.let { c.setRequestProperty(AC, it) }   // the photo server passes it on to the database (needed once App Check is enforced)
        if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", type ?: "application/octet-stream"); c.setFixedLengthStreamingMode(body.size); c.outputStream.use { it.write(body) } }
        try { val code = c.responseCode; code to ((if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: "") } finally { c.disconnect() }
    }
    /** account emails (owner, 2026-12-16): the Worker sends our designed email in the app language through Resend (k = "reset" | "verify").
     *  Returns the HTTP status, or -1 without an answer; the caller lets Firebase send its own email when it is not 2xx/429. */
    suspend fun mail(k: String, email: String?, lang: String): Int = withContext(Dispatchers.IO) {
        try {
            val body = org.json.JSONObject().put("k", k).put("lang", lang).apply { if (email != null) put("email", email) }.toString().toByteArray()
            val c = URL("$BASE/mail").openConnection() as HttpURLConnection
            c.requestMethod = "POST"; c.connectTimeout = 8000; c.readTimeout = 12000
            if (k == "verify") c.setRequestProperty("Authorization", "Bearer " + (token() ?: return@withContext -1))
            c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.setFixedLengthStreamingMode(body.size); c.outputStream.use { it.write(body) }
            try { c.responseCode } finally { c.disconnect() }
        } catch (e: Exception) { -1 }
    }
    /** the photo server's own messages (English, photos-worker/worker.js): shown with T(message) in the app language */
    val SERVER_MSGS = setOf(TK("Photo is too big"), TK("Your account is closed"), TK("Only JPEG or WebP photos"), TK("sign in to Flyntro to see photos"),
        TK("Your selfie is already waiting for review"), TK("Your new photos are in review"), TK("You can only send photos in your chats"),
        TK("Too many tries today. Try again tomorrow."), TK("Too many photos today. Try again tomorrow."), TK("Too many photo uploads today. Try again tomorrow."),
        TK("This photo was already opened or has expired"), TK("This photo has expired"), TK("The 15 minutes for this pose are over. Ask for a new pose."),
        TK("Confirm your email first"), TK("Ask for a pose first"), TK("Add a profile photo first"))
    /** a server message in the app language; null when it is not one of them */
    fun serverMsg(m: String?): String? = m?.takeIf { it in SERVER_MSGS }?.let { T(it) }
    /** upload my photo into a slot; returns its version */
    suspend fun upload(slot: Int, bytes: ByteArray, type: String): Long {
        val (code, txt) = call("PUT", "/p/$slot", bytes, type)
        val j = try { JSONObject(txt) } catch (e: Exception) { JSONObject() }
        if (code !in 200..299) throw Exception(j.optString("error", "upload failed"))
        return j.getLong("ver")
    }
    /** new order of my photos: order[new slot] = old slot; returns the new list of versions */
    suspend fun order(order: List<Int>): List<Long> {
        val (code, txt) = call("POST", "/p/order", JSONObject().put("order", org.json.JSONArray(order)).toString().toByteArray(), "application/json")
        val j = try { JSONObject(txt) } catch (e: Exception) { JSONObject() }
        if (code !in 200..299) throw Exception(j.optString("error", "move failed"))
        val a = j.getJSONArray("pics"); return List(SLOTS) { i -> a.optLong(i, 0L).coerceAtLeast(0L) }
    }
    suspend fun delete(slot: Int) { val (code, _) = call("DELETE", "/p/$slot"); if (code !in 200..299) throw Exception("delete failed") }
    /** notifications: register / remove this phone, my "Show message text" choice (photos Worker /v1/push) */
    suspend fun push(json: String): Boolean = try { call("PUT", "/push", json.toByteArray(), "application/json").first in 200..299 } catch (e: Exception) { false }
    /** I sent message `id` to `to`: the Worker checks it in our chat and notifies their devices */
    suspend fun notify(to: String, id: String) { try { call("POST", "/n/" + Uri.encode(to), org.json.JSONObject().put("id", id).toString().toByteArray(), "application/json") } catch (e: Exception) { } }
    /** Delete account: my photos, chat photos, selfie and notification devices on the photos server. Throws when the server did not do it (tried 3 times),
     *  so the account is not deleted with its photos left behind (2026-12-22). Everybody with a sign-in may do it, also without a confirmed email (2026-12-31:
     *  before, 401 / 403 counted as done and the photos of such an account stayed on the server). */
    suspend fun deleteAll() {
        var why = "no answer"
        for (k in 0 until 3) {
            if (k > 0) delay(1200L * k)
            try { val code = call("DELETE", "/me").first; if (code in 200..299) return; why = "photos $code" }
            catch (e: CancellationException) { throw e } catch (e: Exception) { why = e.message ?: why }
        }
        throw java.io.IOException(why)
    }
    // ---------- administrator only (the server checks the uid): see, hide, show or delete the photos of one person ----------
    class AdminPic(val slot: Int, val ver: Long, val hidden: Boolean)
    /** a photo even when it is hidden (administrator only) */
    fun adminUrl(uid: String, slot: Int, ver: Long) = "$BASE/p/${Uri.encode(uid)}/$slot?all=1&v=$ver"
    suspend fun adminList(uid: String): List<AdminPic> = try { adminPics(uid) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
    /** the same, but an error when there is no (good) answer */
    suspend fun adminPics(uid: String): List<AdminPic> {
        val (code, txt) = call("GET", "/admin/${Uri.encode(uid)}")
        if (code !in 200..299) throw Exception("photos $code")
        return JSONObject(txt).optJSONArray("photos")?.let { a -> List(a.length()) { i -> a.getJSONObject(i).let { AdminPic(it.optInt("slot"), it.optLong("ver"), it.optInt("hidden") == 1) } } } ?: emptyList()
    }
    /** the email of an account and whether it is confirmed; "" = no such account */
    suspend fun adminMail(uid: String): Pair<String, Boolean> {
        val (code, txt) = call("GET", "/admin/${Uri.encode(uid)}/mail")
        if (code !in 200..299) throw Exception(code.toString())
        return JSONObject(txt).let { it.optString("email") to it.optBoolean("ok") }
    }
    /** what = hide | show | delete */
    suspend fun admin(uid: String, what: String) {
        val (code, _) = if (what == "delete") call("DELETE", "/admin/${Uri.encode(uid)}") else call("PUT", "/admin/${Uri.encode(uid)}/$what")
        if (code !in 200..299) throw Exception("photos $code")
    }
    // ---------- the blue tick: one of 20 poses at random, a selfie doing it, reviewed by the administrator (then deleted) ----------
    class Verif(val status: String, val pose: Int, val left: Long, val why: String, val err: String = "")
    private fun verifOf(txt: String, err: String = "") = try { JSONObject(txt).let { Verif(it.optString("status", "none"), it.optInt("pose"), it.optLong("left"), it.optString("why"), err) } } catch (e: Exception) { Verif("none", 0, 0, "", err) }
    /** GET my status, POST a new pose, PUT the selfie, DELETE (cancel) */
    suspend fun verif(method: String, bytes: ByteArray? = null, type: String? = null): Verif {
        val (code, txt) = try { call(method, "/v", bytes, type) } catch (e: Exception) { return Verif("err", 0, 0, "", T("No connection. Try again.")) }
        if (code in 200..299) return verifOf(txt)
        val j = try { JSONObject(txt) } catch (e: Exception) { JSONObject() }
        val er = serverMsg(j.optString("error")) ?: T("Something went wrong. Try again.")
        return if (j.has("status")) verifOf(txt, er) else Verif("err", 0, 0, "", er)
    }
    class VReq(val uid: String, val pose: Int, val at: Long, val status: String = "pending")   // status 're' = a verified person changed their photos
    suspend fun vadmList(): List<VReq>? = try {
        val (code, txt) = call("GET", "/vadm")
        if (code !in 200..299) null else JSONObject(txt).optJSONArray("list")?.let { a -> List(a.length()) { i -> a.getJSONObject(i).let { VReq(it.optString("uid"), it.optInt("pose"), it.optLong("at"), it.optString("status", "pending")) } } } ?: emptyList()
    } catch (e: Exception) { null }
    /** A picture from the server, opened with at most about 2048 px: a small file can say in its header that it is 16000 px wide, and opening that took all the
     *  memory and closed the app (2026-12-31). null = not a picture */
    fun decode(b: ByteArray): Bitmap? = try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(b, 0, b.size, o)
        var s = 1; while (maxOf(o.outWidth, o.outHeight) / s > 2048) s *= 2
        if (o.outWidth <= 0 || o.outHeight <= 0) null else BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = s })
    } catch (e: OutOfMemoryError) { null }
    /** one profile photo as a bitmap (kept in memory; used when the account asking is about to be deleted) */
    suspend fun bitmap(uid: String, slot: Int, ver: Long): Bitmap? = withContext(Dispatchers.IO) {
        val t = token() ?: return@withContext null
        val c = URL(url(uid, slot, ver)).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 10000; c.setRequestProperty("Authorization", "Bearer $t"); appCheck()?.let { c.setRequestProperty(AC, it) }
        try { if (c.responseCode != 200) null else decode(c.inputStream.use { it.readBytes() }) } catch (e: Exception) { null } finally { c.disconnect() }
    }
    suspend fun vadmSelfie(uid: String): Bitmap? = withContext(Dispatchers.IO) {
        val t = token() ?: return@withContext null
        val c = URL("$BASE/vadm/${Uri.encode(uid)}").openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 20000; c.setRequestProperty("Authorization", "Bearer $t"); appCheck()?.let { c.setRequestProperty(AC, it) }
        try { if (c.responseCode != 200) null else decode(c.inputStream.use { it.readBytes() }) } catch (e: Exception) { null } finally { c.disconnect() }
    }
    /** ok | no (with the reason they see); the selfie is deleted on the server */
    suspend fun vadmDecide(uid: String, ok: Boolean, why: String) {
        val (code, _) = call("PUT", "/vadm/${Uri.encode(uid)}/" + (if (ok) "ok" else "no"), JSONObject().put("why", why).toString().toByteArray(), "application/json")
        if (code !in 200..299) throw Exception("photos $code")
    }
    const val AC = "X-Firebase-AppCheck"
    @Volatile private var acLast: Pair<String, Long>? = null; @Volatile private var acSkip = 0L
    /** the proof that this is the real app; the server passes it on to the database. At most 4 s; when there is none, not asked again for a minute */
    private suspend fun appCheck(): String? {
        if (android.os.SystemClock.elapsedRealtime() < acSkip) return null
        val a = try { withTimeoutOrNull(4000) { com.google.firebase.appcheck.FirebaseAppCheck.getInstance().getAppCheckToken(false).await() } } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
        if (a == null || a.token.isEmpty()) { acSkip = android.os.SystemClock.elapsedRealtime() + 60_000; return null }
        acLast = a.token to a.expireTimeMillis; return a.token
    }
    /** the one of a moment ago, for the image loader */
    fun warmCheck(): String? = acLast?.takeIf { it.second > System.currentTimeMillis() + 60_000 }?.first

    /* ----- chat photos: view once, shown for a few seconds, then gone from the server. Unlock after 5 messages from each person. ----- */
    const val SNAP_NEED = 5
    val SNAP_SECS = listOf(3, 5, 10, 15, 30)
    /** send a chat photo to one person; returns its id (the server refuses it before 5 + 5 messages) */
    suspend fun snapSend(to: String, secs: Int, bytes: ByteArray, type: String): String {
        val (code, txt) = call("PUT", "/s/${Uri.encode(to)}?secs=$secs", bytes, type)
        val j = try { JSONObject(txt) } catch (e: Exception) { JSONObject() }
        if (code !in 200..299) throw Exception(j.optString("error", T("Photo not sent. Check your connection.")))
        return j.getString("id")
    }
    /** open a chat photo sent to me: the server deletes it in the same request. null = the server says it was already opened or has expired;
     *  no (good) answer from the server = an exception, and the photo is still there. */
    suspend fun snapOpen(id: String): Pair<Bitmap, Int>? = withContext(Dispatchers.IO) {
        val t = token() ?: throw java.io.IOException("no token")
        val c = URL("$BASE/s/$id").openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 20000; c.setRequestProperty("Authorization", "Bearer $t"); appCheck()?.let { c.setRequestProperty(AC, it) }
        try {
            val code = c.responseCode
            if (code == 404 || code == 410) return@withContext null
            if (code != 200) throw java.io.IOException("photos $code")
            val secs = c.getHeaderField("x-snap-secs")?.toIntOrNull()?.coerceIn(1, 60) ?: 5
            decode(c.inputStream.use { it.readBytes() })?.let { it to secs }
        } finally { c.disconnect() }
    }
    suspend fun snapDelete(id: String) { try { call("DELETE", "/s/$id") } catch (e: Exception) { } }
}
