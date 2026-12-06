package com.example.miuixdemo.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkAddress
import android.net.NetworkCapabilities
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * 取本机在局域网里的 IPv4 地址。
 *
 * 踩过的坑：WifiManager.connectionInfo.ipAddress 在 Android 12+ 上已经被弃用，
 * 很多机型（尤其 MIUI/HyperOS）直接返回 0，导致「拿不到 IP」静默失败。
 *
 * 这里走三条路，依次降级：
 *   1. ConnectivityManager + LinkProperties（最正规，能拿到当前活动网络的地址）
 *   2. 遍历 NetworkInterface（兜底，能拿到 wlan0 的地址）
 *   3. 保留旧的 WifiManager 方式（极老系统）
 */
fun localIpAddress(context: Context): String? {
    // 路线 1：ConnectivityManager
    runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return@runCatching
        val caps = cm.getNetworkCapabilities(network) ?: return@runCatching
        // 只接受 WiFi 或以太网，避免拿到蜂窝的地址
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        ) {
            return@runCatching
        }
        val props = cm.getLinkProperties(network) ?: return@runCatching
        val addr: LinkAddress = props.linkAddresses.firstOrNull {
            it.address is Inet4Address && !it.address.isLoopbackAddress
        } ?: return@runCatching
        return addr.address.hostAddress
    }.getOrNull()?.let { return it }

    // 路线 2：遍历网卡
    runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
        for (nif in interfaces) {
            if (!nif.isUp || nif.isLoopback) continue
            val name = nif.name ?: continue
            // wlan0 / eth0 / ap0 这类才是局域网
            if (!name.startsWith("wlan") && !name.startsWith("eth")) continue
            for (addr in nif.inetAddresses) {
                if (addr is Inet4Address && !addr.isLoopbackAddress) {
                    return addr.hostAddress
                }
            }
        }
    }.getOrNull()?.let { return it }

    // 路线 3：老 API 兜底
    runCatching {
        @Suppress("DEPRECATION")
        val wifi = context.applicationContext
            .getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager
        @Suppress("DEPRECATION")
        val ipInt = wifi.connectionInfo.ipAddress
        if (ipInt != 0) {
            return listOf(
                ipInt and 0xff,
                ipInt shr 8 and 0xff,
                ipInt shr 16 and 0xff,
                ipInt shr 24 and 0xff,
            ).joinToString(".")
        }
    }

    return null
}
