package com.s7rd.launcher

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import kotlinx.coroutines.*
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/** Network tools: connection info, latency, speed test and a scan of devices on the user's own Wi-Fi. */
object Net {
    data class Info(val type: String, val ip: String?, val gateway: String?, val dns: List<String>, val down: Int?, val up: Int?, val prefix: Int)
    data class Device(val ip: String, val name: String?, val isMe: Boolean, val isRouter: Boolean, val ms: Long)

    fun info(ctx: Context): Info {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val n = cm.activeNetwork
        val caps = n?.let { cm.getNetworkCapabilities(it) }
        val lp: LinkProperties? = n?.let { cm.getLinkProperties(it) }
        val type = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Online"
        }
        val la = lp?.linkAddresses?.firstOrNull { it.address is Inet4Address }
        val gw = lp?.routes?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }?.gateway?.hostAddress
        return Info(type, la?.address?.hostAddress, gw, lp?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty(),
            caps?.linkDownstreamBandwidthKbps, caps?.linkUpstreamBandwidthKbps, la?.prefixLength ?: 24)
    }

    /** Round-trip time to a host by opening a TCP connection (works without special permissions). */
    fun latency(host: String = "1.1.1.1", port: Int = 443): Long? = runCatching {
        val t = System.nanoTime(); Socket().use { it.connect(InetSocketAddress(host, port), 3000) }; (System.nanoTime() - t) / 1_000_000
    }.getOrNull()

    /** Downloads ~10 MB from Cloudflare's public speed-test endpoint and returns Mbit/s. Only runs when the user taps. */
    fun downloadMbps(onProgress: (Float) -> Unit): Double? = runCatching {
        val bytes = 10_000_000
        val c = java.net.URL("https://speed.cloudflare.com/__down?bytes=$bytes").openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 5000; c.readTimeout = 10000
        val buf = ByteArray(64 * 1024); var got = 0L; val t = System.nanoTime()
        c.inputStream.use { ins -> while (true) { val r = ins.read(buf); if (r < 0) break; got += r; onProgress(got / bytes.toFloat()) } }
        c.disconnect()
        val sec = (System.nanoTime() - t) / 1e9
        got * 8 / sec / 1e6
    }.getOrNull()

    /** Finds devices on the same /24 by trying a few common ports in parallel. Only scans the user's own network. */
    suspend fun scan(ctx: Context, onFound: (Device) -> Unit) = coroutineScope {
        val inf = info(ctx)
        val me = inf.ip ?: return@coroutineScope
        val base = me.substringBeforeLast('.')
        val ports = intArrayOf(80, 443, 22, 445, 139, 8080, 62078, 5000, 7000, 8008, 9100, 47823)
        val sem = kotlinx.coroutines.sync.Semaphore(48)
        (1..254).map { i ->
            launch(Dispatchers.IO) {
                sem.acquire()
                try {
                    val ip = "$base.$i"
                    val t0 = System.nanoTime()
                    val alive = ip == me || ports.any { p -> runCatching { Socket().use { it.connect(InetSocketAddress(ip, p), 250) }; true }.getOrElse { e -> e is java.net.ConnectException && (e.message ?: "").contains("refused", true) } } ||
                        runCatching { InetAddress.getByName(ip).isReachable(300) }.getOrDefault(false)
                    if (alive) {
                        val ms = (System.nanoTime() - t0) / 1_000_000
                        val name = runCatching { InetAddress.getByName(ip).canonicalHostName }.getOrNull()?.takeIf { it != ip }
                        onFound(Device(ip, if (ip == me) android.os.Build.MODEL else name, ip == me, ip == inf.gateway, ms))
                    }
                } finally { sem.release() }
            }
        }.joinAll()
    }
}
