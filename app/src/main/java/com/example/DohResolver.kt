package com.example

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

sealed class DnsAnswer {
    data class Ok(val addresses: List<InetAddress>) : DnsAnswer()
    data class Sinkhole(val ip: String) : DnsAnswer()
    object NxDomain : DnsAnswer()
    object NoData : DnsAnswer()
    object ServFail : DnsAnswer()
    object Unavailable : DnsAnswer()
}

/**
 * Resolves names over DNS-over-HTTPS (Google first, Cloudflare as second opinion).
 * Carrier/ISP DNS hijacking and private-DNS blockers never see these lookups.
 * The same answers feed OkHttp via [okDns], so HTTP probes use the DoH result too.
 */
class DohResolver {

    private class Endpoint(val host: String, val path: String)

    private class Wire(val status: Int, val answers: List<Pair<Int, String>>)

    private val google = Endpoint("dns.google", "resolve")
    private val cloudflare = Endpoint("cloudflare-dns.com", "dns-query")

    // The DoH servers are reached by fixed IPs, so bootstrapping never touches system DNS.
    private val bootstrap = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> = when (hostname) {
            "dns.google" -> listOf(InetAddress.getByName("8.8.8.8"), InetAddress.getByName("8.8.4.4"))
            "cloudflare-dns.com" -> listOf(InetAddress.getByName("1.1.1.1"), InetAddress.getByName("1.0.0.1"))
            else -> Dns.SYSTEM.lookup(hostname)
        }
    }

    private val client = OkHttpClient.Builder()
        .dns(bootstrap)
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .build()

    private val cache = ConcurrentHashMap<String, DnsAnswer>()

    /** Dns implementation for the probing client. Falls back to system DNS only if DoH is unreachable. */
    val okDns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            return when (val a = resolveBlocking(hostname)) {
                is DnsAnswer.Ok -> a.addresses
                DnsAnswer.NxDomain, DnsAnswer.NoData -> throw UnknownHostException("No address for $hostname")
                is DnsAnswer.Sinkhole -> throw UnknownHostException("Sinkholed: $hostname")
                else -> Dns.SYSTEM.lookup(hostname)
            }
        }
    }

    fun clearCache() {
        cache.clear()
    }

    suspend fun resolve(host: String): DnsAnswer = withContext(Dispatchers.IO) { resolveBlocking(host) }

    fun resolveBlocking(host: String): DnsAnswer {
        val name = host.lowercase()
        cache[name]?.let { return it }
        val g = lookupVia(google, name)
        val answer = if (g is DnsAnswer.Ok) g else merge(g, lookupVia(cloudflare, name))
        if (answer !is DnsAnswer.Unavailable) cache[name] = answer
        return answer
    }

    // Positive answers win over negative ones; a second resolver can overrule a false NXDOMAIN.
    private fun merge(g: DnsAnswer, c: DnsAnswer): DnsAnswer {
        if (g is DnsAnswer.Ok) return g
        if (c is DnsAnswer.Ok) return c
        if (g is DnsAnswer.Sinkhole) return g
        if (c is DnsAnswer.Sinkhole) return c
        if (g is DnsAnswer.Unavailable) return c
        if (c is DnsAnswer.Unavailable) return g
        if (g is DnsAnswer.NoData || c is DnsAnswer.NoData) return DnsAnswer.NoData
        if (g is DnsAnswer.NxDomain || c is DnsAnswer.NxDomain) return DnsAnswer.NxDomain
        return DnsAnswer.ServFail
    }

    private fun lookupVia(ep: Endpoint, name: String): DnsAnswer {
        val a = query(ep, name, "A") ?: return DnsAnswer.Unavailable
        if (a.status == 3) return DnsAnswer.NxDomain
        if (a.status != 0) return DnsAnswer.ServFail
        val v4 = addresses(a.answers, 1)
        if (v4.isNotEmpty()) return classify(v4)

        val q = query(ep, name, "AAAA") ?: return DnsAnswer.Unavailable
        if (q.status == 3) return DnsAnswer.NxDomain
        if (q.status != 0) return DnsAnswer.ServFail
        val v6 = addresses(q.answers, 28)
        return if (v6.isEmpty()) DnsAnswer.NoData else classify(v6)
    }

    private fun classify(list: List<InetAddress>): DnsAnswer {
        val usable = list.filter { !it.isAnyLocalAddress && !it.isLoopbackAddress }
        return if (usable.isEmpty()) DnsAnswer.Sinkhole(list.first().hostAddress ?: "0.0.0.0") else DnsAnswer.Ok(usable)
    }

    private val ipv4Re = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")
    private val ipv6Re = Regex("""^[0-9a-fA-F:.]+$""")

    private fun addresses(answers: List<Pair<Int, String>>, type: Int): List<InetAddress> {
        val out = ArrayList<InetAddress>()
        for ((t, data) in answers) {
            if (t != type) continue
            val literal = if (type == 1) ipv4Re.matches(data) else (data.contains(':') && ipv6Re.matches(data))
            if (!literal) continue
            try {
                out.add(InetAddress.getByName(data))
            } catch (e: UnknownHostException) {
                // ignore malformed literal
            }
        }
        return out
    }

    private fun query(ep: Endpoint, name: String, type: String): Wire? {
        return try {
            val url = HttpUrl.Builder()
                .scheme("https")
                .host(ep.host)
                .addPathSegment(ep.path)
                .addQueryParameter("name", name)
                .addQueryParameter("type", type)
                .build()
            val request = Request.Builder().url(url).header("Accept", "application/dns-json").build()
            client.newCall(request).execute().use { r ->
                if (!r.isSuccessful) return@use null
                val text = r.body?.string() ?: return@use null
                val json = org.json.JSONObject(text)
                val arr = json.optJSONArray("Answer")
                val list = ArrayList<Pair<Int, String>>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        list.add(o.optInt("type") to o.optString("data"))
                    }
                }
                Wire(json.optInt("Status", -1), list)
            }
        } catch (e: IOException) {
            null
        } catch (e: JSONException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }
}
