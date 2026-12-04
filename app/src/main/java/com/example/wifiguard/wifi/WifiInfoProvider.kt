package com.example.wifiguard.wifi

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import java.net.Inet4Address

data class NetworkInfo(
    val ssid: String,
    val rssi: Int,
    val linkSpeedMbps: Int,
    val frequencyMhz: Int,
    val channel: Int,
    val band: String,
    val ipAddress: String,
    val prefixLength: Int,
    val gateway: String?
)

class WifiInfoProvider(context: Context) {
    private val appContext = context.applicationContext
    private val wifiManager =
        appContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val cm =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    /** Devuelve la info de la red Wi-Fi activa, o null si no hay conexión Wi-Fi. */
    @Suppress("DEPRECATION")
    fun current(): NetworkInfo? {
        val network = cm.activeNetwork ?: return null
        val caps = cm.getNetworkCapabilities(network) ?: return null
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return null

        val link = cm.getLinkProperties(network) ?: return null
        val v4 = link.linkAddresses.firstOrNull { it.address is Inet4Address } ?: return null
        val gateway = link.routes
            .firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway?.hostAddress

        val info = wifiManager.connectionInfo
        val ssid = info.ssid?.trim('"')
            ?.takeIf { it != WifiManager.UNKNOWN_SSID }
            ?: "(oculto o sin permiso)"
        val freq = info.frequency

        return NetworkInfo(
            ssid = ssid,
            rssi = info.rssi,
            linkSpeedMbps = info.linkSpeed,
            frequencyMhz = freq,
            channel = frequencyToChannel(freq),
            band = when {
                freq in 2400..2500 -> "2.4 GHz"
                freq in 4900..5900 -> "5 GHz"
                freq >= 5925 -> "6 GHz"
                else -> "?"
            },
            ipAddress = v4.address.hostAddress ?: return null,
            prefixLength = v4.prefixLength,
            gateway = gateway
        )
    }

    private fun frequencyToChannel(freq: Int): Int = when {
        freq == 2484 -> 14
        freq in 2412..2472 -> (freq - 2407) / 5
        freq in 4900..5900 -> (freq - 5000) / 5
        freq >= 5925 -> (freq - 5950) / 5
        else -> -1
    }
}
