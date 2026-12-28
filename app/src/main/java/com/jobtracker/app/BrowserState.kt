package com.jobtracker.app

import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.content.ContentValues
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.MediaStore
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.MimeTypeMap
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

fun hostOf(u: String): String = try { Uri.parse(u).host ?: u } catch (e: Exception) { u }

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

class BrowserTab(val id: Int, val webView: WebView, val wrapper: MutableContextWrapper) {
    var title by mutableStateOf("New tab")
    var url by mutableStateOf("")
    var progress by mutableIntStateOf(0)
    var loading by mutableStateOf(false)
    var canGoBack by mutableStateOf(false)
    var canGoForward by mutableStateOf(false)
    var favicon by mutableStateOf<Bitmap?>(null)
    var error by mutableStateOf<String?>(null)
    var desktop by mutableStateOf(false)
    /** Id of the saved job this tab was opened from (if any). */
    var linkedJobId: String? = null
    /** Restored tabs only load when first selected. */
    var pendingUrl: String? = null
    /** Opened by a page through window.open (a blank tab is closed again once its download has been saved). */
    var popup = false
}

/** Text the user has selected on a web page; coordinates are pixels inside the page area. */
class WebSelection(
    val tabId: Int, val text: String, val editable: Boolean, val collapsed: Boolean,
    val left: Float, val top: Float, val right: Float, val bottom: Float
)

data class Bookmark(val title: String, val url: String)
data class HistoryEntry(val title: String, val url: String, val time: Long)

sealed class WebDialog {
    class Alert(val message: String, val result: JsResult) : WebDialog()
    class Confirm(val message: String, val result: JsResult) : WebDialog()
    class Prompt(val message: String, val default: String, val result: JsPromptResult) : WebDialog()
    class Ssl(val url: String, val message: String, val handler: SslErrorHandler) : WebDialog()
    class Link(val url: String, val isImage: Boolean) : WebDialog()
}

/**
 * Everything the in-app browser keeps alive while the user moves between the dock pages:
 * the tabs (each a real Chromium WebView), bookmarks, history and the dialogs web pages ask for.
 */
object BrowserState {
    const val MAX_TABS = 10
    const val TELETALK_HOME = "https://alljobs.teletalk.com.bd"

    val tabs = mutableStateListOf<BrowserTab>()
    var activeId by mutableIntStateOf(-1)
    var dialog by mutableStateOf<WebDialog?>(null)
    var fillResult by mutableStateOf<String?>(null)
    var customView by mutableStateOf<View?>(null)
    var selection by mutableStateOf<WebSelection?>(null)
    var saved by mutableStateOf<DownloadItem?>(null)
    val bookmarks = mutableStateListOf<Bookmark>()
    val history = mutableStateListOf<HistoryEntry>()

    /** Set by the browser page while it is on screen so a web page's file picker can start an activity. */
    var chooserLauncher: ((Intent, ValueCallback<Array<Uri>>) -> Unit)? = null
    var visible = false

    private var customCallback: WebChromeClient.CustomViewCallback? = null
    private lateinit var app: Context
    private var activity: Activity? = null
    private var nextId = 1
    private var inited = false
    private var restoring = false
    private var mobileUa = ""
    private var desktopUa = ""
    private val main = Handler(Looper.getMainLooper())
    private val pendingBlobs = ConcurrentHashMap<String, Int>()
    private val helperJs: String? by lazy {
        try { app.assets.open("jt_browser.js").bufferedReader().use { it.readText() } } catch (e: Exception) { null }
    }

    val active: BrowserTab? get() = tabs.firstOrNull { it.id == activeId }

    fun init(ctx: Context) {
        if (inited) return
        app = ctx.applicationContext
        inited = true
        Downloads.init(ctx)
        loadBookmarks()
        loadHistory()
    }

    fun bind(a: Activity) {
        activity = a
        tabs.forEach { it.wrapper.baseContext = a }
    }

    fun unbind(a: Activity) {
        if (activity === a) {
            activity = null
            tabs.forEach { it.wrapper.baseContext = app }
        }
    }

    fun toast(msg: String) = Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()

    // ---------------------------------------------------------------- tabs

    fun ensureTabs() {
        if (tabs.isNotEmpty()) return
        val sp = app.getSharedPreferences("browser_session", Context.MODE_PRIVATE)
        val arr = try { JSONArray(sp.getString("urls", "[]")) } catch (e: Exception) { JSONArray() }
        val act = sp.getInt("active", 0)
        if (arr.length() == 0) { newTab(); return }
        restoring = true
        for (i in 0 until arr.length()) {
            val u = arr.optString(i)
            val t = newTab(null, select = false) ?: continue
            if (u.isNotBlank()) { t.url = u; t.pendingUrl = u; t.title = hostOf(u) }
        }
        restoring = false
        val a = tabs.getOrNull(act) ?: tabs.firstOrNull()
        if (a != null) select(a.id) else newTab()
    }

    private fun persist() {
        if (restoring) return
        val arr = JSONArray()
        tabs.forEach { arr.put(it.pendingUrl ?: it.url) }
        val idx = tabs.indexOfFirst { it.id == activeId }.coerceAtLeast(0)
        app.getSharedPreferences("browser_session", Context.MODE_PRIVATE).edit()
            .putString("urls", arr.toString()).putInt("active", idx).apply()
    }

    fun newTab(url: String? = null, select: Boolean = true, linkedJobId: String? = null): BrowserTab? {
        if (tabs.size >= MAX_TABS) { toast("Tab limit reached ($MAX_TABS)"); return null }
        val wrapper = MutableContextWrapper(activity ?: app)
        val wv = WebView(wrapper)
        val tab = BrowserTab(nextId++, wv, wrapper)
        tab.linkedJobId = linkedJobId
        configure(tab)
        tabs.add(tab)
        if (select) select(tab.id)
        if (!url.isNullOrBlank()) navigate(tab, url)
        persist()
        return tab
    }

    fun select(id: Int) {
        activeId = id
        selection = null
        val t = active ?: return
        tabs.forEach { if (it.id == id) it.webView.onResume() else it.webView.onPause() }
        t.pendingUrl?.let { navigate(t, it) }
        persist()
    }

    fun closeTab(id: Int) {
        val idx = tabs.indexOfFirst { it.id == id }
        if (idx < 0) return
        val tab = tabs.removeAt(idx)
        tab.webView.stopLoading()
        (tab.webView.parent as? ViewGroup)?.removeView(tab.webView)
        tab.webView.destroy()
        if (activeId == id) {
            val next = tabs.getOrNull(minOf(idx, tabs.lastIndex))
            if (next != null) select(next.id) else newTab()
        }
        persist()
    }

    fun closeAll() {
        tabs.toList().forEach { closeTab(it.id) }
        if (tabs.isEmpty()) newTab()
    }

    fun pauseAll() = tabs.forEach { it.webView.onPause() }
    fun resumeActive() { active?.webView?.onResume() }

    /** Open a link from the tracker: reuse the current tab if it is still a blank start page. */
    fun openUrl(url: String, linkedJobId: String? = null) {
        ensureTabs()
        val cur = active
        if (cur != null && cur.url.isBlank() && cur.pendingUrl == null) {
            cur.linkedJobId = linkedJobId
            navigate(cur, url)
        } else newTab(url, true, linkedJobId)
    }

    // ---------------------------------------------------------------- navigation

    fun normalize(input: String): String {
        val t = input.trim()
        if (t.isEmpty()) return ""
        if (Regex("^(https?|ftp)://.*", RegexOption.IGNORE_CASE).matches(t)) return t
        val looksUrl = !t.contains(' ') && (t.contains('.') || t.startsWith("localhost"))
        return if (looksUrl) "https://$t" else "https://www.google.com/search?q=" + Uri.encode(t)
    }

    fun navigate(tab: BrowserTab, input: String) {
        val u = normalize(input)
        if (u.isEmpty()) return
        tab.error = null
        tab.pendingUrl = null
        tab.url = u
        tab.title = hostOf(u)
        tab.webView.loadUrl(u)
    }

    fun toggleDesktop(tab: BrowserTab) {
        tab.desktop = !tab.desktop
        tab.webView.settings.userAgentString = if (tab.desktop) desktopUa else mobileUa
        if (tab.url.isNotBlank()) tab.webView.reload()
    }

    private fun syncNav(tab: BrowserTab) {
        tab.canGoBack = tab.webView.canGoBack()
        tab.canGoForward = tab.webView.canGoForward()
    }

    fun isTeletalk(url: String): Boolean = hostOf(url).lowercase().endsWith("teletalk.com.bd")

    // ---------------------------------------------------------------- web view setup

    @SuppressLint("SetJavaScriptEnabled")
    private fun configure(tab: BrowserTab) {
        val wv = tab.webView
        val s = wv.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.javaScriptCanOpenWindowsAutomatically = true
        s.setSupportMultipleWindows(true)
        s.setSupportZoom(true)
        s.builtInZoomControls = true
        s.displayZoomControls = false
        s.loadWithOverviewMode = true
        s.useWideViewPort = true
        s.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        s.allowFileAccess = false
        s.mediaPlaybackRequiresUserGesture = true
        if (mobileUa.isEmpty()) {
            // Drop the "; wv" WebView marker so sites (and Google sign-in) treat this like Chrome
            mobileUa = s.userAgentString.replace("; wv", "")
            desktopUa = mobileUa.replace(Regex("\\(Linux; Android[^)]*\\)"), "(X11; Linux x86_64)").replace(" Mobile", "")
        }
        s.userAgentString = mobileUa
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)
        wv.addJavascriptInterface(FillBridge(), "JTBridge")
        wv.addJavascriptInterface(SelBridge(tab), "JTSel")
        wv.addJavascriptInterface(DlBridge(tab), "JTDl")

        wv.setDownloadListener { url, ua, cd, mime, _ -> download(url, ua, cd, mime, tab) }

        wv.setOnLongClickListener {
            val h = wv.hitTestResult
            val extra = h.extra
            when (h.type) {
                WebView.HitTestResult.SRC_ANCHOR_TYPE, WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                    if (extra != null) { showDialog(WebDialog.Link(extra, false)); true } else false
                }
                WebView.HitTestResult.IMAGE_TYPE -> {
                    if (extra != null) { showDialog(WebDialog.Link(extra, true)); true } else false
                }
                else -> false
            }
        }

        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                val scheme = uri.scheme ?: return false
                if (scheme in listOf("http", "https", "about", "data", "blob", "javascript")) return false
                openExternal(uri.toString())
                return true
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                tab.loading = true
                tab.error = null
                tab.progress = 5
                tab.favicon = favicon
                if (url != null) { tab.url = url; tab.title = hostOf(url) }
                if (selection?.tabId == tab.id) selection = null
                syncNav(tab)
                injectHelpers(view)
            }

            override fun onPageCommitVisible(view: WebView?, url: String?) {
                injectHelpers(view)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                injectHelpers(view)
                tab.loading = false
                tab.progress = 100
                if (url != null) tab.url = url
                syncNav(tab)
                if (!url.isNullOrBlank() && url != "about:blank") recordHistory(tab)
                persist()
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                if (url != null) tab.url = url
                syncNav(tab)
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) {
                    tab.error = error?.description?.toString() ?: "The page could not be loaded"
                }
            }

            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                val h = handler ?: return
                showDialog(WebDialog.Ssl(error?.url ?: tab.url, sslMessage(error), h))
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) { tab.progress = newProgress }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) tab.title = title
            }

            override fun onReceivedIcon(view: WebView?, icon: Bitmap?) { tab.favicon = icon }

            override fun onCreateWindow(view: WebView?, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message?): Boolean {
                val msg = resultMsg ?: return false
                val t = newTab(null, true) ?: return false
                t.popup = true
                val transport = msg.obj as? WebView.WebViewTransport ?: return false
                transport.webView = t.webView
                msg.sendToTarget()
                return true
            }

            override fun onCloseWindow(window: WebView?) {
                tabs.firstOrNull { it.webView === window }?.let { closeTab(it.id) }
            }

            override fun onShowFileChooser(
                webView: WebView?, filePathCallback: ValueCallback<Array<Uri>>?, fileChooserParams: FileChooserParams?
            ): Boolean {
                val cb = filePathCallback ?: return false
                val p = fileChooserParams ?: return false
                val l = chooserLauncher
                if (l == null) { cb.onReceiveValue(null); return true }
                l(p.createIntent(), cb)
                return true
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                customCallback?.onCustomViewHidden()
                customView = view
                customCallback = callback
            }

            override fun onHideCustomView() {
                customView = null
                customCallback?.onCustomViewHidden()
                customCallback = null
            }

            override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                val r = result ?: return false
                showDialog(WebDialog.Alert(message ?: "", r)); return true
            }

            override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                val r = result ?: return false
                showDialog(WebDialog.Confirm(message ?: "", r)); return true
            }

            override fun onJsPrompt(view: WebView?, url: String?, message: String?, defaultValue: String?, result: JsPromptResult?): Boolean {
                val r = result ?: return false
                showDialog(WebDialog.Prompt(message ?: "", defaultValue ?: "", r)); return true
            }

            override fun onPermissionRequest(request: PermissionRequest?) { request?.deny() }

            override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback?) {
                callback?.invoke(origin, false, false)
            }
        }
    }

    fun exitFullscreen() {
        customView = null
        customCallback?.onCustomViewHidden()
        customCallback = null
    }

    private fun sslMessage(e: SslError?): String = when (e?.primaryError) {
        SslError.SSL_EXPIRED -> "The site's security certificate has expired."
        SslError.SSL_UNTRUSTED -> "The security certificate is not from a trusted authority."
        SslError.SSL_IDMISMATCH -> "The certificate does not match the site's address."
        SslError.SSL_NOTYETVALID -> "The security certificate is not valid yet."
        else -> "The site's security certificate could not be verified."
    }

    // ---------------------------------------------------------------- dialogs

    fun showDialog(d: WebDialog) {
        dialog?.let { cancelDialog(it) }
        dialog = d
    }

    fun cancelDialog(d: WebDialog) {
        when (d) {
            is WebDialog.Alert -> d.result.cancel()
            is WebDialog.Confirm -> d.result.cancel()
            is WebDialog.Prompt -> d.result.cancel()
            is WebDialog.Ssl -> d.handler.cancel()
            is WebDialog.Link -> {}
        }
    }

    // ---------------------------------------------------------------- actions

    fun openExternal(url: String) {
        try {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            app.startActivity(i)
        } catch (e: Exception) {
            toast("No app found to open this link")
        }
    }

    fun shareText(text: String) {
        val i = Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share"
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { app.startActivity(i) } catch (e: Exception) { toast("Could not share") }
    }

    fun copyText(text: String) {
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("link", text))
        toast("Copied")
    }

    // ---------------------------------------------------------------- downloads

    /** Chrome-style downloads: normal links, blob: files made by the page (PDF generators) and data: files. */
    fun download(url: String, ua: String?, contentDisposition: String?, mime: String?, tab: BrowserTab? = null) {
        val name = if (url.startsWith("http", true)) Downloads.cleanName(URLUtil.guessFileName(url, contentDisposition, mime), mime ?: "") else "a file from this page"
        pendingDownload = PendingDownload(name) { startDownload(url, ua, contentDisposition, mime, tab) }
    }

    var pendingDownload by androidx.compose.runtime.mutableStateOf<PendingDownload?>(null)
    @Volatile private var lastPost: Pair<String, String>? = null

    private fun startDownload(url: String, ua: String?, contentDisposition: String?, mime: String?, tab: BrowserTab?) {
        val t = tab ?: active
        when {
            url.startsWith("blob:", ignoreCase = true) -> {
                if (t != null) downloadBlob(t, url, mime) else toast("Download failed")
            }
            url.startsWith("data:", ignoreCase = true) -> downloadDataUrl(url, contentDisposition, mime)
            url.startsWith("http", ignoreCase = true) -> downloadHttp(url, ua, contentDisposition, mime)
            else -> toast("This download type isn't supported")
        }
    }

    private fun downloadHttp(url: String, ua: String?, contentDisposition: String?, mime: String?) {
        val act = activity
        if (Build.VERSION.SDK_INT >= 33 && act != null &&
            androidx.core.content.ContextCompat.checkSelfPermission(act, android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            // lets the download progress show in the status bar
            androidx.core.app.ActivityCompat.requestPermissions(act, arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 41)
        }
        Downloads.startHttp(url, ua, contentDisposition, mime, active?.url, lastPost?.takeIf { it.first == url }?.second)
    }

    /** A blob: URL only exists inside the page, so the page itself reads it and hands the bytes to the app. */
    private fun downloadBlob(tab: BrowserTab, url: String, mime: String?) {
        val token = java.util.UUID.randomUUID().toString()
        pendingBlobs[token] = tab.id
        val js = "(function(u,t,m){try{var x=new XMLHttpRequest();x.open('GET',u,true);x.responseType='blob';" +
            "x.onload=function(){var b=x.response;var r=new FileReader();" +
            "r.onloadend=function(){JTDl.onBlob(t,String(r.result),String(window.__jtDlName||''),String((b&&b.type)||m||''))};" +
            "r.readAsDataURL(b)};" +
            "x.onerror=function(){JTDl.onFail(t,'Could not read the file')};x.send()}" +
            "catch(e){JTDl.onFail(t,String(e))}})(" +
            JSONObject.quote(url) + "," + JSONObject.quote(token) + "," + JSONObject.quote(mime ?: "") + ");"
        tab.webView.evaluateJavascript(js, null)
        toast("Preparing download…")
    }

    private fun downloadDataUrl(url: String, contentDisposition: String?, mime: String?) {
        Thread {
            val parsed = parseDataUrl(url)
            if (parsed == null) { main.post { toast("Download failed") }; return@Thread }
            val type = (mime?.takeIf { it.isNotBlank() } ?: parsed.first).ifBlank { "application/octet-stream" }
            val fromHeader = if (contentDisposition.isNullOrBlank()) null else URLUtil.guessFileName("http://localhost/", contentDisposition, type)
            saveAndAnnounce(parsed.second, fileNameFor(fromHeader, type), type)
        }.start()
    }

    private fun finishBlob(token: String, dataUrl: String, name: String?, mime: String?) {
        val tabId = pendingBlobs.remove(token) ?: return
        val parsed = parseDataUrl(dataUrl)
        if (parsed == null) { main.post { toast("Download failed"); closePopupIfBlank(tabId) }; return }
        val type = (mime?.takeIf { it.isNotBlank() } ?: parsed.first).ifBlank { "application/octet-stream" }
        saveAndAnnounce(parsed.second, fileNameFor(name, type), type)
        main.post { closePopupIfBlank(tabId) }
    }

    private fun failBlob(token: String, msg: String?) {
        val tabId = pendingBlobs.remove(token) ?: return
        main.post { toast("Download failed"); closePopupIfBlank(tabId) }
    }

    /** A page that opened a new tab only to show a generated file leaves that tab empty: close it again. */
    private fun closePopupIfBlank(tabId: Int) {
        val t = tabs.firstOrNull { it.id == tabId } ?: return
        if (t.popup && tabs.size > 1 && (t.url.isBlank() || t.url == "about:blank" || t.url.startsWith("blob:"))) closeTab(tabId)
    }

    private fun parseDataUrl(u: String): Pair<String, ByteArray>? {
        if (!u.startsWith("data:", ignoreCase = true)) return null
        val comma = u.indexOf(',')
        if (comma < 0) return null
        val head = u.substring(5, comma)
        val body = u.substring(comma + 1)
        val mime = head.substringBefore(';').trim()
        return try {
            val bytes = if (head.contains(";base64", ignoreCase = true)) Base64.decode(body, Base64.DEFAULT)
            else Uri.decode(body).toByteArray(Charsets.UTF_8)
            Pair(mime, bytes)
        } catch (e: Exception) { null }
    }

    private fun fileNameFor(raw: String?, mime: String): String = Downloads.cleanName(raw, mime)

    private fun saveAndAnnounce(bytes: ByteArray, name: String, mime: String) {
        val f = Downloads.saveBytes(bytes, name, mime)
        main.post {
            if (f == null) toast("Download failed") else saved = f
        }
    }

    /** Print the page or save it as a PDF through the system print dialog, as Chrome's Print option does. */
    fun printPage(tab: BrowserTab) {
        val act = activity
        if (act == null) { toast("Can't open the print dialog right now"); return }
        try {
            val name = (tab.title.ifBlank { hostOf(tab.url) }).replace(Regex("[^\\w .-]"), "_").trim().take(60).ifBlank { "page" }
            val pm = act.getSystemService(Context.PRINT_SERVICE) as PrintManager
            pm.print(name, tab.webView.createPrintDocumentAdapter(name), PrintAttributes.Builder().build())
        } catch (e: Exception) {
            toast("Can't open the print dialog")
        }
    }

    // ---------------------------------------------------------------- page helpers and text selection

    private fun injectHelpers(view: WebView?) {
        val js = helperJs ?: return
        view?.evaluateJavascript(js, null)
    }

    private fun onSelection(tab: BrowserTab, json: String) {
        main.post {
            if (tab.id != activeId) return@post
            try {
                val o = JSONObject(json)
                if (!o.optBoolean("show")) {
                    if (selection?.tabId == tab.id) selection = null
                    return@post
                }
                selection = WebSelection(
                    tab.id, o.optString("text"), o.optBoolean("editable"), o.optBoolean("collapsed"),
                    o.optDouble("l").toFloat(), o.optDouble("t").toFloat(), o.optDouble("r").toFloat(), o.optDouble("b").toFloat()
                )
            } catch (e: Exception) {
            }
        }
    }

    private fun clipboardText(): String? {
        return try {
            val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val c = cm.primaryClip ?: return null
            if (c.itemCount == 0) return null
            c.getItemAt(0).coerceToText(app)?.toString()?.takeIf { it.isNotEmpty() }
        } catch (e: Exception) { null }
    }

    fun hasClipboardText(): Boolean = clipboardText() != null

    /** Copy, Cut, Paste, Select all, Share and Search for the selected text (our own toolbar, drawn by the app). */
    fun runSelection(action: String) {
        val sel = selection ?: return
        val wv = active?.webView ?: return
        selection = null
        wv.requestFocus()
        wv.evaluateJavascript("window.__jtClear&&window.__jtClear()", null)
        when (action) {
            "copy" -> {
                copyText(sel.text)
                wv.evaluateJavascript(
                    "(function(){var a=document.activeElement;var t=a&&(a.tagName||'').toUpperCase();" +
                        "if((t==='INPUT'||t==='TEXTAREA')&&a.selectionEnd!=null){a.setSelectionRange(a.selectionEnd,a.selectionEnd)}" +
                        "else{var s=getSelection();if(s)s.removeAllRanges()}})()", null
                )
            }
            "cut" -> {
                copyText(sel.text)
                wv.evaluateJavascript("document.execCommand('delete')", null)
            }
            "paste" -> {
                val t = clipboardText()
                if (t == null) toast("Nothing to paste")
                else wv.evaluateJavascript("document.execCommand('insertText',false," + JSONObject.quote(t) + ")", null)
            }
            "all" -> wv.evaluateJavascript(
                "(function(){var a=document.activeElement;var t=a&&(a.tagName||'').toUpperCase();" +
                    "if(t==='INPUT'||t==='TEXTAREA'){a.select()}else{document.execCommand('selectAll')}})()", null
            )
            "share" -> shareText(sel.text)
            "search" -> newTab("https://www.google.com/search?q=" + Uri.encode(sel.text.trim().take(200)))
        }
    }

    class SelBridge(private val tab: BrowserTab) {
        @JavascriptInterface
        fun onSel(json: String) { onSelection(tab, json) }
    }

    class DlBridge(private val tab: BrowserTab) {
        @JavascriptInterface
        fun onBlob(token: String, dataUrl: String, name: String?, mime: String?) { finishBlob(token, dataUrl, name, mime) }

        @JavascriptInterface
        fun onFail(token: String, msg: String?) { failBlob(token, msg) }

        @JavascriptInterface
        fun onPost(url: String, body: String) { lastPost = url to body }

        @JavascriptInterface
        fun print() { main.post { if (tab.id == activeId) printPage(tab) } }
    }

    fun clearBrowsingData() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        tabs.forEach { it.webView.clearCache(true); it.webView.clearHistory() }
        tabs.forEach { syncNav(it) }
        history.clear()
        File(app.filesDir, "browser_history.json").delete()
        toast("Browsing data cleared")
    }

    // ---------------------------------------------------------------- Teletalk auto-fill

    class FillBridge {
        @JavascriptInterface
        fun onFill(json: String) {
            main.post { fillResult = summarize(json) }
        }
    }

    private fun summarize(json: String): String = try {
        val o = JSONObject(json)
        val notes = o.optJSONArray("notes")
        val extra = (0 until (notes?.length() ?: 0)).joinToString(" ") { notes!!.optString(it) }
        val f = o.optJSONArray("fields")
        val names = (0 until (f?.length() ?: 0)).map { f!!.optString(it) }.filter { it.isNotBlank() }
        val list = if (names.isEmpty()) "" else "\nFilled: " + names.take(10).joinToString(", ") + if (names.size > 10) " +${names.size - 10} more" else ""
        "Text fields: ${o.optInt("filled")} · image uploads: ${o.optInt("uploaded")} · needs review: ${o.optInt("skipped")}" + list +
            if (extra.isNotBlank()) "\n$extra" else ""
    } catch (e: Exception) {
        "Auto-fill finished"
    }

    fun hasProfile(): Boolean {
        val d = ApplicantStore.load(app)
        return JvProfile.hasData(d.profile) || d.photo != null || d.signature != null
    }

    private fun isPreviewPage(url: String) = isTeletalk(url) && url.substringBefore('?').lowercase().contains("preview")

    /**
     * Runs the Job Vault Teletalk script in the current page. On the application form it fills every field of the
     * profile; on the Teletalk Preview page it uploads the photo and signature. The user always triggers it by tapping.
     */
    fun autofill(tab: BrowserTab) {
        try {
            val d = ApplicantStore.load(app)
            val js = app.assets.open("jv_autofill.js").bufferedReader().use { it.readText() }.trimEnd()
            val data = JvProfile.scriptData(d, isPreviewPage(tab.url)).toString()
                .replace("\u2028", "\\u2028").replace("\u2029", "\\u2029")
            fillResult = "Auto-fill started. A green note at the bottom of the page shows the result."
            tab.webView.evaluateJavascript(js + "(" + data + ",true);", null)
        } catch (e: Exception) {
            fillResult = "Could not run auto-fill on this page."
        }
    }

    // ---------------------------------------------------------------- bookmarks and history

    private fun bookmarksFile() = File(app.filesDir, "browser_bookmarks.json")
    private fun historyFile() = File(app.filesDir, "browser_history.json")

    fun loadBookmarks() {
        bookmarks.clear()
        val f = bookmarksFile()
        if (!f.exists()) return
        try {
            val arr = JSONArray(f.readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                bookmarks.add(Bookmark(o.optString("title"), o.optString("url")))
            }
        } catch (e: Exception) {
        }
    }

    private fun saveBookmarks() {
        val arr = JSONArray()
        bookmarks.forEach { arr.put(JSONObject().put("title", it.title).put("url", it.url)) }
        bookmarksFile().writeText(arr.toString())
    }

    fun toggleBookmark(tab: BrowserTab) {
        if (tab.url.isBlank()) return
        val existing = bookmarks.firstOrNull { it.url == tab.url }
        if (existing != null) { removeBookmark(existing); return }
        else { bookmarks.add(0, Bookmark(tab.title.ifBlank { hostOf(tab.url) }, tab.url)); toast("Bookmarked") }
        saveBookmarks()
    }

    fun removeBookmark(b: Bookmark) {
        val idx = bookmarks.indexOf(b)
        bookmarks.remove(b)
        saveBookmarks()
        Undo.show("Bookmark removed", onUndo = {
            if (bookmarks.none { it.url == b.url }) bookmarks.add(idx.coerceIn(0, bookmarks.size), b)
            saveBookmarks()
        })
    }

    private fun loadHistory() {
        history.clear()
        val f = historyFile()
        if (!f.exists()) return
        try {
            val arr = JSONArray(f.readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                history.add(HistoryEntry(o.optString("title"), o.optString("url"), o.optLong("time")))
            }
        } catch (e: Exception) {
        }
    }

    private fun recordHistory(tab: BrowserTab) {
        if (history.firstOrNull()?.url == tab.url) return
        history.add(0, HistoryEntry(tab.title.ifBlank { hostOf(tab.url) }, tab.url, System.currentTimeMillis()))
        while (history.size > 100) history.removeAt(history.lastIndex)
        val arr = JSONArray()
        history.forEach { arr.put(JSONObject().put("title", it.title).put("url", it.url).put("time", it.time)) }
        try { historyFile().writeText(arr.toString()) } catch (e: Exception) { }
    }

    fun clearHistory() {
        history.clear()
        historyFile().delete()
    }
}

class PendingDownload(val name: String, val start: () -> Unit)

@androidx.compose.runtime.Composable
fun DownloadConfirm() {
    val p = BrowserState.pendingDownload ?: return
    fun close() { BrowserState.pendingDownload = null }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { close() },
        title = { androidx.compose.material3.Text("Download file?") },
        text = { androidx.compose.material3.Text(p.name) },
        confirmButton = { androidx.compose.material3.TextButton({ close(); p.start() }) { androidx.compose.material3.Text("Download") } },
        dismissButton = { androidx.compose.material3.TextButton({ close() }) { androidx.compose.material3.Text("Cancel") } }
    )
}
