package com.flyntro.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import com.flyntro.app.data.Countries
import com.flyntro.app.gl.GlobeView
import com.flyntro.app.ui.AppScreen
import com.flyntro.app.ui.Avatars
import com.flyntro.app.ui.Fonts
import androidx.core.view.ViewCompat
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class MainActivity : ComponentActivity() {
    lateinit var model: AppModel
    private lateinit var globe: GlobeView
    private var permWait: CompletableDeferred<Boolean>? = null
    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        permWait?.complete(r.values.any { it }); permWait = null
    }
    private var askedOnce = false
    // notifications permission (Android 13+)
    private var notifWait: CompletableDeferred<Boolean>? = null
    private val notifLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> notifWait?.complete(ok); notifWait = null }
    /** asks for the notifications permission (Android 13+); true when notifications may be shown */
    suspend fun askNotifPermission(): Boolean {
        if (android.os.Build.VERSION.SDK_INT < 33 || com.flyntro.app.data.Push.allowed(this)) return com.flyntro.app.data.Push.allowed(this)
        notifWait?.let { return it.await() }   // (the question is on the screen already)
        val d = CompletableDeferred<Boolean>(); notifWait = d
        return try { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS); d.await() } catch (e: CancellationException) { throw e } catch (e: Exception) { notifWait = null; false }
    }
    fun openNotifSettings() = try { startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)) } catch (e: Exception) { openAppSettings() }
    /** a tap on a notification opens that chat */
    private fun chatFromIntent(i: Intent?) { val u = i?.getStringExtra(com.flyntro.app.data.Push.EXTRA_CHAT) ?: return; i.removeExtra(com.flyntro.app.data.Push.EXTRA_CHAT); model.openFromPush(u) }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); chatFromIntent(intent) }
    // photo picker (no storage permission needed)
    // Phones with little memory close Flyntro in the background while the picker or the camera is open: what the photo is for is kept in the saved
    // state (pickFor), and AppModel.pickedLater goes on with it after the restart (before, the photo or the selfie was lost, 2026-12-22).
    private var pickCb: ((android.net.Uri?) -> Unit)? = null; private var pickFor = ""
    private val pickLauncher = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> picked(pickCb, u) }
    private fun picked(cb: ((android.net.Uri?) -> Unit)?, u: android.net.Uri?) {
        val what = pickFor; pickCb = null; shotCb = null; pickFor = ""
        if (cb != null) cb(u) else if (u != null && what.isNotEmpty()) model.pickedLater(what, u)
    }
    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); outState.putString("pickFor", pickFor) }
    // a selfie with the camera app (front camera when the app supports the hint), for the blue tick; no camera permission needed
    private var shotCb: ((android.net.Uri?) -> Unit)? = null
    private fun selfieUri(f: java.io.File = java.io.File(java.io.File(cacheDir, "selfie"), "selfie.jpg")) = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.files", f)
    private val shotLauncher = registerForActivityResult(object : ActivityResultContracts.TakePicture() {
        override fun createIntent(context: android.content.Context, input: android.net.Uri) = super.createIntent(context, input)
            .putExtra("android.intent.extras.CAMERA_FACING", 1).putExtra("android.intent.extras.LENS_FACING_FRONT", 1).putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
    }) { ok -> picked(shotCb, if (ok) try { selfieUri() } catch (e: Exception) { null } else null) }
    fun takeSelfie(cb: (android.net.Uri?) -> Unit): Boolean {
        return try {
            val dir = java.io.File(cacheDir, "selfie").apply { mkdirs() }; val f = java.io.File(dir, "selfie.jpg"); f.delete()
            shotCb = cb; pickFor = "selfie"; shotLauncher.launch(selfieUri(f)); true
        } catch (e: Exception) { shotCb = null; pickFor = ""; false }
    }
    fun forgetSelfie() { try { java.io.File(cacheDir, "selfie").deleteRecursively() } catch (e: Exception) { } }
    /** what: "pic:<slot>" (a profile photo) or "snap:<uid>" (a chat photo) */
    fun pickImage(what: String, cb: (android.net.Uri?) -> Unit) {
        pickCb = cb; pickFor = what
        try { pickLauncher.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        catch (e: Exception) { pickCb = null; pickFor = ""; model.toast("x", T("No app found to pick a photo."), 3000) }   // (a phone without a photo picker and without a files app)
    }

    private val updates = com.flyntro.app.data.Updates(this) { model.inUse() }   // a newer version on Google Play: its update window opens right away (when nothing is open)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pickFor = savedInstanceState?.getString("pickFor") ?: ""
        I18n.refresh()   // (the phone's language may have changed while the app was in the background)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // (Android 9+ only: the field does not exist on Android 8.0/8.1, where writing it crashed the app at start)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        immersive()
        // App Check (Play Integrity): proves to Firebase that requests come from the real Flyntro app; bots and scripts get nothing once it is enforced in the console
        if (!BuildConfig.DEBUG) try { com.google.firebase.appcheck.FirebaseAppCheck.getInstance().installAppCheckProviderFactory(com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory.getInstance()) } catch (e: Exception) { }
        Fonts.init(assets); Avatars.init(this)
        Thread { try { Countries.load(this) } catch (e: Exception) { } }.start()   // country shapes (names on the map, "which country is this"): off the main thread
        model = AppModel(this)
        val root = FrameLayout(this)
        globe = GlobeView(this, model.world, { model.onGlReady() },
            canExplore = { model.canExplore() }, screenFree = { model.screenFree() },
            onViewChanged = { model.saveView() }, onReset = { runOnUiThread { model.resetView() } }, covered = { model.coversGlobe() })
        if (model.uid == null) globe.visibility = android.view.View.GONE   // the login page has its own Earth: the 3D globe is not even prepared behind it (signing in starts the screen again)
        model.onWorldChanged = { globe.wake() }
        val compose = ComposeView(this).apply { setContent {
            // the app language for every text (Japanese / Chinese letters drawn the right way even when the phone has another language)
            val ll = androidx.compose.runtime.remember(I18n.lang) { androidx.compose.ui.text.intl.LocaleList(I18n.locale.toLanguageTag()) }
            val ts = androidx.compose.material3.LocalTextStyle.current
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalTextStyle provides ts.copy(localeList = ll),
                androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) { AppScreen(model) }   // (left to right also on an Arabic or Hebrew phone: every language of the app is; the mirrored page did not fit the gestures, 2026-12-22)
        } }
        val mp = ViewGroup.LayoutParams.MATCH_PARENT
        root.addView(globe, FrameLayout.LayoutParams(mp, mp)); root.addView(compose, FrameLayout.LayoutParams(mp, mp))
        // labels on the globe keep clear of the status bar / camera cutout, like the buttons do
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, ins ->
            val top = ins.getInsets(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()).top
            globe.renderer.topInsetDp = top / resources.displayMetrics.density
            navInsetDp = ins.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom / resources.displayMetrics.density; updateLabelBottom(); ins
        }
        // Android 8: when a text box closes, the system gives the focus to the first text box it finds, so the keyboard came back by itself (also when the login page
        // opened, and after every sheet of Edit profile). The empty window takes the focus instead; Android 9 and newer leave it alone (2026-12-23)
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.P) (window.decorView as? ViewGroup)?.let { it.isFocusableInTouchMode = true; it.descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS }
        setContentView(root)
        root.post { model.applyHaptics() }   // Settings → Vibrate off: no vibration on button taps either
        lifecycleScope.launch { snapshotFlow { model.coversGlobe() }.collect { globe.wake() } }   // a page opened over the globe, or the last one closed
        lifecycleScope.launch { snapshotFlow { model.dockShown }.collect { dockShown = it; updateLabelBottom() } }
        lifecycleScope.launch { snapshotFlow { model.chipsBottomDp }.collect { globe.renderer.chipsDp = it } }
        model.start()
        com.flyntro.app.data.Push.channel(this)
        if (savedInstanceState == null) chatFromIntent(intent)
    }

    /** Default: status bar and the gesture bar stay visible, transparent (only the clock, icons and the home handle over the globe),
     *  so one swipe up leaves the app. (There is no full screen mode any more, owner 2026-12-12: the bars are always shown.) */
    private var navInsetDp = 0f; private var dockShown = false
    /** country / city names keep clear of the dock (about 285 dp with its margin) while it is shown */
    private fun updateLabelBottom() { globe.renderer.bottomDp = navInsetDp + if (dockShown) 140f else 24f }

    fun immersive() {
        val c = WindowInsetsControllerCompat(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.isAppearanceLightStatusBars = false; c.isAppearanceLightNavigationBars = false
        c.show(WindowInsetsCompat.Type.systemBars())
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) immersive() }
    override fun onResume() { super.onResume(); com.flyntro.app.data.Push.foreground = true; globe.onResume(); model.onResume(); updates.check() }
    override fun onPause() { super.onPause(); com.flyntro.app.data.Push.foreground = false; globe.onPause(); model.onPause() }
    override fun onDestroy() { super.onDestroy(); model.dispose() }

    private var restarting = false
    /** start again after signing in or out. wipe (log out, account deleted): the database's own copy of chats and profiles on this phone is removed too */
    fun restart(wipe: Boolean = false) {
        if (restarting) return; restarting = true
        model.dispose()
        lifecycleScope.launch {
            if (wipe) try {
                val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
                withTimeoutOrNull(5000) { db.terminate().await(); db.clearPersistence().await() }   // (the next getInstance() makes a new, empty one)
                Avatars.forget()
            } catch (e: CancellationException) { throw e } catch (e: Exception) { android.util.Log.w("flyntro", "clear", e) }
            recreate()
        }
    }
    /** the phone's language, text size or colours changed while Flyntro is open: the screen adapts, nothing starts again (see configChanges in the manifest) */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) { super.onConfigurationChanged(newConfig); model.phoneLang() }

    fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        currentFocus?.let { imm.hideSoftInputFromWindow(it.windowToken, 0) } ?: imm.hideSoftInputFromWindow(window.decorView.windowToken, 0)
    }

    fun openUrl(url: String) { try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (e: Exception) { } }

    // ---------- location permission ----------
    // GPS (precise) first, the network location (approximate) when there is no GPS fix; only the city is ever kept.
    // The person may give only the approximate location: that is enough.
    fun hasLocationPermission() = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    fun hasPrecise() = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    private val locPerms = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    suspend fun askLocationPermission(): Boolean {
        if (hasLocationPermission()) return true
        permWait?.let { return it.await() }   // (the question is on the screen already)
        val d = CompletableDeferred<Boolean>(); permWait = d; askedOnce = true
        permLauncher.launch(locPerms)
        return d.await()
    }
    /** people who allowed only the approximate location before GPS was used: asked once whether GPS may be used too (never again after that) */
    suspend fun askPreciseOnce() {
        val sp = getSharedPreferences("flyntro", MODE_PRIVATE)
        if (!hasLocationPermission() || hasPrecise() || sp.getBoolean("fine_asked", false)) return
        sp.edit().putBoolean("fine_asked", true).apply()
        val d = CompletableDeferred<Boolean>(); permWait = d
        try { permLauncher.launch(locPerms); d.await() } catch (e: Exception) { }
    }
    fun canAskAgain() = !askedOnce || shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION)
    fun openAppSettings() = try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) } catch (e: Exception) { }
    fun openLocationSettings() = try { startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } catch (e: Exception) { }

    // ---------- Google sign-in (Credential Manager) ----------
    class GoogleSignInError(msg: String) : Exception(msg)
    /** returns the Google ID token, null when the person closed the window.
     *  "Sign in with Google" sheet: every Google account on the phone, and a way to add one.
     *  (It only works when the SHA-1 of the key Google Play signs the app with is in Firebase: Project settings -> Android app.) */
    suspend fun googleIdToken(): String? {
        val cm = CredentialManager.create(this)
        val opt = GetSignInWithGoogleOption.Builder(getString(R.string.default_web_client_id)).build()
        return try {
            val c = cm.getCredential(this, GetCredentialRequest.Builder().addCredentialOption(opt).build()).credential
            if (c is CustomCredential && c.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) GoogleIdTokenCredential.createFrom(c.data).idToken
            else throw GoogleSignInError(T("Google sign-in did not work. Try again, or use your email and password."))
        } catch (e: GetCredentialCancellationException) { null }
        catch (e: NoCredentialException) { throw GoogleSignInError(T("No Google account was found on this phone. Add one in your phone's Settings > Accounts, or use your email and password.")) }
        catch (e: GetCredentialProviderConfigurationException) { throw GoogleSignInError(T("Google sign-in needs Google Play services. Update them in Google Play, or use your email and password.")) }
        catch (e: GetCredentialException) {
            android.util.Log.w("flyntro", "google sign-in", e)
            val code = Regex("\\[(\\d+)]").find(e.message ?: "")?.groupValues?.get(1)
            throw GoogleSignInError(if (code != null) T("Google sign-in did not work (code {c}). Try again, or use your email and password.", "c" to code) else T("Google sign-in did not work. Try again, or use your email and password."))
        }
    }
}
