package com.example

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// ============================================================
// Filter-list parsing
// ============================================================

enum class FilterType {
    COSMETIC,
    NETWORK_DOMLIST,
    NETWORK,
    PLAIN
}

data class ParsedLine(
    val type: FilterType,
    val domains: List<String>,
    val skipped: List<String> = emptyList(),
    val original: String,
    // Cosmetic: every comma token in original order (checkable or not)
    val tokens: List<String> = emptyList(),
    val sep: String = "",
    val ruleSuffix: String = "",
    // Network domain=/from= list
    val rawDomList: List<String> = emptyList(),
    val optionKey: String = "",
    val optStart: Int = -1,
    val optEnd: Int = -1
)

// ============================================================
// Check results
// ============================================================

enum class DomainState { LIVE, MOVED, UNSURE, DEAD }

data class CheckResult(
    val state: DomainState,
    val why: String,
    val to: String = "",
    val method: String = "",
    val ms: Long = 0,
    val retried: Boolean = false,
    val via: Boolean = false
)

fun formatMs(ms: Long): String =
    if (ms < 1000) "$ms ms" else String.format(Locale.US, "%.1f s", ms / 1000.0)

fun CheckResult.describe(): String {
    val parts = ArrayList<String>()
    parts.add(why)
    if (to.isNotEmpty()) {
        val verb = if (state == DomainState.MOVED) "moved to" else "redirects to"
        parts.add("$verb $to" + (if (via) " (script)" else ""))
    } else if (via) {
        parts.add("script redirect")
    }
    if (method.isNotEmpty()) parts.add(method)
    parts.add(formatMs(ms))
    if (retried) parts.add("retried")
    return parts.joinToString(" \u00b7 ")
}

// ============================================================
// Tuning
// ============================================================

private const val PROBE_TIMEOUT = 6000L
private const val RETRY_TIMEOUT = 10000L
private const val HTTPS_GRACE = 1500L
private const val MAX_BODY = 400_000
private const val STUB_MAX = 3000
private const val PARK_SCAN_MAX = 60_000

private const val USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/126.0.0.0 Mobile Safari/537.36"

// ============================================================
// Page analysis data
// ============================================================

private val PARKING_HOSTS = listOf(
    "sedoparking.com", "sedo.com", "afternic.com", "hugedomains.com", "dan.com", "bodis.com",
    "parkingcrew.net", "undeveloped.com", "domainmarket.com", "buydomains.com", "above.com",
    "parklogic.com", "smartname.com", "namebright.com", "squadhelp.com", "brandbucket.com",
    "domainsponsor.com", "dsnextgen.com", "park.io", "uniregistry.com"
)

private val PARKING_PHRASES = listOf(
    "this domain is for sale", "this domain may be for sale", "this domain name is for sale",
    "buy this domain", "domain is parked", "this web page is parked", "the domain has expired",
    "domain has expired", "this website is for sale", "inquiries about this domain",
    "get this domain", "make an offer on this domain", "this domain is available for purchase",
    "domain name is available", "this domain is registered", "parked free"
)

private val DOWN_PHRASES = listOf(
    "site can't be reached", "site cannot be reached", "this site is not available",
    "this site is no longer available", "account suspended", "site has been suspended",
    "website expired", "this website has been suspended", "this domain has been suspended",
    "service unavailable", "no website configured", "this domain is not configured",
    "default web site page"
)

// 404 pages of hosting platforms that mean "the site behind this domain was deleted".
private val GONE_PHRASES = listOf(
    "there isn't a github pages site here", "no such app", "deployment_not_found",
    "the deployment could not be found", "project not found", "site not found",
    "this domain is not connected to a website", "domain not found",
    "is not configured on this server"
)

private val CF_ORIGIN_DOWN = setOf(521, 522, 523, 524, 525, 526, 530)
private val LIVE_REJECT = setOf(400, 405, 406, 415, 421, 422, 451)

private val PARKING_ASSET_RE = Regex(
    "(?:src|href|action)\\s*=\\s*[\"']?(?:https?:)?//(?:[a-z0-9-]+\\.)*(?:" +
        PARKING_HOSTS.joinToString("|") { Regex.escape(it) } +
        ")[/\"'?\\s>]",
    RegexOption.IGNORE_CASE
)
private val LANDER_RE = Regex(
    """location(?:\.href)?\s*=\s*["']/lander\b|location\.replace\(\s*["']/lander\b""",
    RegexOption.IGNORE_CASE
)
private val DEFAULT_TITLE_RE = Regex(
    """^(?:welcome to nginx|apache2? (?:ubuntu |debian )?default page|test page for (?:the )?apache|iis windows server|iis7|index of /|it works)""",
    RegexOption.IGNORE_CASE
)
private val SOFT_404_TITLE_RE = Regex(
    """^(404|not found|page not found|error 404|error: 404)""",
    RegexOption.IGNORE_CASE
)
private val BOT_HEADERS_RE = Regex(
    """^(?:cf-mitigated|cf-ray|x-sucuri-id|x-iinfo|x-datadome)\s*:|^server\s*:\s*(?:cloudflare|ddos-guard|sucuri|akamaighost|imperva)""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
)
private val META_REFRESH_RE = Regex(
    """<meta[^>]+http-equiv\s*=\s*["']?refresh["']?[^>]*content\s*=\s*["']?\s*\d+\s*;\s*url\s*=\s*['"]?([^"'>\s]+)""",
    RegexOption.IGNORE_CASE
)
private val JS_ASSIGN_RE = Regex(
    """(?:window\.|document\.|top\.|self\.)?location(?:\.href)?\s*=\s*["']([^"']+)["']""",
    RegexOption.IGNORE_CASE
)
private val JS_CALL_RE = Regex(
    """location\.(?:replace|assign)\(\s*["']([^"']+)["']\s*\)""",
    RegexOption.IGNORE_CASE
)
private val TITLE_RE = Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE)
private val SCRIPT_RE = Regex("""<script[\s\S]*?</script>""", RegexOption.IGNORE_CASE)
private val STYLE_RE = Regex("""<style[\s\S]*?</style>""", RegexOption.IGNORE_CASE)
private val TAG_RE = Regex("""<[^>]+>""")
private val WS_RE = Regex("""\s+""")

private val SLD = setOf("co", "com", "org", "net", "gov", "edu", "ac", "or", "ne", "go")

private fun regDomain(host: String): String {
    val p = host.split('.')
    if (p.size <= 2) return host
    val tld = p[p.size - 1]
    val sld = p[p.size - 2]
    return if (tld.length == 2 && SLD.contains(sld)) p.takeLast(3).joinToString(".") else p.takeLast(2).joinToString(".")
}

private fun isParkingHost(h: String): Boolean = PARKING_HOSTS.any { h == it || h.endsWith(".$it") }

private fun fmtSize(n: Int): String = when {
    n < 1024 -> "$n B"
    n < 1_048_576 -> String.format(Locale.US, "%.1f KB", n / 1024.0)
    else -> String.format(Locale.US, "%.1f MB", n / 1_048_576.0)
}

private fun DomainState.rank(): Int = when (this) {
    DomainState.LIVE -> 3
    DomainState.MOVED -> 2
    DomainState.UNSURE -> 1
    DomainState.DEAD -> 0
}

private fun isParkedPage(lower: String): Boolean =
    PARKING_PHRASES.any { lower.contains(it) } ||
        PARKING_ASSET_RE.containsMatchIn(lower) ||
        LANDER_RE.containsMatchIn(lower)

private fun findClientRedirect(body: String, baseUrl: String): String {
    val m = META_REFRESH_RE.find(body) ?: JS_ASSIGN_RE.find(body) ?: JS_CALL_RE.find(body) ?: return ""
    val href = m.groupValues[1].trim()
    val resolved = baseUrl.toHttpUrlOrNull()?.resolve(href)?.toString() ?: return ""
    return if (resolved != baseUrl) resolved else ""
}

// ============================================================
// Probe plumbing
// ============================================================

private enum class Fail { NONE, DNS, TIMEOUT, REFUSED, TLS, OTHER }

private class Probe(
    val reachable: Boolean = false,
    val status: Int = 0,
    val body: String = "",
    val bytes: Int = 0,
    val headers: String = "",
    val finalUrl: String = "",
    val truncated: Boolean = false,
    val fail: Fail = Fail.NONE
)

private class Verdict(
    val state: DomainState,
    val why: String,
    val to: String = "",
    val transient: Boolean = false
)

private class Pick(val probe: Probe, val method: String, val verdict: Verdict?) {
    fun isGood(): Boolean {
        val v = verdict ?: return false
        return v.state == DomainState.LIVE || v.state == DomainState.MOVED
    }
}

private class Race(val pick: Pick?, val picks: List<Pick>)

private fun bestOf(a: Pick, b: Pick): Pick? =
    listOf(a, b).filter { it.verdict != null }.maxByOrNull { it.verdict!!.state.rank() }

private fun classify(e: Throwable): Fail = when (e) {
    is UnknownHostException -> Fail.DNS
    is SSLException -> Fail.TLS
    is SocketTimeoutException, is InterruptedIOException -> Fail.TIMEOUT
    is ConnectException, is NoRouteToHostException -> Fail.REFUSED
    else -> Fail.OTHER
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (cont.isActive) cont.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            if (cont.isActive) cont.resume(response) else response.close()
        }
    })
}

private class Body(val text: String, val bytes: Int, val truncated: Boolean)

private fun readBody(body: ResponseBody?): Body {
    if (body == null) return Body("", 0, false)
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    var truncated = false
    try {
        body.byteStream().use { input ->
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                val room = MAX_BODY - out.size()
                if (n >= room) {
                    out.write(buf, 0, room)
                    truncated = true
                    break
                }
                out.write(buf, 0, n)
            }
        }
    } catch (e: IOException) {
        // Server answered but stalled while sending the body: keep what we have.
        truncated = true
    }
    return Body(out.toString("UTF-8"), out.size(), truncated)
}

// ============================================================
// Engine
// ============================================================

class DomainCheckerEngine {

    companion object {
        private val HOSTNAME_RE = Regex("^~?[a-zA-Z0-9]([a-zA-Z0-9\\-]*[a-zA-Z0-9])?(\\.[a-zA-Z0-9]([a-zA-Z0-9\\-]*[a-zA-Z0-9])?)+\\.?$")

        // domains ## selector, plus #@#, #%#, #@%#, #?#, #@?#, #$#, #@$#, #$?#, #@$?#
        val COSMETIC_RE = Regex("""^([^#]*)(##|#@#|#%#|#@%#|#@\$\?#|#\$\?#|#@\?#|#\?#|#@\$#|#\$#)(.*)$""")
        val DOM_OPT_RE = Regex("(?:^|,|\\$)(domain|from)=([^,\\s]+)")
        private val NETWORK_RE = Regex("^\\|\\|([a-zA-Z0-9][a-zA-Z0-9\\-\\.]*[a-zA-Z0-9])[\\^\\$/]")
        private val PLAIN_SPLIT_RE = Regex("[|,]")

        fun bareHost(d: String): String = if (d.startsWith("~")) d.drop(1) else d

        fun isValidHostname(d: String): Boolean {
            val bare = bareHost(d)
            if (bare.isEmpty() || !bare.contains(".")) return false
            if (bare.endsWith(".")) return false
            return HOSTNAME_RE.matches(bare)
        }

        fun isWildcard(d: String): Boolean = d.contains("*")

        /** True for entries the engine actually probes. Everything else is carried through untouched. */
        fun isCheckable(d: String): Boolean = !isWildcard(d) && isValidHostname(d)

        fun parseLine(line: String): ParsedLine? {
            val t = line.trim()
            if (t.isEmpty() || t.startsWith("!") || t.startsWith("[") || t.startsWith("#")) {
                return null
            }

            // Cosmetic filter
            val cosMatch = COSMETIC_RE.matchEntire(t)
            if (cosMatch != null) {
                val rawDomains = cosMatch.groupValues[1]
                val sep = cosMatch.groupValues[2]
                val ruleSuffix = cosMatch.groupValues[3]
                val allTokens = rawDomains.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                val skipped = allTokens.filter { isWildcard(it) }
                val domains = allTokens.filter { isCheckable(it) }
                if (domains.isEmpty() && skipped.isEmpty()) return null
                return ParsedLine(
                    type = FilterType.COSMETIC,
                    domains = domains,
                    skipped = skipped,
                    original = t,
                    tokens = allTokens,
                    sep = sep,
                    ruleSuffix = ruleSuffix
                )
            }

            // Network filter with domain= or from= option
            val domOptMatch = DOM_OPT_RE.find(t)
            if (domOptMatch != null) {
                val optionKey = domOptMatch.groupValues[1]
                val rawDomList = domOptMatch.groupValues[2].split('|').map { it.trim() }.filter { it.isNotEmpty() }
                val checkable = rawDomList.filter { !it.startsWith("~") && isCheckable(it) }
                if (checkable.isEmpty()) return null
                val keyRange = domOptMatch.groups[1]!!.range
                val listRange = domOptMatch.groups[2]!!.range
                return ParsedLine(
                    type = FilterType.NETWORK_DOMLIST,
                    domains = checkable,
                    rawDomList = rawDomList,
                    optionKey = optionKey,
                    original = t,
                    optStart = keyRange.first,
                    optEnd = listRange.last + 1
                )
            }

            // Standard network filter without domain= option
            val netMatch = NETWORK_RE.find(t)
            if (netMatch != null) {
                val hn = netMatch.groupValues[1]
                if (!isValidHostname(hn)) return null
                return ParsedLine(
                    type = FilterType.NETWORK,
                    domains = listOf(hn),
                    original = t
                )
            }

            // Skip exception rules and $-options without domain
            if (t.startsWith("@@") || t.contains("$")) return null

            // Plain domain list (comma or pipe separated)
            val allTokens = t.split(PLAIN_SPLIT_RE).map { it.trim() }.filter { it.isNotEmpty() }
            val skipped = allTokens.filter { isWildcard(it) }
            val plainDomains = allTokens.filter { isCheckable(it) }
            if (plainDomains.isNotEmpty() || skipped.isNotEmpty()) {
                return ParsedLine(
                    type = FilterType.PLAIN,
                    domains = plainDomains,
                    skipped = skipped,
                    original = t
                )
            }

            return null
        }
    }

    private val resolver = DohResolver()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .dns(resolver.okDns)
        .dispatcher(Dispatcher().apply {
            maxRequests = 256
            maxRequestsPerHost = 32
        })
        .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun clearCache() {
        resolver.clearCache()
    }

    // ------------------------------------------------------------
    // Network
    // ------------------------------------------------------------

    private suspend fun fetch(url: String, timeoutMs: Long): Probe = withContext(Dispatchers.IO) {
        val request = try {
            Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
        } catch (e: IllegalArgumentException) {
            return@withContext Probe(fail = Fail.OTHER, finalUrl = url)
        }
        val call = client.newBuilder().callTimeout(timeoutMs, TimeUnit.MILLISECONDS).build().newCall(request)
        try {
            call.await().use { resp ->
                val b = readBody(resp.body)
                Probe(
                    reachable = true,
                    status = resp.code,
                    body = b.text,
                    bytes = b.bytes,
                    headers = resp.headers.toString(),
                    finalUrl = resp.request.url.toString(),
                    truncated = b.truncated
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Probe(fail = classify(e), finalUrl = url)
        }
    }

    // HTTPS and HTTP race. HTTPS good = done. HTTP good = wait a short grace for HTTPS. Otherwise best of both.
    private suspend fun raceProbes(probeHost: String, origHost: String, timeoutMs: Long): Race = coroutineScope {
        val results = Channel<Pick>(2)
        val jobs = listOf("HTTPS" to "https://$probeHost", "HTTP" to "http://$probeHost").map { (method, url) ->
            launch {
                val probe = fetch(url, timeoutMs)
                results.send(Pick(probe, method, if (probe.reachable) analyze(probe, origHost) else null))
            }
        }
        var https: Pick? = null
        var http: Pick? = null
        var chosen: Pick? = null
        var graceEnd = 0L
        try {
            while (chosen == null && (https == null || http == null)) {
                val p: Pick? = if (graceEnd == 0L) {
                    results.receive()
                } else {
                    val left = graceEnd - System.nanoTime() / 1_000_000
                    withTimeoutOrNull(maxOf(left, 1L)) { results.receive() }
                }
                if (p == null) {
                    chosen = http
                    break
                }
                if (p.method == "HTTPS") https = p else http = p
                val hs = https
                val hp = http
                if (hs != null && hs.isGood()) {
                    chosen = hs
                } else if (hs != null && hp != null) {
                    chosen = if (hp.isGood()) hp else bestOf(hs, hp)
                } else if (hp != null && hp.isGood() && graceEnd == 0L) {
                    graceEnd = System.nanoTime() / 1_000_000 + HTTPS_GRACE
                }
            }
        } finally {
            jobs.forEach { it.cancel() }
        }
        Race(chosen, listOfNotNull(https, http))
    }

    // ------------------------------------------------------------
    // Response analysis
    // ------------------------------------------------------------

    private fun analyze(p: Probe, origHost: String): Verdict {
        val status = p.status
        val body = p.body
        val lower = body.lowercase()
        val size = body.length

        val finalHost = p.finalUrl.toHttpUrlOrNull()?.host?.lowercase() ?: origHost
        val to = if (finalHost != origHost) finalHost else ""
        val moved = to.isNotEmpty() && regDomain(finalHost) != regDomain(origHost)

        fun out(state: DomainState, why: String, transient: Boolean = false) = Verdict(state, why, to, transient)
        fun ok(why: String) = out(if (moved) DomainState.MOVED else DomainState.LIVE, why)

        if (to.isNotEmpty() && isParkingHost(finalHost)) {
            return Verdict(DomainState.DEAD, "Redirects to parking service ($finalHost)")
        }

        val strictChallenge = p.headers.contains("cf-mitigated", ignoreCase = true) ||
            lower.contains("just a moment") || lower.contains("cf-browser-verification") ||
            lower.contains("checking your browser")
        if ((status == 403 || status == 503 || status == 429) && strictChallenge) {
            return ok("HTTP $status, bot protection")
        }

        when (status) {
            401 -> return ok("HTTP 401, login required")
            429 -> return ok("HTTP 429, rate limited")
            410 -> return out(DomainState.DEAD, "HTTP 410, gone")
            204 -> return ok("HTTP 204, endpoint responds")
        }

        if (status >= 400) {
            if (status < 500 && size < 20_000) {
                val gone = GONE_PHRASES.firstOrNull { lower.contains(it) }
                if (gone != null) return out(DomainState.DEAD, "Hosting says site is gone ('$gone')")
            }
            if (status == 403) {
                val wall = BOT_HEADERS_RE.containsMatchIn(p.headers) || lower.contains("cloudflare") || lower.contains("ddos-guard")
                return if (wall) ok("HTTP 403, bot protection") else out(DomainState.UNSURE, "HTTP 403, forbidden")
            }
            if (status >= 500) {
                val why = if (CF_ORIGIN_DOWN.contains(status)) "HTTP $status, origin down (Cloudflare)" else "HTTP $status"
                return out(DomainState.UNSURE, why, transient = true)
            }
            if (LIVE_REJECT.contains(status)) return ok("HTTP $status, server responds")
            return out(DomainState.UNSURE, "HTTP $status")
        }

        if (size < PARK_SCAN_MAX && isParkedPage(lower)) return out(DomainState.DEAD, "Parking page")

        if (size < 100) return out(DomainState.UNSURE, "Empty page ($size B)")

        if (size < 3000) {
            val hit = DOWN_PHRASES.firstOrNull { lower.contains(it) }
            if (hit != null) return out(DomainState.DEAD, "Site-down page ('$hit')")
        }

        val title = TITLE_RE.find(body)?.groupValues?.get(1)?.trim().orEmpty()
        if (title.isNotEmpty()) {
            if (SOFT_404_TITLE_RE.containsMatchIn(title)) return out(DomainState.UNSURE, "Page title says '$title'")
            if (DEFAULT_TITLE_RE.containsMatchIn(title)) return out(DomainState.UNSURE, "Default server page")
        }

        if (size < 2000) {
            val visible = body
                .replace(SCRIPT_RE, " ")
                .replace(STYLE_RE, " ")
                .replace(TAG_RE, " ")
                .replace(WS_RE, " ")
                .trim()
            if (visible.length < 20 && title.isEmpty()) return out(DomainState.UNSURE, "Empty shell (no content or title)")
        }

        return ok("HTTP $status, ${fmtSize(p.bytes)}${if (p.truncated) "+" else ""}")
    }

    // ------------------------------------------------------------
    // Per-domain check
    // ------------------------------------------------------------

    suspend fun check(rawHost: String): CheckResult {
        val host = rawHost.lowercase()
        val t0 = System.nanoTime()
        fun ms() = (System.nanoTime() - t0) / 1_000_000
        fun dead(why: String) = CheckResult(DomainState.DEAD, why, ms = ms())

        // 1. DNS over HTTPS first. NXDOMAIN, no address and sinkholes end the check right here.
        var probeHost = host
        val dns = resolver.resolve(host)
        when (dns) {
            DnsAnswer.NxDomain -> return dead("Domain does not exist (NXDOMAIN)")
            is DnsAnswer.Sinkhole -> return dead("DNS points to ${dns.ip} (sinkholed)")
            DnsAnswer.NoData -> {
                // Apex has no address record: many sites only publish www.
                val www = "www.$host"
                if (host.startsWith("www.") || resolver.resolve(www) !is DnsAnswer.Ok) {
                    return dead("No address record in DNS")
                }
                probeHost = www
            }
            else -> Unit
        }

        // 2. HTTPS/HTTP race, one retry after a timeout or odd failure.
        var retried = false
        var race = raceProbes(probeHost, host, PROBE_TIMEOUT)
        if (race.pick == null && race.picks.any { it.probe.fail == Fail.TIMEOUT || it.probe.fail == Fail.OTHER }) {
            retried = true
            race = raceProbes(probeHost, host, RETRY_TIMEOUT)
        }

        val first = race.pick
        if (first == null) {
            val fails = race.picks.map { it.probe.fail }
            val dnsOk = dns is DnsAnswer.Ok || probeHost != host
            return when {
                fails.isNotEmpty() && fails.all { it == Fail.DNS } -> when {
                    dns == DnsAnswer.ServFail -> dead("DNS lookup failed (SERVFAIL)")
                    dnsOk -> dead("Redirect target does not resolve")
                    else -> dead("Domain does not resolve (system DNS)")
                }
                fails.isNotEmpty() && fails.all { it == Fail.REFUSED } ->
                    CheckResult(DomainState.UNSURE, "Connection refused (ports 80, 443)", ms = ms(), retried = retried)
                fails.any { it == Fail.TLS } ->
                    CheckResult(DomainState.UNSURE, "TLS error, server is up", ms = ms(), retried = retried)
                fails.any { it == Fail.TIMEOUT } ->
                    CheckResult(DomainState.UNSURE, "No response (timeout), DNS resolves", ms = ms(), retried = retried)
                else -> CheckResult(
                    DomainState.UNSURE,
                    if (dnsOk) "No response, DNS resolves" else "No response, DNS check unavailable",
                    ms = ms(),
                    retried = retried
                )
            }
        }

        var pick: Pick = first
        var verdict: Verdict = first.verdict!!
        var via = false

        // 3. Follow one tiny meta-refresh / script redirect.
        if (pick.probe.status < 400 && pick.probe.body.length < STUB_MAX) {
            val target = findClientRedirect(pick.probe.body, pick.probe.finalUrl)
            if (target.isNotEmpty()) {
                val p2 = fetch(target, PROBE_TIMEOUT)
                if (p2.reachable) {
                    pick = Pick(p2, pick.method, analyze(p2, host))
                    verdict = pick.verdict!!
                    via = true
                }
            }
        }

        // 4. Retry 5xx once.
        if (verdict.transient) {
            retried = true
            val r2 = raceProbes(probeHost, host, RETRY_TIMEOUT).pick
            val v2 = r2?.verdict
            if (r2 != null && v2 != null && v2.state.rank() > verdict.state.rank()) {
                pick = r2
                verdict = v2
            }
        }

        return CheckResult(verdict.state, verdict.why, verdict.to, pick.method, ms(), retried, via)
    }
}
