package com.banglakeys.app

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local-First Typo Auto-Fix & Token-Saver Cache:
 *  - Fixes common Bangla, Banglish, and English misspellings instantly offline
 *    (e.g. Tmake -> Tomake, Bisas -> Bhisshas, Languge -> Language, সের -> স্যার, আমমু -> আম্মু).
 *  - Batches unverified learned words to Gemini once via Multi-Key Auto-Router, caches both
 *    corrections and verified-clean words locally, and repairs [Suggestions] in-place so future
 *    typing consumes ZERO Gemini tokens.
 */
object TypoFixStore {

    enum class FixSource {
        BUILTIN,
        GEMINI,
        MANUAL
    }

    data class TypoFixEntry(
        val wrong: String,
        val fixed: String,
        val isBangla: Boolean,
        val source: FixSource,
        val hits: Int = 0,
        val savedTokens: Int = 0,
        val updatedAtMs: Long = 0L
    )

    data class TypoFixSnapshot(
        val totalFixes: Int = 0,
        val activeCorrectionCount: Int = 0,
        val geminiFixedCount: Int = 0,
        val verifiedCleanCount: Int = 0,
        val totalCacheHits: Int = 0,
        val estimatedTokensSaved: Int = 0,
        val suppressedCount: Int = 0,
        val entries: List<TypoFixEntry> = emptyList(),
        val lastCleanAtMs: Long = 0L,
        val cleaningInProgress: Boolean = false,
        val lastStatusMessageEn: String = "",
        val lastStatusMessageBn: String = ""
    )

    data class BatchCleanResult(
        val ok: Boolean,
        val inspectedCount: Int,
        val newFixesApplied: Int,
        val repairsMergedInVocab: Int,
        val totalTokensSaved: Int,
        val messageEn: String,
        val messageBn: String
    )

    private const val PREFS_NAME = "bk_typo_fixes"
    private const val KEY_FIXES = "cached_fixes_json"
    private const val KEY_SUPPRESSED = "suppressed_words_json"
    private const val KEY_VERIFIED_CLEAN = "verified_clean_json"
    private const val KEY_LAST_AUTO_CLEAN_MS = "last_auto_clean_ms"
    private const val KEY_LAST_CLEAN_MS = "last_clean_ms"
    private const val KEY_TOKENS_SAVED = "estimated_tokens_saved"
    private const val KEY_CACHE_HITS = "total_cache_hits"

    private const val TOKENS_PER_SAVED_LOOKUP = 24
    private const val AUTO_CLEAN_INTERVAL_MS = 15 * 60 * 1000L
    private const val AUTO_CLEAN_MIN_UNVERIFIED = 6
    private const val MAX_BATCH_WORDS = 28

    private val lock = Any()
    private val _state = MutableStateFlow(TypoFixSnapshot())
    val state: StateFlow<TypoFixSnapshot> = _state.asStateFlow()

    @Volatile
    private var cleaningNow = false

    @Volatile
    private var lastStatusEn = ""

    @Volatile
    private var lastStatusBn = ""

    /**
     * Built-in zero-token corrections for high-frequency Banglish, English, and Bangla typos.
     */
    internal val BUILTIN_FIXES: Map<String, String> = mapOf(
        // Banglish core & user-highlighted examples
        "tmake" to "tomake",
        "tmke" to "tomake",
        "tmk" to "tomake",
        "tomke" to "tomake",
        "bisas" to "bhisshas",
        "bissas" to "bhisshas",
        "bissash" to "bhisshas",
        "bishash" to "bhisshas",
        "bishwas" to "bhisshas",
        "tmar" to "tomar",
        "tmr" to "tomar",
        "tmi" to "tumi",
        "amke" to "amake",
        "amdr" to "amader",
        "khbr" to "khobor",
        "kbr" to "khobor",
        "somosa" to "somossa",
        "smssa" to "somossa",
        "shomossa" to "somossa",
        "kothy" to "kothay",
        "kothai" to "kothay",
        "ekhn" to "ekhon",
        "akhn" to "ekhon",
        "smoy" to "somoy",
        "drkr" to "dorkar",
        "dorkr" to "dorkar",
        "trtri" to "taratari",
        "taratri" to "taratari",
        "dhonnobd" to "dhonnobad",
        "dhnnobad" to "dhonnobad",
        "korsi" to "korchi",
        "krchi" to "korchi",
        "krbo" to "korbo",
        "ashchi" to "aschi",
        "aschi" to "aschi",
        "jassi" to "jacchi",
        "jachi" to "jacchi",
        "bujsi" to "bujhechi",
        "bujhsi" to "bujhechi",
        "valoo" to "bhalo",
        "bhl" to "bhalo",
        "kmn" to "kemon",
        "kmno" to "kemon",
        "amr" to "amar",
        "ammuu" to "ammu",
        "ammu" to "ammu",
        "abbuu" to "abbu",
        "assalamualikum" to "assalamu alaikum",
        "salamualikum" to "assalamu alaikum",

        // English typos & user-highlighted examples
        "languge" to "language",
        "languege" to "language",
        "langauge" to "language",
        "languag" to "language",
        "teh" to "the",
        "recieve" to "receive",
        "seperate" to "separate",
        "occured" to "occurred",
        "untill" to "until",
        "definately" to "definitely",
        "definatly" to "definitely",
        "becuase" to "because",
        "beacuse" to "because",
        "bcause" to "because",
        "messge" to "message",
        "mesage" to "message",
        "masage" to "message",
        "tommorow" to "tomorrow",
        "tomorow" to "tomorrow",
        "beleive" to "believe",
        "goverment" to "government",
        "freind" to "friend",
        "frend" to "friend",
        "wierd" to "weird",
        "thier" to "their",
        "wich" to "which",
        "writting" to "writing",
        "comming" to "coming",
        "runing" to "running",
        "hopefuly" to "hopefully",
        "realy" to "really",
        "sucess" to "success",
        "adress" to "address",
        "thnk" to "thanks",
        "thnks" to "thanks",
        "plz" to "please",
        "sry" to "sorry",
        "welcom" to "welcome",
        "improtant" to "important",
        "importent" to "important",
        "diffrent" to "different",
        "problm" to "problem",
        "problam" to "problem",

        // Bangla typos & user-highlighted examples
        "সের" to "স্যার",
        "স্যর" to "স্যার",
        "আমমু" to "আম্মু",
        "আমম" to "আম্মু",
        "আববু" to "আব্বু",
        "ধন্যবদ" to "ধন্যবাদ",
        "ধন্যবাধ" to "ধন্যবাদ",
        "সুন্দোর" to "সুন্দর",
        "সমশ্যা" to "সমস্যা",
        "সমসা" to "সমস্যা",
        "বিশাস" to "বিশ্বাস",
        "বিশ্বাষ" to "বিশ্বাস",
        "মানুশ" to "মানুষ",
        "ভাল" to "ভালো",
        "কেনো" to "কেন",
        "ভবিশ্যত" to "ভবিষ্যৎ",
        "হোয়াটসএপ" to "হোয়াটসঅ্যাপ",
        "হোয়াটসএপ" to "হোয়াটসঅ্যাপ",
        "মেসেন্জার" to "মেসেঞ্জার",
        "টেলিগরাম" to "টেলিগ্রাম",
        "তাড়াতাড়ি" to "তাড়াতাড়ি",
        "তারাতারি" to "তাড়াতাড়ি",
        "কথাই" to "কোথায়",
        "কথায়" to "কোথায়"
    )

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun snapshot(ctx: Context): TypoFixSnapshot {
        synchronized(lock) {
            return buildSnapshotLocked(ctx)
        }
    }

    /**
     * Zero-token local lookup for [rawWord]. Checks suppressed words first, then persisted
     * Gemini fixes, then [BUILTIN_FIXES]. Preserves Latin capitalization cleanly.
     */
    fun lookupLocalFix(
        ctx: Context,
        rawWord: String,
        recordHit: Boolean = false
    ): String? {
        val trimmed = rawWord.trim()
        if (trimmed.length < 2) return null
        val isBn = Suggestions.isBanglaWord(trimmed)
        val norm = normalizeKey(trimmed, isBn)

        synchronized(lock) {
            val p = prefs(ctx)
            val suppressed = loadStringSetLocked(p, KEY_SUPPRESSED)
            if (norm in suppressed) return null

            val fixes = loadFixesLocked(p)
            val cached = fixes[norm]
            if (cached != null) {
                val out = applyCase(cached.fixed, trimmed, cached.isBangla)
                if (out == trimmed) return null
                if (recordHit) {
                    val updated = cached.copy(
                        hits = cached.hits + 1,
                        savedTokens = cached.savedTokens + TOKENS_PER_SAVED_LOOKUP,
                        updatedAtMs = System.currentTimeMillis()
                    )
                    fixes[norm] = updated
                    saveFixesLocked(p, fixes)
                    incrementSavingsLocked(p, hitsDelta = 1, tokensDelta = TOKENS_PER_SAVED_LOOKUP)
                    buildSnapshotLocked(ctx)
                }
                return out
            }

            val builtIn = BUILTIN_FIXES[norm] ?: return null
            val out = applyCase(builtIn, trimmed, isBn)
            if (out == trimmed) return null
            if (recordHit) {
                fixes[norm] = TypoFixEntry(
                    wrong = trimmed,
                    fixed = builtIn,
                    isBangla = isBn,
                    source = FixSource.BUILTIN,
                    hits = 1,
                    savedTokens = TOKENS_PER_SAVED_LOOKUP,
                    updatedAtMs = System.currentTimeMillis()
                )
                saveFixesLocked(p, fixes)
                incrementSavingsLocked(p, hitsDelta = 1, tokensDelta = TOKENS_PER_SAVED_LOOKUP)
                buildSnapshotLocked(ctx)
            }
            return out
        }
    }

    /**
     * Records a manual or Gemini correction pair into the local cache and repairs saved vocab.
     */
    fun recordCorrection(
        ctx: Context,
        wrongWord: String,
        fixedWord: String,
        source: FixSource = FixSource.GEMINI,
        suggestions: Suggestions? = null
    ): Boolean {
        val w = wrongWord.trim()
        val f = fixedWord.trim()
        if (w.length < 2 || f.length < 2 || w.equals(f, ignoreCase = false)) return false
        val isBn = Suggestions.isBanglaWord(f) || Suggestions.isBanglaWord(w)
        val norm = normalizeKey(w, isBn)
        if (!isBn && w.equals(f, ignoreCase = true)) return false

        synchronized(lock) {
            val p = prefs(ctx)
            val suppressed = loadStringSetLocked(p, KEY_SUPPRESSED)
            if (norm in suppressed) return false

            val fixes = loadFixesLocked(p)
            val existing = fixes[norm]
            fixes[norm] = TypoFixEntry(
                wrong = existing?.wrong ?: w,
                fixed = f,
                isBangla = isBn,
                source = source,
                hits = (existing?.hits ?: 0) + 1,
                savedTokens = (existing?.savedTokens ?: 0) + TOKENS_PER_SAVED_LOOKUP,
                updatedAtMs = System.currentTimeMillis()
            )
            saveFixesLocked(p, fixes)
            incrementSavingsLocked(p, hitsDelta = 1, tokensDelta = TOKENS_PER_SAVED_LOOKUP)
            buildSnapshotLocked(ctx)
        }

        val sug = suggestions ?: Suggestions(ctx)
        sug.replaceLearnedWord(w, applyCase(f, w, isBn), isBn)
        return true
    }

    /**
     * Scans all locally learned words in [Suggestions], replaces any known misspelled entries
     * using built-in + cached fixes (0 Gemini tokens), and persists the clean vocabulary.
     */
    fun repairSuggestionsStore(ctx: Context, suggestions: Suggestions? = null): Int {
        val sug = suggestions ?: Suggestions(ctx)
        val learned = sug.learnedWordsSnapshot()
        if (learned.isEmpty()) return 0

        var repaired = 0
        for ((word, isBn) in learned) {
            val fix = lookupLocalFix(ctx, word, recordHit = true)
            if (fix != null && fix != word) {
                if (sug.replaceLearnedWord(word, fix, isBn)) {
                    repaired++
                }
            }
        }
        if (repaired > 0) {
            synchronized(lock) { buildSnapshotLocked(ctx) }
        }
        return repaired
    }

    /**
     * Undoes a previously applied fix so the user's preferred spelling won't be touched again.
     */
    fun undoFix(ctx: Context, wrongWord: String) {
        val isBn = Suggestions.isBanglaWord(wrongWord)
        val norm = normalizeKey(wrongWord, isBn)
        synchronized(lock) {
            val p = prefs(ctx)
            val fixes = loadFixesLocked(p)
            fixes.remove(norm)
            saveFixesLocked(p, fixes)

            val suppressed = loadStringSetLocked(p, KEY_SUPPRESSED).toMutableSet()
            suppressed.add(norm)
            saveStringSetLocked(p, KEY_SUPPRESSED, suppressed)
            buildSnapshotLocked(ctx)
        }
    }

    fun clearAll(ctx: Context) {
        synchronized(lock) {
            prefs(ctx).edit().clear().apply()
            lastStatusEn = ""
            lastStatusBn = ""
            buildSnapshotLocked(ctx)
        }
    }

    /**
     * Collects unverified learned words from [Suggestions] (excluding built-in dictionary words,
     * already-fixed words, suppressed words, and words already verified clean by Gemini).
     */
    fun unverifiedLearnedWords(ctx: Context, suggestions: Suggestions? = null): List<String> {
        val sug = suggestions ?: Suggestions(ctx)
        val learned = sug.learnedWordsSnapshot()
        if (learned.isEmpty()) return emptyList()

        synchronized(lock) {
            val p = prefs(ctx)
            val fixes = loadFixesLocked(p)
            val suppressed = loadStringSetLocked(p, KEY_SUPPRESSED)
            val verified = loadStringSetLocked(p, KEY_VERIFIED_CLEAN)

            val out = ArrayList<String>()
            val seen = HashSet<String>()
            for ((word, isBn) in learned) {
                val trimmed = word.trim()
                if (trimmed.length < 3 || trimmed.length > 26) continue
                if (trimmed.any { it.isDigit() || it == '@' || it == '/' || it == '_' }) continue
                val norm = normalizeKey(trimmed, isBn)
                if (norm in suppressed || norm in fixes || norm in verified) continue
                if (BUILTIN_FIXES.containsKey(norm)) continue
                if (sug.isKnownSeedWord(trimmed, isBn)) continue
                if (seen.add(norm)) out.add(trimmed)
                if (out.size >= MAX_BATCH_WORDS) break
            }
            return out
        }
    }

    /**
     * Triggers a quiet background batch Gemini cleanup only when enough new unverified learned
     * words have accumulated and the cooldown interval has passed.
     */
    fun maybeAutoBatchClean(ctx: Context) {
        if (cleaningNow) return
        val pool = GeminiConfig.poolSummary(ctx)
        if (pool.readyCount <= 0 && !GeminiConfig.hasKey(ctx)) return

        val p = prefs(ctx)
        val lastAuto = p.getLong(KEY_LAST_AUTO_CLEAN_MS, 0L)
        val now = System.currentTimeMillis()
        if (now - lastAuto < AUTO_CLEAN_INTERVAL_MS) return

        val candidates = unverifiedLearnedWords(ctx)
        if (candidates.size < AUTO_CLEAN_MIN_UNVERIFIED) return

        p.edit().putLong(KEY_LAST_AUTO_CLEAN_MS, now).apply()
        cleanLearnedWordsWithGemini(ctx) {}
    }

    /**
     * Runs batch Gemini typo cleanup across all unverified learned words (first sweeping local
     * dictionary hits at 0 token cost), caches fixes + clean flags locally, and heals [Suggestions].
     */
    fun cleanLearnedWordsWithGemini(
        ctx: Context,
        onComplete: (BatchCleanResult) -> Unit
    ) {
        val appCtx = ctx.applicationContext
        if (cleaningNow) {
            onComplete(
                BatchCleanResult(
                    ok = false,
                    inspectedCount = 0,
                    newFixesApplied = 0,
                    repairsMergedInVocab = 0,
                    totalTokensSaved = snapshot(appCtx).estimatedTokensSaved,
                    messageEn = "Cleanup is already running…",
                    messageBn = "শব্দ পরিষ্কারের কাজ চলছে…"
                )
            )
            return
        }

        cleaningNow = true
        synchronized(lock) { buildSnapshotLocked(appCtx) }

        Thread {
            try {
                val sug = Suggestions(appCtx)
                // Pass 1: Instant zero-token local dictionary + cached fixes repair
                val localRepairs = repairSuggestionsStore(appCtx, sug)
                val candidates = unverifiedLearnedWords(appCtx, sug)

                if (candidates.isEmpty()) {
                    val snap = synchronized(lock) {
                        prefs(appCtx).edit().putLong(KEY_LAST_CLEAN_MS, System.currentTimeMillis()).apply()
                        lastStatusEn = if (localRepairs > 0) {
                            "Repaired $localRepairs words offline (0 Gemini tokens)"
                        } else {
                            "All learned words are already verified clean"
                        }
                        lastStatusBn = if (localRepairs > 0) {
                            "অফলাইনে ${localRepairs}টি শব্দ ঠিক করা হয়েছে (০ টোকেন খরচ)"
                        } else {
                            "শেখা সব শব্দই এখন সঠিক আছে"
                        }
                        buildSnapshotLocked(appCtx)
                    }
                    val res = BatchCleanResult(
                        ok = true,
                        inspectedCount = 0,
                        newFixesApplied = localRepairs,
                        repairsMergedInVocab = localRepairs,
                        totalTokensSaved = snap.estimatedTokensSaved,
                        messageEn = lastStatusEn,
                        messageBn = lastStatusBn
                    )
                    cleaningNow = false
                    synchronized(lock) { buildSnapshotLocked(appCtx) }
                    GeminiCommandInterpreter.runOnMain { onComplete(res) }
                    return@Thread
                }

                // Pass 2: One compact batch Gemini check for remaining unverified words
                val batchOutcome = GeminiCommandInterpreter.batchFixTyposWithAutoRouteSync(appCtx, candidates)
                if (!batchOutcome.ok) {
                    val snap = synchronized(lock) {
                        lastStatusEn = batchOutcome.errorEn ?: "Gemini batch check unavailable"
                        lastStatusBn = batchOutcome.errorBn ?: "Gemini দিয়ে যাচাই করা যায়নি"
                        buildSnapshotLocked(appCtx)
                    }
                    val res = BatchCleanResult(
                        ok = localRepairs > 0,
                        inspectedCount = candidates.size,
                        newFixesApplied = localRepairs,
                        repairsMergedInVocab = localRepairs,
                        totalTokensSaved = snap.estimatedTokensSaved,
                        messageEn = if (localRepairs > 0) {
                            "Fixed $localRepairs locally; Gemini skipped (${batchOutcome.errorEn ?: "offline"})"
                        } else {
                            lastStatusEn
                        },
                        messageBn = if (localRepairs > 0) {
                            "লোকালি ${localRepairs}টি ঠিক হয়েছে; Gemini অফলাইন"
                        } else {
                            lastStatusBn
                        }
                    )
                    cleaningNow = false
                    synchronized(lock) { buildSnapshotLocked(appCtx) }
                    GeminiCommandInterpreter.runOnMain { onComplete(res) }
                    return@Thread
                }

                var geminiFixes = 0
                var merged = localRepairs
                synchronized(lock) {
                    val p = prefs(appCtx)
                    val verified = loadStringSetLocked(p, KEY_VERIFIED_CLEAN).toMutableSet()
                    val fixes = loadFixesLocked(p)
                    val suppressed = loadStringSetLocked(p, KEY_SUPPRESSED)
                    val returnedMap = batchOutcome.corrections

                    for (word in candidates) {
                        val isBn = Suggestions.isBanglaWord(word)
                        val norm = normalizeKey(word, isBn)
                        val corrected = returnedMap.entries.firstOrNull { (k, _) ->
                            normalizeKey(k, isBn) == norm
                        }?.value?.trim()

                        if (!corrected.isNullOrBlank() &&
                            !corrected.equals(word, ignoreCase = isBn.not()) &&
                            norm !in suppressed
                        ) {
                            fixes[norm] = TypoFixEntry(
                                wrong = word,
                                fixed = corrected,
                                isBangla = isBn,
                                source = FixSource.GEMINI,
                                hits = 1,
                                savedTokens = TOKENS_PER_SAVED_LOOKUP,
                                updatedAtMs = System.currentTimeMillis()
                            )
                            geminiFixes++
                            if (sug.replaceLearnedWord(word, applyCase(corrected, word, isBn), isBn)) {
                                merged++
                            }
                        } else {
                            // Cache valid spelling so we never waste Gemini tokens re-checking it
                            verified.add(norm)
                        }
                    }

                    saveFixesLocked(p, fixes)
                    saveStringSetLocked(p, KEY_VERIFIED_CLEAN, verified)
                    if (geminiFixes > 0) {
                        incrementSavingsLocked(p, hitsDelta = geminiFixes, tokensDelta = geminiFixes * TOKENS_PER_SAVED_LOOKUP)
                    }
                    p.edit().putLong(KEY_LAST_CLEAN_MS, System.currentTimeMillis()).apply()

                    lastStatusEn = if (geminiFixes + localRepairs > 0) {
                        "Checked ${candidates.size} words · Fixed ${geminiFixes + localRepairs} & saved locally"
                    } else {
                        "Checked ${candidates.size} words · All look good & cached clean"
                    }
                    lastStatusBn = if (geminiFixes + localRepairs > 0) {
                        "${candidates.size}টি শব্দ যাচাই · ${geminiFixes + localRepairs}টি ঠিক করে লোকালি সেভ হয়েছে"
                    } else {
                        "${candidates.size}টি শব্দ যাচাই · সব ঠিক আছে এবং সেভ করা হয়েছে"
                    }
                }

                cleaningNow = false
                val snap = synchronized(lock) { buildSnapshotLocked(appCtx) }
                val res = BatchCleanResult(
                    ok = true,
                    inspectedCount = candidates.size,
                    newFixesApplied = geminiFixes + localRepairs,
                    repairsMergedInVocab = merged,
                    totalTokensSaved = snap.estimatedTokensSaved,
                    messageEn = lastStatusEn,
                    messageBn = lastStatusBn
                )
                GeminiCommandInterpreter.runOnMain { onComplete(res) }
            } catch (e: Exception) {
                cleaningNow = false
                AssistantLog.w("Batch typo cleanup failed", e)
                val snap = synchronized(lock) { buildSnapshotLocked(appCtx) }
                GeminiCommandInterpreter.runOnMain {
                    onComplete(
                        BatchCleanResult(
                            ok = false,
                            inspectedCount = 0,
                            newFixesApplied = 0,
                            repairsMergedInVocab = 0,
                            totalTokensSaved = snap.estimatedTokensSaved,
                            messageEn = "Cleanup error: ${e.message ?: "unknown"}",
                            messageBn = "শব্দ ঠিক করার সময় সমস্যা হয়েছে"
                        )
                    )
                }
            }
        }.start()
    }

    // ---------------- Persistence & Helpers ----------------

    private fun normalizeKey(word: String, isBangla: Boolean): String =
        if (isBangla) word.trim() else word.trim().lowercase()

    private fun applyCase(fixed: String, source: String, isBangla: Boolean): String {
        if (isBangla || fixed.isEmpty() || source.isEmpty()) return fixed
        val letters = source.filter { it.isLetter() }
        if (letters.isEmpty()) return fixed
        return when {
            letters.length >= 2 && letters.all { it.isUpperCase() } -> fixed.uppercase()
            source.first().isUpperCase() -> fixed.replaceFirstChar { it.uppercaseChar() }
            else -> fixed
        }
    }

    private fun buildSnapshotLocked(ctx: Context): TypoFixSnapshot {
        val p = prefs(ctx)
        val fixes = loadFixesLocked(p)
        val suppressed = loadStringSetLocked(p, KEY_SUPPRESSED)
        val verified = loadStringSetLocked(p, KEY_VERIFIED_CLEAN)
        val entries = fixes.values
            .sortedWith(compareByDescending<TypoFixEntry> { it.updatedAtMs }.thenByDescending { it.hits })
        val geminiCount = entries.count { it.source == FixSource.GEMINI }
        val totalHits = p.getInt(KEY_CACHE_HITS, entries.sumOf { it.hits })
        val tokensSaved = p.getInt(KEY_TOKENS_SAVED, totalHits * TOKENS_PER_SAVED_LOOKUP)

        val snap = TypoFixSnapshot(
            totalFixes = BUILTIN_FIXES.size + geminiCount,
            activeCorrectionCount = entries.size,
            geminiFixedCount = geminiCount,
            verifiedCleanCount = verified.size,
            totalCacheHits = totalHits,
            estimatedTokensSaved = tokensSaved,
            suppressedCount = suppressed.size,
            entries = entries,
            lastCleanAtMs = p.getLong(KEY_LAST_CLEAN_MS, 0L),
            cleaningInProgress = cleaningNow,
            lastStatusMessageEn = lastStatusEn,
            lastStatusMessageBn = lastStatusBn
        )
        _state.value = snap
        return snap
    }

    private fun incrementSavingsLocked(p: SharedPreferences, hitsDelta: Int, tokensDelta: Int) {
        val curHits = p.getInt(KEY_CACHE_HITS, 0) + hitsDelta
        val curTokens = p.getInt(KEY_TOKENS_SAVED, 0) + tokensDelta
        p.edit()
            .putInt(KEY_CACHE_HITS, curHits)
            .putInt(KEY_TOKENS_SAVED, curTokens)
            .apply()
    }

    private fun loadFixesLocked(p: SharedPreferences): LinkedHashMap<String, TypoFixEntry> {
        val out = LinkedHashMap<String, TypoFixEntry>()
        val raw = p.getString(KEY_FIXES, null) ?: return out
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val key = obj.optString("k").trim()
                val wrong = obj.optString("w").trim()
                val fixed = obj.optString("f").trim()
                if (key.isEmpty() || wrong.isEmpty() || fixed.isEmpty()) continue
                val isBn = obj.optBoolean("bn", Suggestions.isBanglaWord(fixed))
                val src = runCatching { FixSource.valueOf(obj.optString("s", FixSource.BUILTIN.name)) }
                    .getOrDefault(FixSource.BUILTIN)
                out[key] = TypoFixEntry(
                    wrong = wrong,
                    fixed = fixed,
                    isBangla = isBn,
                    source = src,
                    hits = obj.optInt("h", 1),
                    savedTokens = obj.optInt("t", TOKENS_PER_SAVED_LOOKUP),
                    updatedAtMs = obj.optLong("ts", 0L)
                )
            }
        }
        return out
    }

    private fun saveFixesLocked(p: SharedPreferences, map: Map<String, TypoFixEntry>) {
        val arr = JSONArray()
        for ((k, entry) in map) {
            arr.put(JSONObject().apply {
                put("k", k)
                put("w", entry.wrong)
                put("f", entry.fixed)
                put("bn", entry.isBangla)
                put("s", entry.source.name)
                put("h", entry.hits)
                put("t", entry.savedTokens)
                put("ts", entry.updatedAtMs)
            })
        }
        p.edit().putString(KEY_FIXES, arr.toString()).apply()
    }

    private fun loadStringSetLocked(p: SharedPreferences, key: String): Set<String> {
        val raw = p.getString(key, null) ?: return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            val set = LinkedHashSet<String>(arr.length())
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotEmpty()) set.add(item)
            }
            set
        }.getOrDefault(emptySet())
    }

    private fun saveStringSetLocked(p: SharedPreferences, key: String, values: Set<String>) {
        val arr = JSONArray()
        values.forEach { arr.put(it) }
        p.edit().putString(key, arr.toString()).apply()
    }
}
