@file:Suppress("DEPRECATION")
package game.orbit

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.*
import android.webkit.*
import org.json.JSONObject
import java.io.ByteArrayInputStream

class MainActivity : Activity() {
    private lateinit var browser: WebView
    private val origin = "https://orbit.invalid/index.html"
    private val link = RadioLink(this) { serial, raw ->
        script("window.orbitNative?.($serial,${JSONObject.quote(raw)})")
    }
    private var pending: Pair<String, JSONObject>? = null

    private fun script(js: String) = runOnUiThread {
        if (!isFinishing && !isDestroyed) browser.evaluateJavascript(js, null)
    }

    private fun immersive() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        browser = WebView(this)
        browser.setBackgroundColor(0xff000000.toInt())
        setContentView(browser)
        immersive()
        with(browser.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        browser.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, url: String) = true
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
            override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse {
                if (req.isForMainFrame && req.url.toString() == origin)
                    return WebResourceResponse("text/html", "UTF-8", assets.open("index.html"))
                return WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(byteArrayOf()))
            }
        }
        browser.webChromeClient = WebChromeClient()
        browser.addJavascriptInterface(Bridge(), "AndroidNative")
        browser.loadUrl(origin)
    }

    inner class Bridge {
        @JavascriptInterface fun copyText(value: String): Boolean {
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            return try {
                clipboard.setPrimaryClip(ClipData.newPlainText("ORBIT", value))
                true
            } catch (_: Exception) {
                false
            }
        }
        @JavascriptInterface fun minimize() { runOnUiThread { moveTaskToBack(true) } }
        @JavascriptInterface fun command(cmd: String, payload: String) {
            if (payload.length > 65536) return
            val args = try { JSONObject(payload) } catch (_: Exception) { return }
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                if (cmd == "CLOSE") pending = null
                val needsBt = cmd == "LIST_PAIRED_DEVICES" || cmd == "CONNECT_BT" ||
                    (cmd == "HOST" && args.optString("mode") == "BT")
                if (needsBt && Build.VERSION.SDK_INT >= 31 &&
                    checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                    pending = cmd to args
                    requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 71)
                } else link.command(cmd, args)
            }
        }
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        if (code != 71) return
        val request = pending ?: return
        pending = null
        if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED)
            link.command(request.first, request.second)
        else link.error(request.second.optInt("serial"), "Allow Nearby devices and retry")
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val key = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> "ArrowLeft"
            KeyEvent.KEYCODE_DPAD_RIGHT -> "ArrowRight"
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_BUTTON_A -> "ArrowUp"
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_BUTTON_X -> "ArrowDown"
            KeyEvent.KEYCODE_BUTTON_B -> "o"
            KeyEvent.KEYCODE_BUTTON_Y -> "r"
            KeyEvent.KEYCODE_BUTTON_START -> "Escape"
            else -> return super.dispatchKeyEvent(event)
        }
        if (event.repeatCount == 0) script("window.padKey?.('$key',${event.action == KeyEvent.ACTION_DOWN})")
        return true
    }
    override fun onWindowFocusChanged(focus: Boolean) {
        super.onWindowFocusChanged(focus)
        if (focus) immersive()
    }
    override fun onBackPressed() = script("window.orbitBack?.()")
    override fun onPause() {
        script("window.orbitPause?.(true)")
        browser.onPause()
        super.onPause()
    }
    override fun onResume() {
        super.onResume()
        browser.onResume()
        script("window.orbitPause?.(false)")
        immersive()
    }
    override fun onDestroy() {
        pending = null
        link.close()
        browser.removeJavascriptInterface("AndroidNative")
        browser.destroy()
        super.onDestroy()
    }
}
