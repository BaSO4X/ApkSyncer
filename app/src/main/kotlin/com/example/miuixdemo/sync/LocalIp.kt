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
 * 踩过的坑：WifiManager.connectionInfo.ipAddress 在 Android 12+ 已被弃用，
 * MIUI/HyperOS 上直接返回 0，导致「拿不到 IP」静默失败、点了按钮没反应。
 *
 * 三条路依次降级：
 *   1. ConnectivityManager + LinkProperties（正规方式）
 *   2. 遍历 NetworkInterface 找 wlan/eth（兜底）
 *   3. WifiManager 旧 API（极老系统）
 */
fun localIpAddress(context: Context): String? {
    fromConnectivityManager(context)?.let { return it }
    fromNetworkInterfaces()?.let { return it }
    return fromWifiManager(context)
}

/** 路线 1：ConnectivityManager */
private fun fromConnectivityManager(context: Context): String? {
    return try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return null
        val network = cm.activeNetwork ?: return null
        val caps = cm.getNetworkCapabilities(network) ?: return null

        // 只接受 WiFi / 以太网，避免拿到蜂窝地址
        val isLan = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        if (!isLan) return null

        val props = cm.getLinkProperties(network) ?: return null
        val addr: LinkAddress? = props.linkAddresses.firstOrNull {
            it.address is Inet4Address && !it.address.isLoopbackAddress
        }
        addr?.address?.hostAddress
    } catch (t: Throwable) {
        null
    }
}

/** 路线 2：遍历网卡 */
private fun fromNetworkInterfaces(): String? {
    return try {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
        while (interfaces.hasMoreElements()) {
            val nif = interfaces.nextElement() ?: continue
            if (!nif.isUp || nif.isLoopback) continue
            val name = nif.name
            // wlan0 / eth0 这类才是局域网
            if (!name.startsWith("wlan") && !name.startsWith("eth")) continue
            val addrs = nif.inetAddresses
            while (addrs.hasMoreElements()) {
                val a = addrs.nextElement()
                if (a is Inet4Address && !a.isLoopbackAddress) {
                    return a.hostAddress
                }
            }
        }
        null
    } catch (t: Throwable) {
        null
    }
}

/** 路线 3：旧 API 兜底 */
@Suppress("DEPRECATION")
private fun fromWifiManager(context: Context): String? {
    return try {
        val wifi = context.applicationContext
            .getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
            ?: return null
        val ipInt = wifi.connectionInfo.ipAddress
        if (ipInt == 0) return null
        listOf(
            ipInt and 0xff,
            ipInt shr 8 and 0xff,
            ipInt shr 16 and 0xff,
            ipInt shr 24 and 0xff,
        ).joinToString(".")
    } catch (t: Throwable) {
        null
    }
}
