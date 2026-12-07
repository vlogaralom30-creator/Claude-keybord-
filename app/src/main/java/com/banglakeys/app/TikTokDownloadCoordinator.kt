package com.banglakeys.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Central coordinator syncing TikTok link detection, async short-title enrichment,
 * background HD/photo downloading, live 0–100% progress, Copypad card states,
 * the Above-Keys Banner, and EMO's keyboard progress board.
 */
object TikTokDownloadCoordinator {

    sealed class DownloadStatus {
        object Idle : DownloadStatus()
        data class Resolving(val shortTitle: String) : DownloadStatus()
        data class Downloading(
            val percent: Int,
            val currentItem: Int,
            val totalItems: Int,
            val shortTitle: String,
            val isPhoto: Boolean,
        ) : DownloadStatus()
        data class Completed(
            val shortTitle: String,
            val savedUriString: String,
            val mediaCount: Int,
            val isVideo: Boolean,
        ) : DownloadStatus()
        data class Failed(
            val shortTitle: String,
            val reason: String,
        ) : DownloadStatus()
    }

    data class EntryState(
        val key: String,
        val rawUrl: String,
        val shortTitle: String,
        val kind: TikTokMediaKind,
        val status: DownloadStatus = DownloadStatus.Idle,
    )

    data class BannerSuggestion(
        val id: Long,
        val key: String,
        val rawUrl: String,
        val shortTitle: String,
        val kind: TikTokMediaKind,
        val status: DownloadStatus,
        val expiresAtMs: Long,
    )

    private const val PREF_CACHE = "bk_tiktok_cache"
    private const val KEY_META_MAP = "meta_json"
    private const val MAX_CACHE_ENTRIES = 60
    const val BANNER_TTL_MS = 18_000L
    const val DONE_BANNER_TTL_MS = 5_000L

    private val bannerIdGen = AtomicLong(0L)
    private var ioScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    internal var repository: TikTokMediaRepository = TikTokMediaRepository()

    @Volatile
    private var cacheLoaded = false
    private val persistedMeta = ConcurrentHashMap<String, Pair<String, TikTokMediaKind>>()
    private val activeDownloadJobs = ConcurrentHashMap<String, Job>()
    private val resolvingTitleKeys = ConcurrentHashMap.newKeySet<String>()
    private val dismissedBannerKeys = ConcurrentHashMap.newKeySet<String>()

    private val _states = MutableStateFlow<Map<String, EntryState>>(emptyMap())
    val states: StateFlow<Map<String, EntryState>> = _states.asStateFlow()

    private val _activeBanner = MutableStateFlow<BannerSuggestion?>(null)
    val activeBanner: StateFlow<BannerSuggestion?> = _activeBanner.asStateFlow()

    @Volatile
    private var lastClipboardInspectedKey: String = ""

    @Volatile
    var lastSavedMediaUri: String? = null
        private set

    @Volatile
    var lastSavedIsVideo: Boolean = true
        private set

    fun entryForText(rawText: String?): EntryState? {
        val url = TikTokLinkDetector.extractUrl(rawText) ?: return null
        val key = TikTokLinkDetector.normalizeUrl(url)
        return _states.value[key] ?: persistedMeta[key]?.let { (title, kind) ->
            EntryState(
                key = key,
                rawUrl = url,
                shortTitle = title,
                kind = kind,
                status = DownloadStatus.Idle,
            )
        }
    }

    fun activeBannerIfValid(nowMs: Long = System.currentTimeMillis()): BannerSuggestion? {
        val current = _activeBanner.value ?: return null
        val isActiveTransfer = current.status is DownloadStatus.Resolving ||
            current.status is DownloadStatus.Downloading
        if (!isActiveTransfer && nowMs >= current.expiresAtMs) {
            _activeBanner.value = null
            return null
        }
        return current
    }

    /**
     * Inspects clipboard text for a TikTok link. If found, shows the Above-Keys download banner
     * (unless dismissed for this key on non-forced checks) and resolves its short title async.
     * Returns true if rawText contained a TikTok link.
     */
    fun onClipboardTextDetected(
        context: Context,
        rawText: String?,
        force: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val url = TikTokLinkDetector.extractUrl(rawText) ?: return false
        val appCtx = context.applicationContext
        ensureCacheLoaded(appCtx)

        val key = TikTokLinkDetector.normalizeUrl(url)
        val existing = _states.value[key]
        val cached = persistedMeta[key]
        val shortTitle = existing?.shortTitle
            ?: cached?.first
            ?: TikTokLinkDetector.extractFallbackTitle(url)
        val kind = existing?.kind
            ?: cached?.second
            ?: TikTokLinkDetector.inferKind(url)
        val status = existing?.status ?: DownloadStatus.Idle

        upsertEntry(
            EntryState(
                key = key,
                rawUrl = url,
                shortTitle = shortTitle,
                kind = kind,
                status = status,
            )
        )

        if (!force && lastClipboardInspectedKey == key && key in dismissedBannerKeys) {
            resolveTitleAsyncIfNeeded(appCtx, key, url)
            return true
        }
        if (force) {
            dismissedBannerKeys.remove(key)
        }
        lastClipboardInspectedKey = key

        val alreadySaved = status is DownloadStatus.Completed
        val suppressBannerForSameCompleted = !force && alreadySaved && key in dismissedBannerKeys
        if (!suppressBannerForSameCompleted && key !in dismissedBannerKeys) {
            _activeBanner.value = BannerSuggestion(
                id = bannerIdGen.incrementAndGet(),
                key = key,
                rawUrl = url,
                shortTitle = shortTitle,
                kind = kind,
                status = status,
                expiresAtMs = nowMs + BANNER_TTL_MS,
            )
        }

        resolveTitleAsyncIfNeeded(appCtx, key, url)
        return true
    }

    /**
     * Warm-loads persisted short titles & asynchronously resolves any uncached TikTok links in Copypad.
     */
    fun prefetchTitlesFor(context: Context, texts: List<String>) {
        val appCtx = context.applicationContext
        ensureCacheLoaded(appCtx)
        for (raw in texts) {
            val url = TikTokLinkDetector.extractUrl(raw) ?: continue
            val key = TikTokLinkDetector.normalizeUrl(url)
            val cached = persistedMeta[key]
            val existing = _states.value[key]
            if (existing == null) {
                upsertEntry(
                    EntryState(
                        key = key,
                        rawUrl = url,
                        shortTitle = cached?.first ?: TikTokLinkDetector.extractFallbackTitle(url),
                        kind = cached?.second ?: TikTokLinkDetector.inferKind(url),
                        status = DownloadStatus.Idle,
                    )
                )
            }
            if (cached == null) {
                resolveTitleAsyncIfNeeded(appCtx, key, url)
            }
        }
    }

    fun startDownload(context: Context, rawText: String) {
        val url = TikTokLinkDetector.extractUrl(rawText) ?: return
        val appCtx = context.applicationContext
        ensureCacheLoaded(appCtx)

        val key = TikTokLinkDetector.normalizeUrl(url)
        val existingJob = activeDownloadJobs[key]
        if (existingJob?.isActive == true) return

        val cur = _states.value[key]
        val initialTitle = cur?.shortTitle
            ?: persistedMeta[key]?.first
            ?: TikTokLinkDetector.extractFallbackTitle(url)
        val initialKind = cur?.kind
            ?: persistedMeta[key]?.second
            ?: TikTokLinkDetector.inferKind(url)

        val resolvingStatus = DownloadStatus.Resolving(initialTitle)
        updateEntryAndBanner(
            key = key,
            rawUrl = url,
            shortTitle = initialTitle,
            kind = initialKind,
            status = resolvingStatus,
        )
        EmoKeyboardCoachHub.reportTikTokProgress(
            percent = 0,
            shortTitle = initialTitle,
            isPhoto = initialKind == TikTokMediaKind.PHOTO_SLIDESHOW,
        )

        val job = ioScope.launch {
            try {
                val resolved = repository.resolveDownloadableMedia(url)
                    ?: throw IllegalStateException("Could not load TikTok video or photos")

                val shortTitle = resolved.shortTitle.ifBlank { initialTitle }
                val kind = if (resolved.kind != TikTokMediaKind.UNKNOWN) resolved.kind else initialKind
                saveMetaToCache(appCtx, key, shortTitle, kind)

                val isPhoto = kind == TikTokMediaKind.PHOTO_SLIDESHOW || resolved.photoUrls.isNotEmpty()
                val startDlStatus = DownloadStatus.Downloading(
                    percent = 1,
                    currentItem = 1,
                    totalItems = resolved.photoUrls.size.coerceAtLeast(1),
                    shortTitle = shortTitle,
                    isPhoto = isPhoto,
                )
                updateEntryAndBanner(key, url, shortTitle, kind, startDlStatus)
                EmoKeyboardCoachHub.reportTikTokProgress(1, shortTitle, isPhoto)

                var lastUiPct = -1
                var lastUiItem = -1
                var lastUiUpdateMs = 0L

                val result = repository.downloadToGallery(appCtx, resolved) { pct, curItem, totalItems ->
                    val now = System.currentTimeMillis()
                    val shouldEmit = pct == 100 ||
                        curItem != lastUiItem ||
                        (pct - lastUiPct >= 2 && now - lastUiUpdateMs >= 80L) ||
                        lastUiPct < 0
                    if (shouldEmit) {
                        lastUiPct = pct
                        lastUiItem = curItem
                        lastUiUpdateMs = now
                        val dlStatus = DownloadStatus.Downloading(
                            percent = pct,
                            currentItem = curItem,
                            totalItems = totalItems,
                            shortTitle = shortTitle,
                            isPhoto = !resolved.photoUrls.isEmpty(),
                        )
                        updateEntryAndBanner(key, url, shortTitle, kind, dlStatus)
                        EmoKeyboardCoachHub.reportTikTokProgress(
                            percent = pct,
                            shortTitle = shortTitle,
                            isPhoto = !resolved.photoUrls.isEmpty(),
                        )
                    }
                }

                lastSavedMediaUri = result.primaryUriString
                lastSavedIsVideo = result.isVideo
                val doneStatus = DownloadStatus.Completed(
                    shortTitle = shortTitle,
                    savedUriString = result.primaryUriString,
                    mediaCount = result.mediaCount,
                    isVideo = result.isVideo,
                )
                updateEntryAndBanner(
                    key = key,
                    rawUrl = url,
                    shortTitle = shortTitle,
                    kind = if (result.isVideo) TikTokMediaKind.VIDEO else TikTokMediaKind.PHOTO_SLIDESHOW,
                    status = doneStatus,
                    bannerTtlMs = DONE_BANNER_TTL_MS,
                )
                EmoKeyboardCoachHub.reportTikTokSaved(
                    shortTitle = shortTitle,
                    isVideo = result.isVideo,
                    mediaCount = result.mediaCount,
                )
            } catch (ce: CancellationException) {
                val restoredTitle = _states.value[key]?.shortTitle ?: initialTitle
                val restoredKind = _states.value[key]?.kind ?: initialKind
                updateEntryAndBanner(key, url, restoredTitle, restoredKind, DownloadStatus.Idle)
                EmoKeyboardCoachHub.clearTikTokProgress()
                throw ce
            } catch (t: Throwable) {
                val failedTitle = _states.value[key]?.shortTitle ?: initialTitle
                val failedKind = _states.value[key]?.kind ?: initialKind
                val msg = t.message?.take(64)?.takeIf { it.isNotBlank() } ?: "Connection failed"
                updateEntryAndBanner(
                    key = key,
                    rawUrl = url,
                    shortTitle = failedTitle,
                    kind = failedKind,
                    status = DownloadStatus.Failed(failedTitle, msg),
                    bannerTtlMs = DONE_BANNER_TTL_MS,
                )
                EmoKeyboardCoachHub.reportTikTokError(
                    detailEn = msg,
                    detailBn = "নেট বা লিংক পরীক্ষা করুন",
                )
            } finally {
                activeDownloadJobs.remove(key)
            }
        }
        activeDownloadJobs[key] = job
    }

    fun cancelDownload(rawOrKey: String) {
        val url = TikTokLinkDetector.extractUrl(rawOrKey)
        val key = if (url != null) TikTokLinkDetector.normalizeUrl(url) else rawOrKey
        activeDownloadJobs.remove(key)?.cancel()
        val existing = _states.value[key] ?: return
        updateEntryAndBanner(
            key = key,
            rawUrl = existing.rawUrl,
            shortTitle = existing.shortTitle,
            kind = existing.kind,
            status = DownloadStatus.Idle,
        )
        EmoKeyboardCoachHub.clearTikTokProgress()
    }

    fun dismissBanner(key: String? = null) {
        val targetKey = key ?: _activeBanner.value?.key
        if (!targetKey.isNullOrBlank()) {
            dismissedBannerKeys.add(targetKey)
        }
        _activeBanner.value = null
    }

    fun openSavedMedia(context: Context, uriString: String? = lastSavedMediaUri, isVideo: Boolean = lastSavedIsVideo) {
        val raw = uriString?.takeIf { it.isNotBlank() } ?: return
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(raw), if (isVideo) "video/*" else "image/*")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val opened = runCatching { context.startActivity(intent) }.isSuccess
        if (!opened) {
            Toast.makeText(
                context,
                AppLocale.pick(
                    context,
                    "Saved inside Phone Gallery → EmoKeys TikTok",
                    "ফোনের গ্যালারি → EmoKeys TikTok ফোল্ডারে সেভ হয়েছে",
                ),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    private fun resolveTitleAsyncIfNeeded(appCtx: Context, key: String, url: String) {
        if (persistedMeta.containsKey(key)) return
        if (!resolvingTitleKeys.add(key)) return

        ioScope.launch {
            try {
                val resolved = repository.resolveQuickMetadata(url) ?: return@launch
                saveMetaToCache(appCtx, key, resolved.shortTitle, resolved.kind)
                val existing = _states.value[key]
                val nextStatus = existing?.status ?: DownloadStatus.Idle
                upsertEntry(
                    EntryState(
                        key = key,
                        rawUrl = url,
                        shortTitle = resolved.shortTitle,
                        kind = if (resolved.kind != TikTokMediaKind.UNKNOWN) {
                            resolved.kind
                        } else {
                            existing?.kind ?: TikTokMediaKind.UNKNOWN
                        },
                        status = nextStatus,
                    )
                )
                val banner = _activeBanner.value
                if (banner != null && banner.key == key) {
                    _activeBanner.value = banner.copy(
                        shortTitle = resolved.shortTitle,
                        kind = if (resolved.kind != TikTokMediaKind.UNKNOWN) resolved.kind else banner.kind,
                    )
                }
            } finally {
                resolvingTitleKeys.remove(key)
            }
        }
    }

    private fun upsertEntry(entry: EntryState) {
        _states.update { map ->
            map + (entry.key to entry)
        }
    }

    private fun updateEntryAndBanner(
        key: String,
        rawUrl: String,
        shortTitle: String,
        kind: TikTokMediaKind,
        status: DownloadStatus,
        bannerTtlMs: Long = BANNER_TTL_MS,
    ) {
        upsertEntry(
            EntryState(
                key = key,
                rawUrl = rawUrl,
                shortTitle = shortTitle,
                kind = kind,
                status = status,
            )
        )
        val banner = _activeBanner.value
        val shouldUpdateBanner = banner?.key == key ||
            status is DownloadStatus.Downloading ||
            status is DownloadStatus.Resolving
        if (shouldUpdateBanner) {
            _activeBanner.value = BannerSuggestion(
                id = if (banner?.key == key) banner.id else bannerIdGen.incrementAndGet(),
                key = key,
                rawUrl = rawUrl,
                shortTitle = shortTitle,
                kind = kind,
                status = status,
                expiresAtMs = System.currentTimeMillis() + bannerTtlMs,
            )
        }
    }

    private fun ensureCacheLoaded(context: Context) {
        if (cacheLoaded) return
        synchronized(this) {
            if (cacheLoaded) return
            runCatching {
                val raw = context.getSharedPreferences(PREF_CACHE, Context.MODE_PRIVATE)
                    .getString(KEY_META_MAP, null)
                if (!raw.isNullOrBlank()) {
                    val obj = JSONObject(raw)
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val item = obj.optJSONObject(k) ?: continue
                        val title = item.optString("title").trim()
                        val kindName = item.optString("kind").trim()
                        val kind = runCatching { TikTokMediaKind.valueOf(kindName) }
                            .getOrDefault(TikTokMediaKind.UNKNOWN)
                        if (title.isNotEmpty()) {
                            persistedMeta[k] = title to kind
                        }
                    }
                }
            }
            cacheLoaded = true
        }
    }

    private fun saveMetaToCache(
        context: Context,
        key: String,
        shortTitle: String,
        kind: TikTokMediaKind,
    ) {
        persistedMeta[key] = shortTitle to kind
        runCatching {
            val entries = persistedMeta.entries.toList().takeLast(MAX_CACHE_ENTRIES)
            val root = JSONObject()
            for ((k, v) in entries) {
                root.put(
                    k,
                    JSONObject()
                        .put("title", v.first)
                        .put("kind", v.second.name),
                )
            }
            context.getSharedPreferences(PREF_CACHE, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_META_MAP, root.toString())
                .apply()
        }
    }

    internal fun resetForTest(
        customRepo: TikTokMediaRepository = TikTokMediaRepository(),
        dispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    ) {
        activeDownloadJobs.values.forEach { it.cancel() }
        activeDownloadJobs.clear()
        resolvingTitleKeys.clear()
        dismissedBannerKeys.clear()
        persistedMeta.clear()
        cacheLoaded = false
        lastClipboardInspectedKey = ""
        lastSavedMediaUri = null
        lastSavedIsVideo = true
        repository = customRepo
        ioScope = CoroutineScope(SupervisorJob() + dispatcher)
        _states.value = emptyMap()
        _activeBanner.value = null
    }
}
