package com.nunna.ambergateway

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.nunna.ambershared.AmberTalkConfig
import com.nunna.ambershared.AmberTalkPolicy
import com.nunna.ambershared.AuditEntry

/**
 * "Talk to Amber": opened by the Amber icon, or by holding the power button when Amber is the phone's digital assistant.
 * Shows the laptop's own pages over the tailnet. Only the saved laptop address stays in here or gets the microphone.
 */
class AssistActivity : ComponentActivity() {
    private lateinit var web: WebView
    private lateinit var problem: LinearLayout
    private lateinit var problemText: TextView
    private var cfg: AmberTalkConfig? = null
    private var micRequest: PermissionRequest? = null
    private var failed = false
    private var loaded = false
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeech: String? = null

    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        micRequest?.let { if (ok) it.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) else it.deny() }
        micRequest = null
    }

    /** The only thing pages can ask of the phone: read an answer aloud with the phone's own voice. */
    private inner class Phone {
        @JavascriptInterface fun speak(text: String) = runOnUiThread { say(text.take(3000)) }
        @JavascriptInterface fun stop() = runOnUiThread { pendingSpeech = null; tts?.stop(); Unit }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        GatewayStore.init(this)
        val root = FrameLayout(this).apply { setBackgroundColor(BG) }
        web = WebView(this).apply {
            setBackgroundColor(BG)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            }
            webViewClient = client
            webChromeClient = chrome
            addJavascriptInterface(Phone(), "AmberPhone")
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true) // the mind map is a frame from the VPS
        root.addView(web, FrameLayout.LayoutParams(-1, -1))
        root.addView(problemView(), FrameLayout.LayoutParams(-1, -1))
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val i = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            v.setPadding(i.left, i.top, i.right, i.bottom)
            WindowInsetsCompat.CONSUMED
        }
        setContentView(root)
        androidx.core.view.WindowCompat.getInsetsController(window, root).apply { isAppearanceLightStatusBars = false; isAppearanceLightNavigationBars = false }
        onBackPressedDispatcher.addCallback(this) { if (!failed && web.canGoBack()) web.goBack() else finish() }
        load(listen = intent?.action == Intent.ACTION_ASSIST)
    }

    /** Power button again while Amber is open: start listening on the assistant page. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val assist = intent.action == Intent.ACTION_ASSIST
        if (!loaded || failed || cfg != GatewayStore.talk.value) return load(assist)
        if (assist) web.evaluateJavascript("typeof window.amberListen==='function'?(window.amberListen(),1):0") { if (it != "1") load(true) }
    }

    private fun load(listen: Boolean) {
        val c = GatewayStore.talk.value
        cfg = c
        if (c == null) { // not linked to the laptop yet: the Talk tab explains how
            startActivity(Intent(this, MainActivity::class.java).putExtra("tab", 3))
            finish()
            return
        }
        failed = false
        loaded = false
        problem.visibility = View.GONE
        web.visibility = View.VISIBLE
        web.loadUrl(c.assistUrl(listen))
        GatewayStore.log(AuditEntry(System.currentTimeMillis(), "AMBER_TALK", "GET", c.host, c.base + "/assist", 0L, "APPROVED", if (listen) "opened with the power button" else "opened by the owner"))
    }

    private val client = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (!request.isForMainFrame) return false
            val base = cfg?.base ?: return true
            if (AmberTalkPolicy.sameSite(request.url.toString(), base)) return false
            if (request.url.scheme == "https") runCatching { startActivity(Intent(Intent.ACTION_VIEW, request.url).addCategory(Intent.CATEGORY_BROWSABLE)) }
            return true
        }
        override fun onPageFinished(view: WebView, url: String?) { if (!failed) loaded = true }
        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) fail("Amber can't reach your laptop.\n\nCheck that Tailscale is on, and that the laptop is awake and signed in.\n\n(${error.description})")
        }
        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
            if (!request.isForMainFrame) return
            fail(if (response.statusCode == 401) "This phone's link to Amber is no longer valid. Link it again from the laptop." else "Amber on the laptop is not answering (error ${response.statusCode}). It restarts by itself: try again in a few seconds.")
        }
    }

    private val chrome = object : WebChromeClient() {
        override fun onPermissionRequest(request: PermissionRequest) {
            val base = cfg?.base
            val mic = request.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
            if (base == null || !mic || !AmberTalkPolicy.sameSite(request.origin.toString(), base)) return request.deny()
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) return request.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
            micRequest?.deny()
            micRequest = request
            askMic.launch(Manifest.permission.RECORD_AUDIO)
        }
        override fun onPermissionRequestCanceled(request: PermissionRequest) { if (micRequest == request) micRequest = null }
    }

    private fun fail(text: String) {
        failed = true
        problemText.text = text
        web.visibility = View.INVISIBLE
        problem.visibility = View.VISIBLE
    }

    private fun problemView(): View {
        val pad = (24 * resources.displayMetrics.density).toInt()
        problemText = TextView(this).apply { setTextColor(INK); textSize = 18f; setPadding(0, 0, 0, pad) }
        fun button(label: String, go: () -> Unit) = Button(this).apply { text = label; isAllCaps = false; setOnClickListener { go() } }
        problem = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(BG)
            visibility = View.GONE
            addView(problemText)
            addView(button("Try again") { load(false) })
            packageManager.getLaunchIntentForPackage("com.tailscale.ipn")?.let { i -> addView(button("Open Tailscale") { startActivity(i) }) }
            addView(button("Amber settings") { startActivity(Intent(this@AssistActivity, MainActivity::class.java).putExtra("tab", 3)) })
        }
        return problem
    }

    private fun say(text: String) {
        if (tts == null) {
            pendingSpeech = text
            tts = TextToSpeech(this) { st -> runOnUiThread { ttsReady = st == TextToSpeech.SUCCESS; pendingSpeech?.let { p -> pendingSpeech = null; if (ttsReady) say(p) } } }
            return
        }
        if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "amber") else pendingSpeech = text
    }

    /** Leaving Amber: stop talking, and drop the recording's microphone. */
    override fun onStop() {
        super.onStop()
        pendingSpeech = null
        tts?.stop()
        if (!isChangingConfigurations) web.evaluateJavascript("typeof window.amberPause==='function'&&window.amberPause()", null)
    }

    override fun onDestroy() {
        tts?.shutdown()
        web.destroy()
        super.onDestroy()
    }

    private companion object {
        val BG = Color.parseColor("#14120E")
        val INK = Color.parseColor("#EFE9DF")
    }
}
