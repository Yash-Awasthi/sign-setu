package app.signsetu

import app.signsetu.data.settings.AppSettings
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.CompletableDeferred
import app.signsetu.assistant.ModelStore
import app.signsetu.assistant.Assistant
import app.signsetu.assistant.OnlineAssistant
import app.signsetu.assistant.Direct
import app.signsetu.gloss.Contributions
import app.signsetu.net.KeystoreVault
import app.signsetu.net.UrlHttp
import app.signsetu.net.isOnline
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.os.Build
import android.util.Log
import net.zetetic.database.sqlcipher.SQLiteNotADatabaseException
import android.os.SystemClock
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import app.signsetu.data.content.ContentRepository
import app.signsetu.data.session.DatabaseKey
import app.signsetu.data.session.DeviceSeal
import app.signsetu.net.BrainClient
import app.signsetu.net.IrohBrain
import app.signsetu.data.session.RetentionJob
import app.signsetu.data.session.SessionDatabase
import app.signsetu.data.session.SessionRepository
import app.signsetu.data.session.LocalRetention
import app.signsetu.data.session.Provenance
import app.signsetu.data.settings.SettingsStore
import app.signsetu.camera.LandmarkTracker
import app.signsetu.camera.LandmarkTrackers
import app.signsetu.data.content.SignLanguage
import app.signsetu.sign.SignReader
import app.signsetu.sign.SignReaders
import app.signsetu.export.SessionReport
import app.signsetu.export.ExportSweeper
import app.signsetu.export.FileExportStore
import app.signsetu.export.MediaStoreExportStore
import app.signsetu.gloss.DebugRecorder
import app.signsetu.pair.ByeReason
import app.signsetu.pair.Identity
import app.signsetu.pair.LinkRole
import app.signsetu.pair.LinkState
import app.signsetu.pair.Peer
import app.signsetu.pair.StageLink
import app.signsetu.pair.StageTransport
import app.signsetu.pair.StageTransports
import app.signsetu.ui.components.OfficerAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import androidx.core.content.edit

class SignSetuApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        app.signsetu.ui.avatar.AvatarSnapshots.preload(this)
        // iroh reads network state through the app's context; nothing connects until a brain is paired by ticket.
        app.signsetu.net.IrohBrain.init(this)
        // Debug builds record sign windows for the evaluation set (docs/15-gloss-to-text.md); release builds never do.
        if (BuildConfig.DEBUG) app.signsetu.gloss.DebugRecorder.dir = app.signsetu.gloss.DebugRecorder.folder(this)
        container = AppContainer(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(container)
        RetentionJob.schedule(this)
    }
}

/** Manual wiring; the app is small enough not to need a DI framework. */
class AppContainer(private val app: Application) : DefaultLifecycleObserver, ComponentCallbacks2 {
    val content = ContentRepository(app.assets)
    val settings = SettingsStore(app)
    val report = SessionReport(app)
    val models = ModelStore(app)
    /** The optional sentence helper, imported separately from the assistant's model. */
    val sentenceModel = ModelStore(app, "sentence", ModelStore.KNOWN_SENTENCE_MODELS)
    /** The gateway enrolment token and the officer's own service key, held as fields so Clear all data can erase them. */
    private val gatewayVault = KeystoreVault(app)
    private val assistVault = KeystoreVault(app, "assist.bin", "signsetu.assist.key")
    val onlineAssistant = OnlineAssistant(
        { settings.current().onlineAssistant },
        BuildConfig.GATEWAY_URL,
        UrlHttp(),
        gatewayVault,
        Direct(BuildConfig.ASSIST_URL, BuildConfig.ASSIST_MODEL, ""),
        assistVault,
        online = { isOnline(app) },
        identifiers = { listOfNotNull(officerId.takeIf { it.isNotBlank() }, deviceKeyId) },
    )
    val assistant = Assistant(models, onlineAssistant)
    /** The station's local brain, when paired (Settings, Local AI brain). */
    val brain = BrainClient(KeystoreVault(app, "brain.bin", "signsetu.brain.key"))

    /** Landmark tracking, created per build type; without it the stage shows a plain mirror. */
    private val tracker = lazy { LandmarkTrackers.create(app) }
    val landmarkTracker: LandmarkTracker? by tracker
    private fun landmarkTrackerOrNull() = if (tracker.isInitialized()) tracker.value else null

    /** Reads isolated signs from landmarks; none until its model is present. The format 3 reader, checked by format 1,
     * where the language has one; debug builds run format 1 beside it in shadow mode. */
    private val signReaders = SignLanguage.entries.associateWith { lang ->
        lazy { SignReaders.create(app, lang, format3 = true, shadow = BuildConfig.DEBUG) }
    }
    val signReader: SignReader? get() = signReader(SignLanguage.ISL)
    fun signReader(lang: SignLanguage): SignReader? = signReaders.getValue(lang).value

    /** warn only; blocking would fail an officer in an emergency. */
    val deviceLooksRooted: Boolean by lazy {
        Build.TAGS?.contains("test-keys") == true ||
            listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su").any { File(it).exists() }
    }

    // The latest day this app has seen: turning the phone's date back does not make an old build young again.
    private val clock = app.getSharedPreferences("clock", android.content.Context.MODE_PRIVATE)

    // The latest day seen this run; the preference is only written when the day moves on, not on every composition.
    @Volatile private var seenDay = -1L

    val buildExpired: Boolean
        get() {
            val stored = clock.getLong("seen_day", 0L)
            val today = maxOf(LocalDate.now().toEpochDay(), stored)
            if (today != seenDay) {
                seenDay = today
                if (today > stored) clock.edit { putLong("seen_day", today) }
            }
            return buildExpired(today, BuildConfig.BUILD_EPOCH_DAY)
        }
    private val databaseKey = DatabaseKey(app)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    /** Signs recorded for training, uploaded only on the signer's opt-in. */
    val contributions = Contributions(File(app.filesDir, "contrib"), BuildConfig.GATEWAY_URL, UrlHttp(), KeystoreVault(app), { isOnline(app) }, scope)

    /** The officer's service number as last read from Settings; short enough to escape a digit rule, so masked by value. */
    @Volatile private var officerId = ""
    private val deviceKeyId: String? by lazy { DeviceSeal.fingerprint()?.take(16) }

    /** Settings held from process start, so the first frame and a recreated activity do not wait for the disk. */
    val settingsNow: StateFlow<AppSettings?> = settings.settings.stateIn(scope, SharingStarted.Eagerly, null)

    private val firstScreen = CompletableDeferred<Unit>()

    /** The first real screen has been drawn. */
    fun screenShown() { firstScreen.complete(Unit) }

    /** Heavy loading waits here so it does not take cores and storage from the first screen. A process that shows no
     * screen carries on after [FIRST_SCREEN_MS]. */
    suspend fun awaitFirstScreen() { withTimeoutOrNull(FIRST_SCREEN_MS) { firstScreen.await() } }

    private val warmStarted = AtomicBoolean(false)
    private val _warmDone = MutableStateFlow(false)
    /** True once the content bundle, the landmark model and every sign reader finished loading, or failed to. */
    val warmDone: StateFlow<Boolean> = _warmDone.asStateFlow()

    /** Loads what the first question needs ahead of it, once per process. A failed part stays lazy and is retried at its
     * first real use, as it was before. */
    fun warm() {
        if (!warmStarted.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) {
            try {
                runCatching { content.load() }
                awaitFirstScreen()
                runCatching { landmarkTracker?.warm() }
                runCatching { SignLanguage.entries.forEach { signReader(it) } }
            } finally {
                _warmDone.value = true
            }
        }
    }

    init {
        scope.launch(Dispatchers.IO) { settings.current().let { onlineAssistant.restoreCustom(it.devAiUrl, it.devAiModel); brain.setOn(it.stationLink) } }
        // The officer's choice of what goes to the station applies as soon as it changes in Settings.
        scope.launch {
            settings.settings.collect { s ->
                officerId = s.officerId
                brain.setAllowed(BrainClient.Feature.entries.filter { it == BrainClient.Feature.GLOSS || (if (it == BrainClient.Feature.PLAN) "llm" else it.key) !in s.stationOff }.toSet())
                // The store is the truth for the officer's switch too: Clear all data resets it, so a live client must
                // not keep sending. Only on a real change, because setOn restarts the heartbeat.
                if (brain.state.value.on != s.stationLink) brain.setOn(s.stationLink)
            }
        }
        onlineAssistant.station = { system, user, maxTokens, timeoutMs, names, details -> brain.chat(system, user, maxTokens, timeoutMs, names, details) }
        onlineAssistant.stationUp = { brain.can(BrainClient.Feature.LLM) }
        // A new default network (Wi-Fi to mobile data and back) gets a fresh iroh endpoint; the first one is not a change.
        runCatching {
            var last: android.net.Network? = null
            app.getSystemService(android.net.ConnectivityManager::class.java).registerDefaultNetworkCallback(object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    if (last != null && last != network) brain.networkChanged()
                    last = network
                }
            })
        }
        // A release build records nothing; a queue left by a debug install is discarded rather than sent. Both touch
        // files, so they start off the main thread; plaintext copies and local captures are swept with them.
        scope.launch(Dispatchers.IO) {
            awaitFirstScreen()
            contributions.restrictToDebug(BuildConfig.DEBUG)
            contributions.kick()
            sweepExports(settings.current().retentionHours)
            sweepLocalCaptures()
        }
        warm()
    }
    private var database: SessionDatabase? = null
    private var backgroundedAt = 0L

    private val _sessions = MutableStateFlow<SessionRepository?>(null)
    private val _keyReset = MutableStateFlow(false)
    /** True after stored sessions were lost because the screen lock changed; the officer is told once. */
    val keyReset: StateFlow<Boolean> = _keyReset.asStateFlow()
    fun acknowledgeKeyReset() { _keyReset.value = false }

    private val _keyUnbound = MutableStateFlow(false)
    /** True after an unlock on a phone with no secure lock screen: records are then not tied to unlocking it. */
    val keyUnbound: StateFlow<Boolean> = _keyUnbound.asStateFlow()
    fun acknowledgeKeyUnbound() { _keyUnbound.value = false; scope.launch { settings.setUnboundWarned() } }

    private val _downgraded = MutableStateFlow(false)
    /** True after stored sessions were reset because of a database downgrade; the officer is notified. */
    val downgraded: StateFlow<Boolean> = _downgraded.asStateFlow()
    fun acknowledgeDowngrade() { _downgraded.value = false }

    /** Null while the app is locked: no session data can be read without the officer's credential. */
    val sessions: StateFlow<SessionRepository?> = _sessions.asStateFlow()

    // One unlock at a time; a lock() while it runs bumps the epoch, and the unlock then closes what it opened.
    private val unlocking = Mutex()
    @Volatile private var epoch = 0

    /** Call right after a successful authentication prompt, while the Keystore key is usable. */
    suspend fun unlock() = unlocking.withLock {
        val started = epoch
        withContext(Dispatchers.IO) {
            if (_sessions.value != null) return@withContext
            val db = try {
                openDatabase()
            } catch (e: SQLiteNotADatabaseException) {
                // The file does not match the key (corrupted, or left from an older key): unreadable for good.
                databaseKey.destroy()
                openDatabase().also { _keyReset.value = true }
            }
            if (epoch != started) { db.close(); return@withContext }
            val repo = SessionRepository(
                db.dao(), onSessionStarted = { settings.setNewestSessionAt(it) },
                provenance = { provenance().line() }, signer = { line -> DeviceSeal.sign(line) },
                // Saved once, the training record and debug capture folders do not wait for the next start.
                onSessionEnded = { withContext(Dispatchers.IO) { sweepLocalCaptures() } },
            )
            repo.purgeExpired(settings.current().retentionHours)
            withContext(Dispatchers.Main) {
                if (epoch != started) { db.close(); return@withContext }
                database = db
                _sessions.value = repo
            }
            // A cached share copy is no longer needed once the app is locked; saved copies follow retention. The media
            // store is slow to ask, so the home does not wait for it.
            scope.launch { sweepExports(settings.current().retentionHours, cacheMaxAgeMs = 0) }
        }
    }

    private suspend fun openDatabase(): SessionDatabase = databaseKey.unwrap().use { unwrapped ->
        if (unwrapped.reset) _keyReset.value = true
        val warned = settings.current().unboundWarned
        if (databaseKey.unbound) {
            // Once per device: an officer without a lock screen is told, then not stopped at every launch.
            if (!warned) _keyUnbound.value = true
        } else if (warned) {
            // The phone has a lock screen again; losing it later is worth a fresh warning.
            settings.setUnboundWarned(false)
        }
        // SQLCipher keeps this array to key any later connection, so it gets its own copy; `use` then zeroes ours.
        SessionDatabase.open(app, unwrapped.key.copyOf(), onDestructiveMigration = { _downgraded.value = true }).also { db ->
            runCatching { db.openHelper.writableDatabase }.onFailure { db.close(); throw it }
        }
    }

    /** Opens the records while the first frame is still being drawn, when nothing has to be asked first. Called by the
     * activity only: a background job must never touch the key. A failure is left to the lock screen, which tries again. */
    fun openAhead() {
        scope.launch {
            val s = settings.current()
            if (s.firstRunDone && !s.appLock && !s.stageDevice) runCatching { unlock() }
        }
    }

    fun unlockAsync(onFailed: () -> Unit) {
        scope.launch { runCatching { unlock() }.onFailure { Log.w(TAG, "unlock failed", it); onFailed() } }
    }

    /** The second-screen transport; null when the device has no Bluetooth, and every entry point is then hidden. */
    val pairTransport: StageTransport? by lazy { StageTransports.create(app) }
    private val _link = MutableStateFlow<StageLink?>(null)
    /** At most one link: this phone as officer, or this device as the stage. Memory only. */
    val link: StateFlow<StageLink?> = _link.asStateFlow()
    // Link logic runs on one thread; its blocking reads and writes go to the IO dispatcher.
    private val linkScope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))

    private suspend fun identity() = Identity(BuildConfig.VERSION_CODE, content.load().manifestHash, "${Build.MANUFACTURER} ${Build.MODEL}")

    /** This device becomes the subject's screen; the session database is never opened here. */
    fun startStage() = scope.launch {
        val transport = pairTransport ?: return@launch
        endLink(ByeReason.CANCEL)
        _link.value = StageLink(LinkRole.STAGE, transport, identity(), linkScope).also { it.listen() }
    }

    /** Pairs with [peer], or resumes the link already pinned to it. */
    fun pairWith(peer: Peer) = scope.launch {
        val transport = pairTransport ?: return@launch
        val current = _link.value
        if (current?.role == LinkRole.OFFICER && current.state.value == LinkState.Lost && current.pinned == peer.id) {
            current.reconnect()
            return@launch
        }
        endLink(ByeReason.CANCEL)
        _link.value = StageLink(LinkRole.OFFICER, transport, identity(), linkScope).also {
            it.peerLabel = peer.label
            it.connect(peer.id)
        }
    }

    fun endLink(reason: String = ByeReason.END) {
        _link.value?.end(reason)
        _link.value = null
    }

    private val officerLink get() = _link.value?.takeIf { it.role == LinkRole.OFFICER }

    /** Main thread only. Screens still composed may write once more; the repository drops those writes. */
    fun lock() {
        epoch++
        OfficerAuth.reset()
        // The records were in use until now; the locked-time wipe counts retention from here.
        if (_sessions.value != null) scope.launch { settings.setNewestSessionAt(System.currentTimeMillis()) }
        _sessions.value?.closed = true
        _sessions.value = null
        officerLink?.let { endLink() }
        scope.launch { models.release() }
        // The raw station identity is not left in memory for the rest of the process; key() reads it back from the vault.
        scope.launch(Dispatchers.IO) { IrohBrain.dropKey() }
        landmarkTrackerOrNull()?.let { scope.launch(Dispatchers.Default) { it.close() } }
        val db = database
        database = null
        // Closed after the session screen has gone, so its last collectors do not query a closed file.
        scope.launch { delay(1_000); db?.close() }
    }

    /** The wipe in Settings. [credentials] also erases the gateway enrolment token, the officer's own service key and the
     * station pairing; the automatic retention wipe passes false, so it never forces the officer to enrol again. */
    fun clearAllData(credentials: Boolean = true) {
        val open = database
        lock()
        // Delete the file only once nothing has it open: an unlinked SQLite file stays readable until it is closed.
        runCatching { open?.close() }
        databaseKey.destroy()
        // A wipe destroys the key, so the next unlock may create an unbound one and must warn again.
        _keyUnbound.value = false
        SessionReport.exportsDir(app).deleteRecursively()
        // The stores outside the database are swept off the main thread; the saved Documents copies need MediaStore.
        val now = System.currentTimeMillis()
        scope.launch(Dispatchers.IO) {
            settings.clear()
            // After the settings store, so its collector cannot turn the station back on between the two clears.
            if (credentials) {
                gatewayVault.clear()
                assistVault.clear()
                onlineAssistant.clearCustom()
                brain.forget()
                // Last: the phone's own station identity goes too, so the station no longer knows the wiped phone.
                IrohBrain.forget()
            }
            ExportSweeper.sweep(MediaStoreExportStore(app), now, 0)
            contributions.discardAll()
            DebugRecorder.folder(app)?.let { LocalRetention.purgeAll(it) }
        }
    }

    /** Cached share PDFs live briefly; the saved Documents copies follow the session retention, and 0 keeps them. */
    private suspend fun sweepExports(retentionHours: Int, cacheMaxAgeMs: Long = ExportSweeper.CACHE_MAX_AGE_MS) =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            ExportSweeper.sweep(FileExportStore(SessionReport.exportsDir(app)), now, cacheMaxAgeMs)
            if (retentionHours > 0) {
                ExportSweeper.sweep(MediaStoreExportStore(app), now, retentionHours.toLong() * 3_600_000L)
            }
        }

    /** Training landmarks and debug captures sit outside the encrypted database, so retention has to reach them here. */
    private fun sweepLocalCaptures(nowMs: Long = System.currentTimeMillis()) {
        contributions.purgeExpired(nowMs)
        DebugRecorder.folder(app)?.let {
            // A release build over an old debug install clears the landmark captures it will never read.
            if (BuildConfig.DEBUG) LocalRetention.purge(it, nowMs, LocalRetention.DEBUG_RECORDING_MAX_AGE_MS)
            else LocalRetention.purgeAll(it)
        }
    }

    /** What every record says about the phone and the officer, as named fields; the same line is stored and exported. */
    private suspend fun provenance() = Provenance(
        app = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        content = contentHash(),
        deviceKey = deviceKeyId,
        officer = settings.current().officerId.takeIf { it.isNotBlank() },
    )

    private fun contentHash(): String = runCatching {
        app.assets.open("content/manifest.json").use {
            java.security.MessageDigest.getInstance("SHA-256").digest(it.readBytes()).toHexString().take(16)
        }
    }.getOrDefault("none")

    init {
        app.registerComponentCallbacks(this)
    }

    /** The assistant and the landmark graph are the largest buffers; both load again on next use. */
    @Suppress("DEPRECATION") // The trim levels still arrive on every API; Android has no replacement constants.
    override fun onTrimMemory(level: Int) {
        if (level < ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) return
        scope.launch { models.release() }
        landmarkTrackerOrNull()?.let { scope.launch(Dispatchers.Default) { it.close() } }
    }

    override fun onConfigurationChanged(newConfig: Configuration) = Unit

    @Deprecated("Deprecated in Java")
    override fun onLowMemory() = onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)

    override fun onStop(owner: LifecycleOwner) {
        backgroundedAt = SystemClock.elapsedRealtime()
        // The officer left the app: the stage covers its item until they are back.
        officerLink?.hold()
        brain.setForeground(false)
    }

    /** The officer's station switch: saved, and applied at once. */
    fun setStationLink(on: Boolean) {
        brain.setOn(on)
        scope.launch { settings.setStationLink(on) }
    }

    /** Set while a session screen is open: a trip to a video call and back does not lock the conversation. */
    @Volatile var inSession = false

    /** Idle sessions are purged row by row while the app is unlocked. While it is locked the database key cannot be
     * used, so the sweep can only wipe everything, and does so once even the latest session activity is past retention.
     * Runs at every return to the foreground and hourly from [RetentionJob]. */
    fun sweepRetention() = scope.launch {
        val current = settings.current()
        withContext(Dispatchers.IO) {
            sweepExports(current.retentionHours)
            sweepLocalCaptures()
        }
        sessions.value?.let { repo ->
            repo.purgeExpired(current.retentionHours)
            return@launch
        }
        if (allSessionsExpired(System.currentTimeMillis(), current.newestSessionAt, current.retentionHours)) {
            // lock() touches the link and the UI's state, which live on the main thread.
            withContext(Dispatchers.Main) { clearAllData(credentials = false) }
            settings.setNewestSessionAt(0L)
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        sweepRetention()
        val limit = if (inSession) RELOCK_IN_SESSION_MS else RELOCK_AFTER_MS
        if (backgroundedAt != 0L && SystemClock.elapsedRealtime() - backgroundedAt > limit) lock()
        officerLink?.unhold()
        brain.setForeground(true)
    }

    private companion object {
        const val FIRST_SCREEN_MS = 4_000L
        const val RELOCK_AFTER_MS = 5 * 60 * 1000L
        const val RELOCK_IN_SESSION_MS = 30 * 60 * 1000L
        const val TAG = "SignSetu"
    }
}
