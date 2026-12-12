package com.example

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

sealed class AnalysisState {
    object Idle : AnalysisState()
    object Running : AnalysisState()
    object Completed : AnalysisState()
}

/** One row of the live log. state is one of: live, moved, unsure, dead, skip. */
data class LogEntry(val domain: String, val state: String, val detail: String)

data class Stats(
    val live: Int = 0,
    val moved: Int = 0,
    val unsure: Int = 0,
    val dead: Int = 0,
    val skipped: Int = 0
)

private const val CONCURRENCY = 16
private const val LOG_LIMIT = 1000
private const val BACKUP_MARK = "! All Dead Kept One Backup"

private val UBO_PIPE_RE = Regex("(?:domain|from)=[^,\\s]+\\|[^,\\s]+")
private val URL_RE = Regex("^https?://[^\\s]+\\.[^\\s]+$")
private val GITHUB_BLOB_RE = Regex("^https://github\\.com/([^/]+)/([^/]+)/blob/(.+)$")
private val CODEBERG_SRC_RE = Regex("^https://codeberg\\.org/([^/]+)/([^/]+)/src/(.+)$")
private val GITLAB_BLOB_RE = Regex("^(https://gitlab\\.com/.+)/-/blob/(.+)$")

private fun toRawUrl(input: String): String {
    val u = input.substringBefore('#')
    GITHUB_BLOB_RE.find(u)?.let {
        val (user, repo, rest) = it.destructured
        return "https://raw.githubusercontent.com/$user/$repo/${rest.substringBefore('?')}"
    }
    CODEBERG_SRC_RE.find(u)?.let {
        val (user, repo, rest) = it.destructured
        return "https://codeberg.org/$user/$repo/raw/${rest.substringBefore('?')}"
    }
    GITLAB_BLOB_RE.find(u)?.let {
        val (base, rest) = it.destructured
        return "$base/-/raw/${rest.substringBefore('?')}"
    }
    return u
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    // Aesthetic and Custom Personalization Enums
    enum class AppAccent(
        val displayName: String,
        val primaryColor: Color,
        val secondaryColor: Color,
        val labelBgColor: Color,
        val gradientBrush: Brush? = null
    ) {
        M3_BASELINE("Baseline", Color(0xFF6750A4), Color(0xFF4F378B), Color(0xFFF7F7F9)),
        M3_BLUE("Blue", Color(0xFF0B57D0), Color(0xFF0842A0), Color(0xFFF7F7F9)),
        M3_INDIGO("Indigo", Color(0xFF4355B9), Color(0xFF2A3F9F), Color(0xFFF7F7F9)),
        M3_TEAL("Teal", Color(0xFF006A6A), Color(0xFF004F4F), Color(0xFFF7F7F9)),
        M3_GREEN("Green", Color(0xFF146C2E), Color(0xFF0F5223), Color(0xFFF7F7F9)),
        M3_OLIVE("Olive", Color(0xFF4C662B), Color(0xFF354E16), Color(0xFFF7F7F9)),
        M3_GOLD("Gold", Color(0xFF715C00), Color(0xFF564500), Color(0xFFF7F7F9)),
        M3_ORANGE("Orange", Color(0xFF8B5000), Color(0xFF6A3C00), Color(0xFFF7F7F9)),
        M3_RED("Red", Color(0xFFB3261E), Color(0xFF8C1D18), Color(0xFFF7F7F9)),
        M3_PINK("Pink", Color(0xFF984061), Color(0xFF7B2949), Color(0xFFF7F7F9)),
        M3_DYNAMIC("Wallpaper", Color(0xFF6750A4), Color(0xFF4F378B), Color(0xFFF7F7F9)),
        EMERALD("Emerald Shield", Color(0xFF10B981), Color(0xFF047857), Color(0xFFECFDF5)),
        OCEAN("Ocean Wave", Color(0xFF0EA5E9), Color(0xFF0284C7), Color(0xFFF0F9FF)),
        AMETHYST("Amethyst Spark", Color(0xFF8B5CF6), Color(0xFF6D28D9), Color(0xFFF5F3FF)),
        CRIMSON("Crimson Rose", Color(0xFFF43F5E), Color(0xFFBE123C), Color(0xFFFFF1F2)),
        VOLCANO("Blaze Sunrise", Color(0xFFF97316), Color(0xFFC2410C), Color(0xFFFFF7ED)),
        CYBERPUNK("Cyberpunk Dream", Color(0xFFEC4899), Color(0xFF3B82F6), Color(0xFFFFF1F2),
            Brush.linearGradient(listOf(Color(0xFFEC4899), Color(0xFF3B82F6)))
        ),
        TWILIGHT("Twilight Sunset", Color(0xFF8B5CF6), Color(0xFFF43F5E), Color(0xFFF5F3FF),
            Brush.linearGradient(listOf(Color(0xFF8B5CF6), Color(0xFFF43F5E)))
        ),
        AURORA("Aurora Veil", Color(0xFF0D9488), Color(0xFF4F46E5), Color(0xFFF0FDF4),
            Brush.linearGradient(listOf(Color(0xFF0D9488), Color(0xFF4F46E5)))
        ),
        SUNSET("Neon Sunset", Color(0xFFF97316), Color(0xFFD946EF), Color(0xFFFFF7ED),
            Brush.linearGradient(listOf(Color(0xFFF97316), Color(0xFFD946EF)))
        ),
        FOREST("Forest Dew", Color(0xFF84CC16), Color(0xFF06B6D4), Color(0xFFF7FEE7),
            Brush.linearGradient(listOf(Color(0xFF84CC16), Color(0xFF06B6D4)))
        ),
        COSMIC("Cosmic Mist", Color(0xFF2563EB), Color(0xFF7C3AED), Color(0xFFEFF6FF),
            Brush.linearGradient(listOf(Color(0xFF2563EB), Color(0xFF7C3AED)))
        )
    }

    enum class DisplayFont(val displayName: String, val fontFamily: FontFamily) {
        MONOSPACE("Developer Monospace", FontFamily.Monospace),
        SANS_SERIF("Clean Sans-Serif", FontFamily.SansSerif),
        SERIF("Readable Serif", FontFamily.Serif)
    }

    private val prefs = application.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _selectedAccent = MutableStateFlow(
        AppAccent.entries.firstOrNull { it.name == prefs.getString("accent", null) } ?: AppAccent.EMERALD
    )
    val selectedAccent: StateFlow<AppAccent> = _selectedAccent.asStateFlow()

    private val _selectedFont = MutableStateFlow(
        DisplayFont.entries.firstOrNull { it.name == prefs.getString("font", null) } ?: DisplayFont.MONOSPACE
    )
    val selectedFont: StateFlow<DisplayFont> = _selectedFont.asStateFlow()

    private val _tintBackground = MutableStateFlow(prefs.getBoolean("tint", true))
    val tintBackground: StateFlow<Boolean> = _tintBackground.asStateFlow()

    fun setTintBackground(value: Boolean) {
        _tintBackground.value = value
        prefs.edit().putBoolean("tint", value).apply()
    }

    private val _keepUncertain = MutableStateFlow(prefs.getBoolean("keepUncertain", true))
    val keepUncertain: StateFlow<Boolean> = _keepUncertain.asStateFlow()

    private val _keepMoved = MutableStateFlow(prefs.getBoolean("keepMoved", true))
    val keepMoved: StateFlow<Boolean> = _keepMoved.asStateFlow()

    fun selectAccent(accent: AppAccent) {
        _selectedAccent.value = accent
        prefs.edit().putString("accent", accent.name).apply()
    }

    fun selectFont(font: DisplayFont) {
        _selectedFont.value = font
        prefs.edit().putString("font", font.name).apply()
    }

    fun setKeepUncertain(value: Boolean) {
        _keepUncertain.value = value
        prefs.edit().putBoolean("keepUncertain", value).apply()
        rebuildOutputs()
    }

    fun setKeepMoved(value: Boolean) {
        _keepMoved.value = value
        prefs.edit().putBoolean("keepMoved", value).apply()
        rebuildOutputs()
    }

    private val engine = DomainCheckerEngine()
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private var runJob: Job? = null
    private var fetchJob: Job? = null

    // Snapshot of the last finished run, used to rebuild outputs when toggles change.
    private var lastLines: List<String> = emptyList()
    private var lastOrder: List<String> = emptyList()
    private var lastResults: Map<String, CheckResult> = emptyMap()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _inputLabel = MutableStateFlow("READY")
    val inputLabel: StateFlow<String> = _inputLabel.asStateFlow()

    private val _analysisState = MutableStateFlow<AnalysisState>(AnalysisState.Idle)
    val analysisState: StateFlow<AnalysisState> = _analysisState.asStateFlow()

    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    private val _processedCount = MutableStateFlow(0)
    val processedCount: StateFlow<Int> = _processedCount.asStateFlow()

    private val _totalCount = MutableStateFlow(0)
    val totalCount: StateFlow<Int> = _totalCount.asStateFlow()

    private val _elapsedMs = MutableStateFlow<Long?>(null)
    val elapsedMs: StateFlow<Long?> = _elapsedMs.asStateFlow()

    // Latest finished domains first
    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    // Working domains (live + moved/uncertain when kept), in input order
    private val _currentLivePool = MutableStateFlow<List<String>>(emptyList())
    val currentLivePool: StateFlow<List<String>> = _currentLivePool.asStateFlow()

    private val _currentDeadPool = MutableStateFlow<List<String>>(emptyList())
    val currentDeadPool: StateFlow<List<String>> = _currentDeadPool.asStateFlow()

    private val _uncertainPool = MutableStateFlow<List<String>>(emptyList())
    val uncertainPool: StateFlow<List<String>> = _uncertainPool.asStateFlow()

    private val _movedPool = MutableStateFlow<List<String>>(emptyList())
    val movedPool: StateFlow<List<String>> = _movedPool.asStateFlow()

    private val _currentSkippedPool = MutableStateFlow<List<String>>(emptyList())
    val currentSkippedPool: StateFlow<List<String>> = _currentSkippedPool.asStateFlow()

    private val _stats = MutableStateFlow(Stats())
    val stats: StateFlow<Stats> = _stats.asStateFlow()

    private val _processedFilter = MutableStateFlow("")
    val processedFilter: StateFlow<String> = _processedFilter.asStateFlow()

    private val _isSorted = MutableStateFlow(false)
    val isSorted: StateFlow<Boolean> = _isSorted.asStateFlow()

    private val _isUboFilter = MutableStateFlow(false)
    val isUboFilter: StateFlow<Boolean> = _isUboFilter.asStateFlow()

    fun onInputTextChange(text: String) {
        _inputText.value = text
        fetchJob?.cancel()
        val t = text.trim()
        // A pasted list link (GitHub blob/raw, Codeberg, GitLab, any URL) is downloaded after a short pause.
        if (URL_RE.matches(t)) {
            fetchJob = viewModelScope.launch {
                delay(700)
                fetchFromUrl(t)
            }
        }
    }

    fun clearInput() {
        _inputText.value = ""
        resetUI()
    }

    fun resetUI() {
        runJob?.cancel()
        fetchJob?.cancel()
        _logs.value = emptyList()
        _analysisState.value = AnalysisState.Idle
        _currentLivePool.value = emptyList()
        _currentDeadPool.value = emptyList()
        _uncertainPool.value = emptyList()
        _movedPool.value = emptyList()
        _currentSkippedPool.value = emptyList()
        _stats.value = Stats()
        _processedFilter.value = ""
        _isSorted.value = false
        _isUboFilter.value = false
        _progress.value = 0f
        _processedCount.value = 0
        _totalCount.value = 0
        _elapsedMs.value = null
        _inputLabel.value = "READY"
        lastLines = emptyList()
        lastOrder = emptyList()
        lastResults = emptyMap()
        engine.clearCache()
    }

    fun loadFromUri(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _inputLabel.value = "LOADING..."
            try {
                val content = context.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
                if (content == null) {
                    _inputLabel.value = "OPEN FILE ERROR"
                } else {
                    _inputText.value = content
                    _inputLabel.value = "LOADED"
                }
            } catch (e: Exception) {
                _inputLabel.value = "OPEN FILE ERROR"
            }
        }
    }

    private suspend fun fetchFromUrl(original: String) {
        _inputLabel.value = "FETCHING..."
        try {
            val body: String? = withContext(Dispatchers.IO) {
                val request = Request.Builder().url(toRawUrl(original)).build()
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) response.body?.string().orEmpty() else null
                }
            }
            if (body == null) {
                _inputLabel.value = "HTTP ERROR"
            } else if (_inputText.value.trim() == original) {
                // Only replace the link if the user did not edit the box meanwhile.
                _inputText.value = body
                _inputLabel.value = "READY"
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _inputLabel.value = "FETCH FAILED"
        }
    }

    fun toggleSort() {
        _isSorted.value = !_isSorted.value
    }

    fun runEngine() {
        val input = _inputText.value.trim()
        if (input.isEmpty()) return

        runJob?.cancel()
        runJob = viewModelScope.launch(Dispatchers.Default) {
            _analysisState.value = AnalysisState.Running
            _inputLabel.value = "ANALYZING..."
            _progress.value = 0f
            _processedCount.value = 0
            _elapsedMs.value = null
            _logs.value = emptyList()
            _stats.value = Stats()
            _currentLivePool.value = emptyList()
            _currentDeadPool.value = emptyList()
            _uncertainPool.value = emptyList()
            _movedPool.value = emptyList()
            _processedFilter.value = ""
            engine.clearCache()

            val lines = input.lines()
            // Same uBO detection as the original HTML tool
            val isUbo = lines.any { line ->
                line.contains("##") || line.contains("#@#") || line.contains("||") ||
                    UBO_PIPE_RE.containsMatchIn(line)
            }
            _isUboFilter.value = isUbo

            // First pass: collect unique domains in input order
            val uniqueToCheck = LinkedHashSet<String>()
            val allSkipped = LinkedHashSet<String>()
            for (line in lines) {
                val parsed = DomainCheckerEngine.parseLine(line) ?: continue
                for (d in parsed.domains) uniqueToCheck.add(DomainCheckerEngine.bareHost(d))
                for (s in parsed.skipped) allSkipped.add(s)
            }

            val order = uniqueToCheck.toList()
            val total = order.size
            _totalCount.value = total
            _currentSkippedPool.value = allSkipped.toList()
            _logs.value = allSkipped.map { LogEntry(it, "skip", "wildcard pattern, not checked") }.reversed()

            val results = ConcurrentHashMap<String, CheckResult>()
            val semaphore = Semaphore(CONCURRENCY)
            val t0 = System.nanoTime()

            coroutineScope {
                order.map { bare ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            val r = try {
                                engine.check(bare)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                CheckResult(DomainState.UNSURE, "Check failed (${e.javaClass.simpleName})")
                            }
                            results[bare] = r
                            val n = _processedCount.updateAndGet { it + 1 }
                            _progress.value = if (total == 0) 0f else n.toFloat() / total
                            val entry = LogEntry(bare, r.state.name.lowercase(), r.describe())
                            _logs.update { cur -> (listOf(entry) + cur).take(LOG_LIMIT) }
                        }
                    }
                }.awaitAll()
            }

            lastLines = lines
            lastOrder = order
            lastResults = results.toMap()
            rebuildOutputs()
            _elapsedMs.value = (System.nanoTime() - t0) / 1_000_000
            _analysisState.value = AnalysisState.Completed
            _inputLabel.value = "DONE"
        }
    }

    // Rebuilds pools and the processed filter from the last run. Cheap, so toggles apply instantly.
    private fun rebuildOutputs() {
        if (lastOrder.isEmpty() && lastLines.isEmpty()) return
        val res = lastResults
        val keepU = _keepUncertain.value
        val keepM = _keepMoved.value

        fun alive(bare: String): Boolean = when (res[bare]?.state) {
            DomainState.LIVE -> true
            DomainState.MOVED -> keepM
            DomainState.UNSURE -> keepU
            else -> false
        }

        _currentLivePool.value = lastOrder.filter { alive(it) }
        _currentDeadPool.value = lastOrder.filter { res[it]?.state == DomainState.DEAD }
        _uncertainPool.value = lastOrder.filter { res[it]?.state == DomainState.UNSURE }
        _movedPool.value = lastOrder.filter { res[it]?.state == DomainState.MOVED }
        _stats.value = Stats(
            live = lastOrder.count { res[it]?.state == DomainState.LIVE },
            moved = _movedPool.value.size,
            unsure = _uncertainPool.value.size,
            dead = _currentDeadPool.value.size,
            skipped = _currentSkippedPool.value.size
        )
        _processedFilter.value = buildProcessed(lastLines) { alive(it) }
    }

    private fun buildProcessed(lines: List<String>, alive: (String) -> Boolean): String {
        val out = ArrayList<String>()
        fun marker() {
            if (out.isNotEmpty() && out.last() != BACKUP_MARK) out.add(BACKUP_MARK)
        }

        for (line in lines) {
            val parsed = DomainCheckerEngine.parseLine(line)
            if (parsed == null || parsed.domains.isEmpty()) {
                out.add(line)
                continue
            }
            fun live(d: String): Boolean = alive(DomainCheckerEngine.bareHost(d))

            when (parsed.type) {
                FilterType.NETWORK, FilterType.PLAIN -> {
                    if (parsed.domains.none { live(it) }) {
                        marker()
                        out.add(if (parsed.type == FilterType.NETWORK) line else parsed.domains.first())
                    } else {
                        out.add(line)
                    }
                }

                FilterType.NETWORK_DOMLIST -> {
                    val liveSet = parsed.domains.filter { live(it) }.toSet()
                    // Negated and unchecked entries (wildcards, odd hostnames) always stay.
                    val newList = parsed.rawDomList.filter {
                        it.startsWith("~") || !DomainCheckerEngine.isCheckable(it) || liveSet.contains(it)
                    }
                    val positives = newList.count { !it.startsWith("~") }
                    val value = if (positives == 0) {
                        marker()
                        parsed.rawDomList.firstOrNull { !it.startsWith("~") } ?: parsed.rawDomList.first()
                    } else {
                        newList.joinToString("|")
                    }
                    out.add(replaceDomOpt(parsed, value))
                }

                FilterType.COSMETIC -> {
                    val aliveChecked = parsed.domains.filter { live(it) }
                    val unchecked = parsed.tokens.count { !DomainCheckerEngine.isCheckable(it) }
                    if (aliveChecked.isEmpty() && unchecked == 0) {
                        marker()
                        out.add("${parsed.domains.first()}${parsed.sep}${parsed.ruleSuffix}")
                    } else if (aliveChecked.size < parsed.domains.size) {
                        // Dead hostnames are dropped, wildcards and unchecked entries stay in place.
                        val kept = parsed.tokens.filter { !DomainCheckerEngine.isCheckable(it) || live(it) }
                        out.add("${kept.joinToString(",")}${parsed.sep}${parsed.ruleSuffix}")
                    } else {
                        out.add(line)
                    }
                }
            }
        }
        return out.joinToString("\n")
    }

    private fun replaceDomOpt(p: ParsedLine, value: String): String {
        if (p.optStart < 0 || p.optEnd > p.original.length) return p.original
        return p.original.substring(0, p.optStart) + "${p.optionKey}=$value" + p.original.substring(p.optEnd)
    }

    fun sortUboFilterContent(input: String): String {
        if (input.isBlank()) return input
        return input.split("\n").joinToString("\n") { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("!")) return@joinToString line

            // Cosmetic rules: domain1.com,domain2.com##.selector
            val cosMatch = DomainCheckerEngine.COSMETIC_RE.matchEntire(line)
            if (cosMatch != null) {
                val domainList = cosMatch.groupValues[1].split(',').map { it.trim() }.filter { it.isNotEmpty() }
                if (domainList.size > 1) {
                    return@joinToString domainList.sorted().joinToString(",") + cosMatch.groupValues[2] + cosMatch.groupValues[3]
                }
                return@joinToString line
            }

            // Network rules with domain= or from= option
            val domOptMatch = DomainCheckerEngine.DOM_OPT_RE.find(line)
            if (domOptMatch != null) {
                val key = domOptMatch.groupValues[1]
                val rawList = domOptMatch.groupValues[2].split('|').map { it.trim() }.filter { it.isNotEmpty() }
                if (rawList.size > 1) {
                    val start = domOptMatch.groups[1]!!.range.first
                    val end = domOptMatch.groups[2]!!.range.last + 1
                    return@joinToString line.substring(0, start) + "$key=" + rawList.sorted().joinToString("|") + line.substring(end)
                }
                return@joinToString line
            }

            // Plain comma or pipe separated domain list
            if (!line.contains("##") && !line.contains("||")) {
                val isComma = line.contains(",")
                val isPipe = line.contains("|")
                if (isComma || isPipe) {
                    val delim = if (isComma) "," else "|"
                    val tokens = line.split(delim).map { it.trim() }.filter { it.isNotEmpty() }
                    if (tokens.size > 1) {
                        return@joinToString tokens.sorted().joinToString(delim)
                    }
                }
            }

            line
        }
    }
}
