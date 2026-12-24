package app.signsetu.ui.avatar

import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.withFrameNanos
import android.webkit.WebSettings
import android.annotation.SuppressLint
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.MutableContextWrapper
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import app.signsetu.data.content.Clip
import app.signsetu.data.content.Gesture
import app.signsetu.data.content.QuestionKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import java.io.File
import java.util.concurrent.Executors

/** Which part of the character a view frames: to the hips, or the head alone. */
enum class AvatarView(val js: String) { Body("body"), Head("head") }

/** Width over height of the body view; callers size the avatar with it. */
const val AVATAR_ASPECT = 220f / 258f

/** The 3D character (assets/avatar). Plays [gesture], or [clip] when given, each time [playKey] changes; speed
 * below 1 plays slowly; [atSeconds] holds one moment. With [idle] the character breathes and blinks. */
@Composable
internal fun VrmAvatar(
    gesture: Gesture?,
    playKey: Any?,
    modifier: Modifier = Modifier,
    speed: Float = 1f,
    idle: Boolean = true,
    atSeconds: Float? = null,
    glance: Boolean = false,
    view: AvatarView = AvatarView.Body,
    question: QuestionKind? = null,
    negated: Boolean = false,
    clip: Clip? = null,
    onFinished: () -> Unit = {},
    /** Once the model has loaded and can be shown. */
    onReady: () -> Unit = {},
) {
    val lease = remember { AvatarLease() }
    val finished by rememberUpdatedState(onFinished)
    val readySink by rememberUpdatedState(onReady)
    val wanted by rememberUpdatedState(playKey)
    DisposableEffect(lease) {
        // A motion that ends after the screen asked for the next one is not reported: it would cancel the next before it plays.
        lease.onFinished = { if (lease.sentKey == wanted) finished() }
        lease.onReady = { readySink() }
        onDispose { AvatarViews.release(lease) }
    }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val key = if (size == IntSize.Zero) null else AvatarSnapshots.key(view, size.width, size.height)
    lease.snapshotKey = key
    // A held moment or a recorded clip is not the resting character a stand-in should show.
    lease.snapshotOk = atSeconds == null && clip == null
    LaunchedEffect(view) { AvatarViews.send(lease, "view", "signsetu.view('${view.js}')") }
    // Breathing and glancing change as the person starts and stops signing; that must not restart the signs.
    LaunchedEffect(idle, glance) { AvatarViews.send(lease, "mode", "signsetu.mode({\"idle\": $idle, \"glance\": $glance})") }
    LaunchedEffect(playKey, gesture, clip, speed, atSeconds, question, negated) {
        val token = AvatarViews.nextToken(lease)
        lease.sentKey = playKey
        AvatarViews.send(
            lease, "motion",
            if (clip != null) {
                // Tens of thousands of numbers: written off the main thread, so a sentence starts without a stutter.
                withContext(Dispatchers.Default) { clipCommand(clip, token) }
            } else {
                "signsetu.play(${buildJsonObject {
                    put("keys", json.encodeToJsonElement(gesture?.keys.orEmpty()))
                    put("speed", speed)
                    atSeconds?.let { put("at", it) }
                    put("idle", idle)
                    put("glance", glance)
                    question?.let { put("question", it.name) }
                    if (negated) put("negated", true)
                    put("token", token)
                }})"
            },
        )
    }
    val context = LocalContext.current
    // The first character of the process waits for its screen to be drawn; later ones take the warm view at once.
    var build by remember { mutableStateOf(AvatarViews.isWarm) }
    LaunchedEffect(Unit) { if (!build) { AvatarViews.awaitCalm(context); build = true } }
    Box(modifier.onSizeChanged { size = it }) {
        // The last drawn character stands in until the live one paints here: no blank band, no second renderer.
        val shot = key?.let { AvatarSnapshots.get(context, it) }
        if (!lease.live && shot != null) Image(shot, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        if (build) AndroidView(
            factory = { c -> FrameLayout(c).also { AvatarViews.acquire(c, lease, it) } },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private val json = Json { encodeDefaults = false }

/** The page's command for a recorded sentence. */
internal fun clipCommand(clip: Clip, token: Int): String = buildString {
    fun rows(rows: List<FloatArray>) {
        append('[')
        rows.forEachIndexed { i, row ->
            if (i > 0) append(',')
            append('[')
            row.forEachIndexed { k, v -> if (k > 0) append(','); append(v) }
            append(']')
        }
        append(']')
    }
    append("signsetu.clip({\"frames\":")
    rows(clip.frames)
    if (clip.face.isNotEmpty()) { append(",\"face\":"); rows(clip.face) }
    append(",\"fps\":").append(clip.fps).append(",\"token\":").append(token).append("})")
}

/** One screen's hold on the character: its frame, its latest commands and its callbacks. */
internal class AvatarLease {
    var container: FrameLayout? = null
    /** Latest command of each kind, replayed when this screen gets the character back. */
    val commands = linkedMapOf<String, String>()
    var token = 0
    var motionDone = false
    /** The play key of the motion last sent. */
    var sentKey: Any? = null
    var onFinished: () -> Unit = {}
    var onReady: () -> Unit = {}
    var snapshotKey: String? = null
    var snapshotOk = true
    /** The character is drawn live in this screen's frame. */
    var live by mutableStateOf(false)
}

/** The one 3D view of the process. The model loads once; the view moves to whichever screen showed it last, and a
 * screen underneath gets it back when the one on top goes. Screens without it show their cached picture. */
object AvatarViews {
    private var web: AvatarWebView? = null
    private val leases = ArrayList<AvatarLease>()
    private var tokens = 0
    private var trimHooked = false
    private val main = Handler(Looper.getMainLooper())

    private val top get() = leases.lastOrNull()

    internal fun acquire(context: Context, lease: AvatarLease, container: FrameLayout) {
        lease.container = container
        leases.remove(lease)
        leases.add(lease)
        val view = ensure(context)
        (view.context as MutableContextWrapper).baseContext = context
        attach(view, lease)
    }

    internal fun release(lease: AvatarLease) {
        val wasTop = top === lease
        leases.remove(lease)
        lease.live = false
        lease.container?.removeAllViews()
        lease.container = null
        val view = web ?: return
        if (!wasTop) return
        val next = top
        if (next != null) { attach(view, next); return }
        (view.parent as? ViewGroup)?.removeView(view)
        view.onPause()
        (view.context as MutableContextWrapper).baseContext = view.context.applicationContext
        if (AvatarRenderer.vrmFailed.value || AvatarRenderer.style.value != AvatarStyle.AUTO) drop()
    }

    internal fun nextToken(lease: AvatarLease): Int {
        lease.token = ++tokens
        lease.motionDone = false
        return lease.token
    }

    /** The last motion command of any screen, so a device test can tell what the character was told to sign. */
    @Volatile internal var lastMotion: String? = null
        private set

    internal fun send(lease: AvatarLease, kind: String, js: String) {
        lease.commands[kind] = js
        if (kind == "motion") lastMotion = js
        if (top === lease) web?.run(js)
    }

    private fun attach(view: AvatarWebView, lease: AvatarLease) {
        leases.forEach { if (it !== lease) it.live = false }
        (view.parent as? ViewGroup)?.removeView(view)
        lease.container?.addView(view)
        view.onResume()
        // A finished sign is not played again on return: the character goes back to rest instead. The mode goes last
        // because a new motion resets breathing and glancing.
        for (kind in listOf("view", "motion", "mode")) {
            val js = lease.commands[kind] ?: continue
            view.run(if (kind == "motion" && lease.motionDone) "signsetu.play({\"keys\": []})" else js)
        }
        if (view.isReady) shown(view, lease)
    }

    /** The model is on screen in [lease]'s frame. */
    private fun shown(view: AvatarWebView, lease: AvatarLease) {
        lease.live = true
        lease.onReady()
        val key = lease.snapshotKey
        if (key != null && lease.snapshotOk && !AvatarSnapshots.has(view.context, key)) view.run("signsetu.snapshot('$key')")
    }

    private fun ensure(context: Context): AvatarWebView {
        web?.let { return it }
        hookTrim(context)
        val view = AvatarWebView(
            MutableContextWrapper(context),
            onReady = { v -> top?.let { shown(v, it) } },
            onFinished = { t -> top?.takeIf { it.token == t }?.let { it.motionDone = true; it.onFinished() } },
        )
        web = view
        // A phone whose WebView never draws the model gets the drawn character from then on. Wall time, off the
        // frame clock: a test clock that skips ahead must not count as a model that failed to load.
        main.postDelayed({
            if (web === view && !view.isReady) {
                android.util.Log.w("Avatar", "the model did not load in $VRM_READY_MS ms; drawing the character")
                AvatarRenderer.vrmFailed.value = true
            }
        }, VRM_READY_MS)
        return view
    }

    internal val isWarm get() = web != null

    /** Returns once the screen has drawn and the WebView's own code is in memory, which leaves the main thread only
     * the view itself to build. */
    suspend fun awaitCalm(context: Context) {
        if (web != null) return
        withFrameNanos { }
        withFrameNanos { }
        delay(CALM_MS)
        if (AvatarRenderer.style.value != AvatarStyle.AUTO || AvatarRenderer.vrmFailed.value) return
        val app = context.applicationContext
        withContext(Dispatchers.IO) { runCatching { WebSettings.getDefaultUserAgent(app) } }
    }

    private const val CALM_MS = 300L

    /** Starts the model loading before any screen asks for it, so the first character is drawn sooner. */
    fun prewarm(context: Context) {
        if (web != null || AvatarRenderer.vrmFailed.value) return
        ensure(context.applicationContext)
    }

    private fun hookTrim(context: Context) {
        if (trimHooked) return
        trimHooked = true
        context.applicationContext.registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                // Kept through the app going to the background; dropped only when the phone is short of memory.
                @Suppress("DEPRECATION")
                if (level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) drop()
            }
            override fun onConfigurationChanged(newConfig: Configuration) {}
            @Deprecated("Deprecated in Java")
            override fun onLowMemory() = drop()
        })
    }

    /** Frees the view when no screen shows it: memory is short, the renderer failed, or another style was chosen. */
    fun drop() {
        if (leases.isNotEmpty()) return
        web?.destroy()
        web = null
    }

    internal fun crashed(view: AvatarWebView) {
        if (web !== view) return
        AvatarRenderer.vrmFailed.value = true
        leases.forEach { it.live = false }
        (view.parent as? ViewGroup)?.removeView(view)
        web = null
        view.destroy()
    }
}

/** Pictures of the drawn character per frame size, kept on disk so the next launch shows one at once. */
object AvatarSnapshots {
    private val pictures = mutableStateMapOf<String, ImageBitmap>()
    private val io = Executors.newSingleThreadExecutor()
    @Volatile private var loaded = false

    fun key(view: AvatarView, width: Int, height: Int) = "${view.js}_${width}x$height"

    /** True when any picture of [view] is kept, so a screen can skip its own stand-in. */
    fun has(view: AvatarView) = pictures.keys.any { it.startsWith("${view.js}_") } || dir?.list()?.any { it.startsWith("${view.js}_") } == true

    internal fun has(context: Context, key: String) = key in pictures || file(context, key).exists()

    /** The largest kept picture of [view], for a screen that shows the character before its frame is measured. */
    fun largest(view: AvatarView): ImageBitmap? =
        pictures.entries.filter { it.key.startsWith("${view.js}_") }.maxByOrNull { it.value.width * it.value.height }?.value

    /** Reads the kept pictures off the main thread at process start. */
    fun preload(context: Context) {
        val app = context.applicationContext
        io.execute {
            val folder = folder(app)
            // Pictures from an older build may show an older model.
            app.cacheDir.listFiles { f -> f.isDirectory && f.name.startsWith("avatar-") && f != folder }?.forEach { it.deleteRecursively() }
            val read = folder.listFiles()?.mapNotNull { f -> decode(f)?.let { f.nameWithoutExtension to it } }.orEmpty()
            main.post { read.forEach { (k, v) -> pictures.putIfAbsent(k, v) }; loaded = true }
        }
    }

    internal fun get(context: Context, key: String): ImageBitmap? {
        pictures[key]?.let { return it }
        // Asked before the start-up read finished: one small picture is read here rather than drawing nothing.
        // Kept outside the state map, which must not be written while composing.
        if (loaded) return null
        early[key]?.let { return it }
        val f = file(context, key)
        return if (f.exists()) decode(f)?.also { early[key] = it } else null
    }

    private val early = HashMap<String, ImageBitmap>()

    internal fun save(context: Context, key: String, dataUrl: String) {
        val app = context.applicationContext
        io.execute {
            val bytes = runCatching { Base64.decode(dataUrl.substringAfter(','), Base64.DEFAULT) }.getOrNull() ?: return@execute
            val f = file(app, key)
            runCatching { f.parentFile?.mkdirs(); f.writeBytes(bytes) }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() ?: return@execute
            main.post { pictures[key] = bitmap }
        }
    }

    private val main = Handler(Looper.getMainLooper())
    @Volatile private var dir: File? = null

    private fun folder(context: Context): File =
        dir ?: File(context.cacheDir, "avatar-${context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime}").also { dir = it }

    private fun file(context: Context, key: String) = File(folder(context.applicationContext), "$key.png")

    private fun decode(f: File) = runCatching { BitmapFactory.decodeFile(f.path)?.asImageBitmap() }.getOrNull()
}

/** Serves only assets/avatar to its page and runs commands once the model has loaded. */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
internal class AvatarWebView(
    context: Context,
    private val onReady: (AvatarWebView) -> Unit,
    private val onFinished: (Int) -> Unit,
) : WebView(context) {
    private var ready = false
    val isReady get() = ready
    private var pending = linkedMapOf<String, String>()

    init {
        // Compose sizes the view; a wrap_content WebView lays its page out at zero height.
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        setBackgroundColor(Color.TRANSPARENT)
        settings.javaScriptEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        addJavascriptInterface(Bridge(), "Android")
        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
                val path = request.url.path.orEmpty().removePrefix("/")
                // Nothing leaves the phone: a request for anything but the avatar's own files gets a 404.
                if (request.url.host != HOST || !path.startsWith("avatar/") || ".." in path) return NOT_FOUND()
                val type = when (path.substringAfterLast('.')) {
                    "html" -> "text/html"
                    "js" -> "text/javascript"
                    else -> "application/octet-stream"
                }
                return runCatching { WebResourceResponse(type, "utf-8", context.assets.open(path)) }.getOrElse { NOT_FOUND() }
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

            // A crashed or reclaimed renderer must not take the app with it; the drawn character takes over.
            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                AvatarViews.crashed(this@AvatarWebView)
                return true
            }
        }
        loadUrl("https://$HOST/avatar/index.html")
    }

    /** Commands of one kind replace each other while the model loads; only the latest matters. */
    fun run(js: String) {
        if (ready) evaluateJavascript(js, null) else pending[js.substringBefore('(')] = js
    }

    private inner class Bridge {
        @JavascriptInterface
        fun ready() = post {
            ready = true
            pending.values.forEach { evaluateJavascript(it, null) }
            pending.clear()
            onReady(this@AvatarWebView)
        }

        @JavascriptInterface
        fun finished(done: Int) = post { onFinished(done) }

        @JavascriptInterface
        fun snapshot(key: String, url: String) {
            if (key.matches(Regex("[a-z]+_\\d+x\\d+"))) AvatarSnapshots.save(context, key, url)
        }
    }

    private companion object {
        const val HOST = "appassets.androidplatform.net"
        @Suppress("FunctionName")
        fun NOT_FOUND() = WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), null)
    }
}

/** Seconds the character takes from rest into a gesture, as LEAD_IN in avatar/src/rig.ts. */
const val LEAD_IN = 0.35f

/** Seconds the character takes from a gesture's last key back to rest, as LEAD_OUT in avatar/src/rig.ts. */
const val LEAD_OUT = 0.45f
