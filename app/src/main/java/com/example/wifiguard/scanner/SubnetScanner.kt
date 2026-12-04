package com.example.wifiguard.scanner

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.IOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger

data class Device(
    val ip: String,
    val hostName: String?,
    val latencyMs: Long,
    val openPorts: List<Int>
)

sealed interface ScanEvent {
    data class Progress(val done: Int, val total: Int) : ScanEvent
    data class Found(val device: Device) : ScanEvent
}

/**
 * Descubre hosts vivos en la subred local sin root.
 *
 * Android 10+ bloquea la lectura de la tabla ARP, así que un host se
 * considera "vivo" si responde a un intento de conexión TCP: ya sea
 * aceptándola (puerto abierto) o rechazándola (RST = hay alguien ahí).
 * Solo debe usarse en redes propias o con autorización.
 */
class SubnetScanner(
    private val concurrency: Int = 64,
    private val timeoutMs: Int = 200,
    private val probePorts: List<Int> = listOf(80, 443, 53, 22, 445, 8080, 62078)
) {

    fun scan(localIp: String, prefixLength: Int): Flow<ScanEvent> = channelFlow {
        val targets = hostsFor(localIp, prefixLength)
        val total = targets.size
        val done = AtomicInteger(0)
        val gate = Semaphore(concurrency)

        targets.forEach { ip ->
            launch(Dispatchers.IO) {
                gate.withPermit { probe(ip) }?.let { send(ScanEvent.Found(it)) }
                send(ScanEvent.Progress(done.incrementAndGet(), total))
            }
        }
    }

    private enum class PortState { OPEN, REFUSED, TIMEOUT }

    private fun probePort(addr: InetAddress, port: Int): PortState = try {
        Socket().use { it.connect(InetSocketAddress(addr, port), timeoutMs) }
        PortState.OPEN
    } catch (e: ConnectException) {
        PortState.REFUSED
    } catch (e: IOException) {
        PortState.TIMEOUT
    }

    private fun probe(ip: String): Device? {
        val addr = InetAddress.getByName(ip)
        val open = mutableListOf<Int>()
        var alive = false
        var latency = -1L

        for (port in probePorts) {
            val t0 = System.nanoTime()
            val state = probePort(addr, port)
            val ms = (System.nanoTime() - t0) / 1_000_000
            when (state) {
                PortState.OPEN -> { open += port; alive = true; if (latency < 0) latency = ms }
                PortState.REFUSED -> { alive = true; if (latency < 0) latency = ms }
                PortState.TIMEOUT -> Unit
            }
        }
        if (!alive) return null

        val host = runCatching { addr.canonicalHostName }.getOrNull()?.takeIf { it != ip }
        return Device(ip, host, latency, open)
    }

    private fun hostsFor(localIp: String, prefix: Int): List<String> {
        val p = maxOf(prefix, 24) // limita el barrido a un /24 como máximo
        val ip = ipToLong(localIp)
        val mask = (0xFFFFFFFFL shl (32 - p)) and 0xFFFFFFFFL
        val network = ip and mask
        val broadcast = network or (mask.inv() and 0xFFFFFFFFL)
        return ((network + 1) until broadcast).filter { it != ip }.map(::longToIp)
    }
}

fun ipToLong(ip: String): Long =
    ip.split('.').fold(0L) { acc, part -> (acc shl 8) or part.toLong() }

fun longToIp(v: Long): String =
    "${(v shr 24) and 255}.${(v shr 16) and 255}.${(v shr 8) and 255}.${v and 255}"
